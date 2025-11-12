package com.gaman.serialport_kt

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.serialport.SerialPort
import android.serialport.SerialPortFinder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale

// --- Estado de la UI ---
data class SerialUiState(
    val availablePorts: List<String> = emptyList(),
    val availableMachines: List<MachineType> = MachineType.values().toList(),
    val selectedMachine: MachineType? = null,
    val selectedPort: String? = null,
    val selectedPosition: String? = null,
    val connectionStatus: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val logData: String = ""
)

enum class ConnectionStatus {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

// --- ViewModel ---
class SerialPortViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(SerialUiState())
    val uiState = _uiState.asStateFlow()

    private var serialPort: SerialPort? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null
    private var readJob: Job? = null

    // Handler para el protocolo VBC
    private var vbcHandler: VbcProtocolHandler? = null

    init {
        findPorts()
    }

    override fun onCleared() {
        super.onCleared()
        disconnect()
    }

    // --- Acciones de la UI ---

    fun findPorts() {
        try {
            val finder = SerialPortFinder()
            val devicePaths = finder.allDevicesPath.toList()
            _uiState.update {
                it.copy(availablePorts = devicePaths)
            }
        } catch (e: Exception) {
            appendLog("Error al buscar puertos: ${e.message}")
        }
    }

    fun selectMachine(machine: MachineType) {
        _uiState.update {
            it.copy(
                selectedMachine = machine,
                selectedPort = machine.defaultPort, // Auto-selecciona el puerto
                selectedPosition = machine.getTestPositions().firstOrNull() // Auto-selecciona la primera posición
            )
        }
    }

    fun selectPort(port: String) {
        _uiState.update { it.copy(selectedPort = port) }
    }

    fun selectPosition(position: String) {
        _uiState.update { it.copy(selectedPosition = position) }
    }

    fun clearLog() {
        _uiState.update { it.copy(logData = "") }
    }

    // --- Lógica de Conexión ---

