package com.gaman.serialport_kt

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Maneja la lógica de estado y protocolo para máquinas VBC (HEX).
 * Es el equivalente a tu 'moveFocusVending.dart'.
 *
 * @param sendHex Es una función lambda que este handler usará para
 * enviar datos HEX al puerto serial.
 * @param log Es una función lambda para registrar mensajes en la UI.
 */
class VbcProtocolHandler(
    private val machineType: MachineType,
    private val sendHex: (String) -> Unit,
    private val log: (String) -> Unit
) {
    private val ACK = "FAFB420043"
    private var COM = "01"
    private var _nativePOS = "0001"
    private var isBusy = false
    private var _isCommand = false
    private var _isSetTemperature = false
    private var _isSetTemperature2 = false
    private val hasElevator: Boolean = (machineType == MachineType.BIG_COMBO_ELEVATOR)

    private val handlerScope = CoroutineScope(Dispatchers.IO + Job())

    /**
     * Esta es la función principal que la UI llama. (Tu `movePosition` en Dart).
     * Simplemente activa los flags. El envío real ocurre en `handleReceivedData`.
     */
    fun prepareMovePosition(pos: String) {
        log("VBC: Preparando despacho para POS $pos")
        _isCommand = true // Activa el flag
        when (pos) {
            "T" -> _isSetTemperature = true
            "X" -> _isSetTemperature2 = true
            "001" -> _nativePOS = "0001"
            "002" -> _nativePOS = "0002"
            "003" -> _nativePOS = "0003"
            "004" -> _nativePOS = "0004"
            "005" -> _nativePOS = "0005"
            "011" -> _nativePOS = "000B"
            "012" -> _nativePOS = "000C"
            "013" -> _nativePOS = "000D"
            "014" -> _nativePOS = "000E"
            "015" -> _nativePOS = "000F"
            "021" -> _nativePOS = "0015"
            "022" -> _nativePOS = "0016"
            "023" -> _nativePOS = "0017"
            "024" -> _nativePOS = "0018"
            "025" -> _nativePOS = "0019"
            "026" -> _nativePOS = "001A"
            "027" -> _nativePOS = "001B"
            "028" -> _nativePOS = "001C"
            "029" -> _nativePOS = "001D"
            "030" -> _nativePOS = "001E"
            "031" -> _nativePOS = "001F"
            "032" -> _nativePOS = "0020"
            "033" -> _nativePOS = "0021"
            "034" -> _nativePOS = "0022"
            "035" -> _nativePOS = "0023"
            "036" -> _nativePOS = "0024"
            "037" -> _nativePOS = "0025"
            "038" -> _nativePOS = "0026"
            "039" -> _nativePOS = "0027"
            "040" -> _nativePOS = "0028"
            "041" -> _nativePOS = "0029"
            "042" -> _nativePOS = "002A"
            "043" -> _nativePOS = "002B"
            "044" -> _nativePOS = "002C"
            "045" -> _nativePOS = "002D"
            "046" -> _nativePOS = "002E"
            "047" -> _nativePOS = "002F"
            "048" -> _nativePOS = "0030"
            "049" -> _nativePOS = "0031"
            "050" -> _nativePOS = "0032"
            "051" -> _nativePOS = "0033"
            "052" -> _nativePOS = "0034"
            "053" -> _nativePOS = "0035"
            "054" -> _nativePOS = "0036"
            "055" -> _nativePOS = "0037"
            "056" -> _nativePOS = "0038"
            "057" -> _nativePOS = "0039"
            "058" -> _nativePOS = "003A"
            "059" -> _nativePOS = "003B"
            "060" -> _nativePOS = "003C"
            // Añadir más mapeos de 'pos' a '_nativePOS' aquí
            else -> {
                log("Posición VBC '$pos' no reconocida.")
                _isCommand = false // Desactivar si no es válida
            }
        }
    }

    /**
     * El ViewModel llama a esta función CADA VEZ que se reciben datos del puerto.
     * Esta es la lógica de tu `readTest` y `_onNativeDataReceived` en Dart.
     */
    fun handleReceivedData(data: ByteArray) {
        val hexString = data.toHexString().uppercase(Locale.ROOT)

        if (hexString.length > 10 && hexString.contains("02$_nativePOS")) {
            _isCommand = false
        }

        if (_isCommand && !isBusy && !_isSetTemperature && !_isSetTemperature2) {
            moveFocus(COM, _nativePOS)
        } else if (_isCommand && _isSetTemperature && !_isSetTemperature2) {
            setTemperature(COM)
        } else if (_isCommand && _isSetTemperature2 && !_isSetTemperature) {
            onTemperature(COM)
        } else {
            // Enviar ACK por defecto si no hay comando pendiente
            if (!_isCommand) {
                sendHex(ACK)
            }
        }
    }

    // --- Funciones de Protocolo (Portadas de Dart) ---

    private fun moveFocus(com: String, pos: String) {
        isBusy = true
        val h = if (hasElevator) {
            "FAFB0605${com}0001$pos"
        } else {
            "FAFB0605${com}0100$pos"
        }
        val hexSend = gamanBitwiseXor(h)
        println("HEXSEND = $hexSend")
        moveTest(hexSend) // Esto es asíncrono

        // Incrementar COM
        COM = addhexNext(com)
    }

    private fun setTemperature(com: String) {
        isBusy = true
        val h = "FAFB2805${com}01000202"
        val hexSend = gamanBitwiseXor(h)
        moveTest(hexSend)
        COM = addhexNext(com)
        _isSetTemperature = false
    }

    private fun onTemperature(com: String) {
        isBusy = true
        val h = "FAFB6004${com}010000"
        val hexSend = gamanBitwiseXor(h)
        moveTest(hexSend)
        COM = addhexNext(com)
        _isSetTemperature2 = false
    }

    private fun moveTest(str: String) {
        handlerScope.launch {
            sendHex(str)
            val delaySeconds = if (hasElevator) 15L else 3L
            delay(delaySeconds * 1000)
            isBusy = false
        }
    }

    // Portado de `gamanBitwiseXor`
    private fun gamanBitwiseXor(hex: String): String {
        try {
            val bytes = hex.chunked(2).map { it.toInt(16) }
            var xorResult = 0
            bytes.forEach { xorResult = xorResult xor it }
            val checksum = xorResult.toString(16).uppercase(Locale.ROOT).padStart(2, '0')
            return "$hex$checksum"
        } catch (e: Exception) {
            log("Error en BitwiseXor: ${e.message}")
            return hex
        }
    }

    // Portado de `addhexNext`
    private fun addhexNext(currentCOM: String): String {
        try {
            var dec = currentCOM.toInt(16)
            dec++
            if (dec > 255) {
                dec = 1
            }
            return dec.toString(16).uppercase(Locale.ROOT).padStart(2, '0')
        } catch (e: Exception) {
            log("Error en addhexNext: ${e.message}")
            return "01"
        }
    }

    // Helper para convertir ByteArray a String Hex
    private fun ByteArray.toHexString(): String =
        joinToString(separator = "") { "%02X".format(it) }
}