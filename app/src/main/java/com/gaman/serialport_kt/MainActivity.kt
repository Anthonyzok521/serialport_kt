package com.gaman.serialport_kt

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gaman.serialport_kt.ui.theme.serialport_ktTheme // Asegúrate que sea tu tema

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            serialport_ktTheme {
                SerialConsoleScreen(viewModel = viewModel<SerialPortViewModel>())
            }
        }
    }
}

@Composable
fun SerialConsoleScreen(viewModel: SerialPortViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val logScrollState = rememberScrollState()

    // Auto-scroll del log
    LaunchedEffect(uiState.logData) {
        logScrollState.animateScrollTo(logScrollState.maxValue)
    }

    Scaffold(
        topBar = {
            Text(
                "Consola Serial Universal",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(16.dp)
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // --- Sección de Configuración ---
            ConnectionSetup(
                uiState = uiState,
                onMachineSelected = { viewModel.selectMachine(it) },
                onPortSelected = { viewModel.selectPort(it) },
                onConnect = { viewModel.connect() },
                onDisconnect = { viewModel.disconnect() }
            )

            // --- Sección de Comandos ---
            TestCommandUi(
                uiState = uiState,
                onPositionSelected = { viewModel.selectPosition(it) },
                onSendCommand = { viewModel.sendTestCommand() }
            )

            // --- Sección de Log ---
            LogView(
                logData = uiState.logData,
                scrollState = logScrollState,
                onClearLog = { viewModel.clearLog() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionSetup(
    uiState: SerialUiState,
    onMachineSelected: (MachineType) -> Unit,
    onPortSelected: (String) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // --- Selector de Máquina ---
        var machineExpanded by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(
            expanded = machineExpanded,
            onExpandedChange = { machineExpanded = !machineExpanded },
        ) {
            OutlinedTextField(
                value = uiState.selectedMachine?.displayName ?: "Seleccione una Máquina",
                onValueChange = {},
                readOnly = true,
                label = { Text("Máquina") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = machineExpanded) },
                modifier = Modifier
                    .menuAnchor()
                    .fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = machineExpanded,
                onDismissRequest = { machineExpanded = false },
                modifier = Modifier.fillMaxWidth()
            ) {
                uiState.availableMachines.forEach { machine ->
                    DropdownMenuItem(
                        text = { Text(machine.displayName) },
                        onClick = {
                            onMachineSelected(machine)
                            machineExpanded = false
                        }
                    )
                }
            }
        }

        // --- Selector de Puerto ---
        var portExpanded by remember { mutableStateOf(false) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ExposedDropdownMenuBox(
                expanded = portExpanded,
                onExpandedChange = { portExpanded = !portExpanded },
                modifier = Modifier.weight(1f)
            ) {
                OutlinedTextField(
                    value = uiState.selectedPort ?: "Seleccione un Puerto",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Puerto") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = portExpanded) },
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = portExpanded,
                    onDismissRequest = { portExpanded = false },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    uiState.availablePorts.forEach { port ->
                        DropdownMenuItem(
                            text = { Text(port) },
                            onClick = {
                                onPortSelected(port)
                                portExpanded = false
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            // --- Botón Conectar/Desconectar ---
            Button(
                onClick = {
                    if (uiState.connectionStatus == ConnectionStatus.CONNECTED) {
                        onDisconnect()
                    } else {
                        onConnect()
                    }
                },
                enabled = uiState.selectedMachine != null && uiState.selectedPort != null
            ) {
                Text(if (uiState.connectionStatus == ConnectionStatus.CONNECTED) "Desconectar" else "Conectar")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TestCommandUi(
    uiState: SerialUiState,
    onPositionSelected: (String) -> Unit,
    onSendCommand: () -> Unit
) {
    val positions = uiState.selectedMachine?.getTestPositions() ?: emptyList()

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // --- Selector de Posición/Comando ---
        var positionExpanded by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(
            expanded = positionExpanded,
            onExpandedChange = { positionExpanded = !positionExpanded },
            modifier = Modifier.weight(1f)
        ) {
            OutlinedTextField(
                value = uiState.selectedPosition ?: "Seleccione Comando",
                onValueChange = {},
                readOnly = true,
                label = { Text("Comando de Prueba") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = positionExpanded) },
                modifier = Modifier
                    .menuAnchor()
                    .fillMaxWidth(),
                enabled = uiState.connectionStatus == ConnectionStatus.CONNECTED && positions.isNotEmpty()
            )
            ExposedDropdownMenu(
                expanded = positionExpanded,
                onDismissRequest = { positionExpanded = false },
                modifier = Modifier.fillMaxWidth()
            ) {
                positions.forEach { position ->
                    DropdownMenuItem(
                        text = { Text(position) },
                        onClick = {
                            onPositionSelected(position)
                            positionExpanded = false
                        }
                    )
                }
            }
        }

        // --- Botón Enviar ---
        Button(
            onClick = onSendCommand,
            enabled = uiState.connectionStatus == ConnectionStatus.CONNECTED && uiState.selectedPosition != null
        ) {
            Text("Enviar")
        }
    }
}

@Composable
fun LogView(
    logData: String,
    scrollState: ScrollState,

    onClearLog: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Log de Eventos", style = MaterialTheme.typography.titleMedium)
            Button(onClick = onClearLog) { Text("Limpiar") }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = logData,
            onValueChange = {},
            readOnly = true,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
        )
    }
}