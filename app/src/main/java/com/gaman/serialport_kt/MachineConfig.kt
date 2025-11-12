package com.gaman.serialport_kt

// Define los tipos de protocolo que manejaremos
enum class Protocol {
    ASCII_RAW, // Para los relés (ej: AT+T1)
    VBC_HEX    // Para VBC y Big Combo
}

// Define cada máquina con su configuración específica
enum class MachineType(
    val displayName: String,
    val defaultPort: String,
    val baudRate: Int,
    val protocol: Protocol
) {
    // Máquinas de Relé (ASCII)
    RELAY_S7(
        displayName = "Módulo Relé (ttyS7)",
        defaultPort = "/dev/ttyS7",
        baudRate = 9600,
        protocol = Protocol.ASCII_RAW
    ),
    AGUA_S7(
        displayName = "Agua (ttyS7)",
        defaultPort = "/dev/ttyS7",
        baudRate = 9600,
        protocol = Protocol.ASCII_RAW
    ),

    // Máquinas de Protocolo VBC (HEX)
    VBC(
        displayName = "VBC (ttyS1)",
        defaultPort = "/dev/ttyS1",
        baudRate = 57600,
        protocol = Protocol.VBC_HEX
    ),
    BIG_COMBO_ELEVATOR(
        displayName = "Big Combo Elevator (ttyS1)",
        defaultPort = "/dev/ttyS1",
        baudRate = 57600,
        protocol = Protocol.VBC_HEX
    ),
    VBC_TOGO(
        displayName = "VBC ToGo (ttyS1)",
        defaultPort = "/dev/ttyS1",
        baudRate = 57600,
        protocol = Protocol.VBC_HEX
    );

    /**
     * Devuelve la lista de posiciones de prueba para esta máquina.
     */
    fun getTestPositions(): List<String> {
        return when (this.protocol) {
            Protocol.ASCII_RAW -> listOf("AT+T1", "AT+O1", "AT+C1") // Comandos de prueba de relé
            Protocol.VBC_HEX -> listOf( // Posiciones de VBC
                "001",
                "002",
                "003",
                "004",
                "005",
                "011",
                "012",
                "013",
                "014",
                "015",
                "021",
                "022",
                "023",
                "024",
                "025",
                "026",
                "027",
                "028",
                "029",
                "030",
                "031",
                "032",
                "033",
                "034",
                "035",
                "036",
                "037",
                "038",
                "039",
                "040",
                "041",
                "042",
                "043",
                "043",
                "044",
                "045",
                "046",
                "047",
                "048",
                "049",
                "050",
                "051",
                "052",
                "053",
                "054",
                "055",
                "056",
                "057",
                "058",
                "059",
                "060", "T", "X"
            )
        }
    }
}