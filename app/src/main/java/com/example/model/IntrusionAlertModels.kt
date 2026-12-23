package com.example.model

enum class NetworkAlertCategory(val label: String, val code: String) {
    UNAUTHORIZED_ROUTER("Acesso ao Roteador", "RTR_AUTH"),
    NEW_DEVICE("Novo Usuário na Rede", "NEW_HOST"),
    ARP_SPOOFING("ARP Spoofing / MITM", "MITM_ARP"),
    CYBER_ATTACK("Anomalia / Ataque", "CYB_ATK")
}

data class AttackPathNode(
    val label: String,
    val ip: String,
    val mac: String,
    val roleCode: String,
    val isThreat: Boolean = false,
    val isGateway: Boolean = false,
    val isTargetSelf: Boolean = false
)

data class DiscoveredLanDevice(
    val ip: String,
    val mac: String,
    val isGateway: Boolean = false,
    val isLocalSelf: Boolean = false,
    val vendor: String = "",
    val discoverySource: String = "LAN",
    val isTrusted: Boolean = false,
    val openPorts: List<Int> = emptyList(),
    val rttMs: Long? = null,
    val lastSeenLabel: String = ""
) {
    val trustKey: String
        get() = if (mac.isNotBlank() && !mac.startsWith("Indisponível", ignoreCase = true)) {
            "$ip|${mac.uppercase()}"
        } else {
            ip
        }
}

data class NetworkSecurityAlert(
    val id: String,
    val category: NetworkAlertCategory,
    val severity: SecuritySeverity,
    val title: String,
    val summary: String,
    val detectedAtLabel: String,
    val attackerIp: String,
    val attackerMac: String,
    val attackPath: List<AttackPathNode>,
    val evidence: String,
    val recommendation: String,
    val isAcknowledged: Boolean = false
)

data class IntrusionMonitorState(
    val isScanning: Boolean = false,
    val lastScanLabel: String = "",
    val arpReadable: Boolean = false,
    val arpRestrictionNote: String = "",
    val discoveredDevices: List<DiscoveredLanDevice> = emptyList(),
    val alerts: List<NetworkSecurityAlert> = emptyList(),
    val statusMessage: String = "Pronto para verificar roteador e dispositivos na rede"
)