    fun connect() {
        val machine = _uiState.value.selectedMachine ?: run {
            appendLog("Error: No se ha seleccionado ninguna máquina.")
            return
        }
        val path = _uiState.value.selectedPort ?: run {
            appendLog("Error: No se ha seleccionado ningún puerto.")
            return
        }

        if (_uiState.value.connectionStatus == ConnectionStatus.CONNECTED) {
            disconnect()
        }

        appendLog("Conectando a $path @ ${machine.baudRate} baudios...")
        _uiState.update { it.copy(connectionStatus = ConnectionStatus.CONNECTING) }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val deviceFile = File(path)

                // 1. Abrir el puerto con la configuración correcta (8N1)
                serialPort = SerialPort(deviceFile, machine.baudRate, 8, 1, 0)
                inputStream = serialPort?.inputStream
                outputStream = serialPort?.outputStream

                // 2. Si es una máquina VBC, inicializar su handler
                if (machine.protocol == Protocol.VBC_HEX) {
                    vbcHandler = VbcProtocolHandler(
                        machineType = machine,
                        sendHex = { hexString -> sendHexInternal(hexString) },
                        log = { message -> appendLog(message) }
                    )
                }

                // 3. Iniciar el bucle de lectura
                startReadLoop()

                launch(Dispatchers.Main) {
                    _uiState.update { it.copy(connectionStatus = ConnectionStatus.CONNECTED) }
                    appendLog("¡Conectado exitosamente!")
                }

            } catch (e: Exception) {
                launch(Dispatchers.Main) {
                    _uiState.update { it.copy(connectionStatus = ConnectionStatus.ERROR) }
                    appendLog("Error al conectar: ${e.message}")
                }
                disconnect()
            }
        }
    }

    fun disconnect() {
        vbcHandler = null // Limpiar el handler
        readJob?.cancel()
        readJob = null
        try {
            inputStream?.close()
            outputStream?.close()
            serialPort?.close()
        } catch (e: IOException) {
            // Ignorar
        }
        serialPort = null
        _uiState.update {
            it.copy(connectionStatus = ConnectionStatus.DISCONNECTED)
        }
        appendLog("Desconectado.")
    }

    // --- Lógica de Lectura ---

    private fun startReadLoop() {
        readJob?.cancel()
        readJob = viewModelScope.launch(Dispatchers.IO) {
            val buffer = ByteArray(1024)
            while (isActive) {
                try {
                    val bytesRead = inputStream?.read(buffer) ?: 0
                    if (bytesRead > 0) {
                        val data = buffer.copyOf(bytesRead)
                        handleReceivedData(data) // Procesar los datos
                    }
                } catch (e: IOException) {
                    if (isActive) {
                        appendLog("Error de lectura: ${e.message}")
                        launch(Dispatchers.Main) {
                            _uiState.update { it.copy(connectionStatus = ConnectionStatus.ERROR) }
                        }
                    }
                    break
                }
            }
        }
    }

    /**
     * Maneja los datos recibidos y los delega al handler correcto.
     */
    private fun handleReceivedData(data: ByteArray) {
        val hexString = data.toHexString()
        appendLog("RX: $hexString")

        // Si tenemos un handler VBC, le pasamos los datos
        vbcHandler?.handleReceivedData(data)
    }

    // --- Lógica de Escritura ---

    /**
     * Esta es la función que llama la UI para enviar un comando de prueba.
     * Es el equivalente a tu `dispatch` en Dart.
     */
    fun sendTestCommand() {
        val machine = _uiState.value.selectedMachine
        val position = _uiState.value.selectedPosition

        if (machine == null || position == null) {
            appendLog("Error: Seleccione máquina y posición.")
            return
        }

        if (_uiState.value.connectionStatus != ConnectionStatus.CONNECTED) {
            appendLog("Error: No conectado.")
            return
        }

        // Delegar al protocolo correcto
        when (machine.protocol) {
            Protocol.ASCII_RAW -> {
                // Envía el comando ASCII tal cual, sin \r\n
                sendAsciiRaw(position)
            }
            Protocol.VBC_HEX -> {
                // Llama a la función pública del handler VBC
                vbcHandler?.prepareMovePosition(position)
            }
        }
    }

    /**
     * Envía un comando ASCII sin terminador.
     * Esto es para los relés (AT+T1).
     */
    private fun sendAsciiRaw(data: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                appendLog("TX (ASCII): $data")
                outputStream?.write(data.toByteArray())
                outputStream?.flush()
            } catch (e: Exception) {
                appendLog("Error al enviar ASCII: ${e.message}")
            }
        }
    }

    /**
     * Envía un comando HEX.
     * Esta función es llamada por el VbcProtocolHandler.
     */
    private fun sendHexInternal(hexCommand: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                appendLog("TX (HEX): $hexCommand")
                outputStream?.write(hexCommand.hexToByteArray())
                outputStream?.flush()
            } catch (e: Exception) {
                appendLog("Error al enviar HEX: ${e.message}")
            }
        }
    }

    // --- Helpers ---

    private fun appendLog(message: String) {
        viewModelScope.launch(Dispatchers.Main) {
            _uiState.update {
                val newLog = "${it.logData}\n$message".trim()
                // Limitar el log a las últimas 100 líneas
                val logLines = newLog.lines()
                val truncatedLog = if (logLines.size > 100) {
                    logLines.takeLast(100).joinToString("\n")
                } else {
                    newLog
                }
                it.copy(logData = truncatedLog)
            }
        }
    }

    // Helper para convertir String Hex a ByteArray
    private fun String.hexToByteArray(): ByteArray {
        val cleanInput = this.replace(" ", "").uppercase(Locale.ROOT)
        check(cleanInput.length % 2 == 0) { "La cadena HEX debe tener longitud par" }
        return cleanInput.chunked(2)
            .map { it.toInt(16).toByte() }
            .toByteArray()
    }

    // Helper para convertir ByteArray a String Hex
    private fun ByteArray.toHexString(): String =
        joinToString(separator = " ") { "%02X".format(it) }
}