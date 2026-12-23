package com.example.model

enum class SecuritySeverity(val label: String, val weight: Int) {
    LOW("Baixo", 10),
    MEDIUM("Médio", 25),
    HIGH("Alto", 40),
    CRITICAL("Crítico", 60)
}

enum class AttackDirection(val label: String) {
    INBOUND_SUFFERED("Ataque / Anomalia Sofrida"),
    OUTBOUND_ORIGINATED("Tráfego Suspeito Originado Aqui"),
    VULNERABILITY_EXPOSURE("Vulnerabilidade do Sistema / Serviço")
}

enum class InfrastructureLayer(val label: String) {
    LOCAL_DEVICE("Dispositivo Local (Origem)"),
    LOCAL_ROUTER("Roteador / Gateway Wi-Fi"),
    DNS_AND_ISP("DNS & Roteadores ISP"),
    TARGET_SERVICE("Servidor & Serviço Destino")
}

enum class InfraHealthStatus(val label: String) {
    HEALTHY("Íntegro"),
    DEGRADED("Degradado / Instável"),
    AT_RISK_OF_BREAKAGE("Risco de Quebra")
}

data class SecurityFinding(
    val id: String,
    val title: String,
    val attackType: String,
    val direction: AttackDirection,
    val severity: SecuritySeverity,
    val affectedLayer: InfrastructureLayer,
    val targetDevice: String,
    val evidence: String,
    val canBreakInfrastructure: Boolean,
    val breakageImpactSummary: String,
    val mitigation: String,
    val occurrenceLocation: String = "",
    val maliciousRequestVector: String = "",
    val serviceStopMechanism: String = "",
    val relatedHopIndex: Int? = null,
    val confidencePercent: Int = 90,
    val verificationMethod: String = "Sonda direta"
)

data class InfraLayerAssessment(
    val layer: InfrastructureLayer,
    val deviceLabel: String,
    val status: InfraHealthStatus,
    val willBreakSystem: Boolean,
    val impactDetail: String,
    val exactPoint: String = "",
    val findingCount: Int = 0
)

data class PortExposureResult(
    val port: Int,
    val serviceName: String,
    val isOpen: Boolean,
    val latencyMs: Long? = null,
    val isHighRisk: Boolean = false,
    val riskNote: String = ""
)

data class SecurityAuditReport(
    val targetHost: String = "",
    val targetIp: String = "",
    val scannedAtEpochMs: Long = 0L,
    val riskScore: Int = 0,
    val overallStatusLabel: String = "Aguardando varredura",
    val willBreakAnySystem: Boolean = false,
    val infrastructureVerdict: String = "",
    val findings: List<SecurityFinding> = emptyList(),
    val layerAssessments: List<InfraLayerAssessment> = emptyList(),
    val portExposures: List<PortExposureResult> = emptyList(),
    val routerPortExposures: List<PortExposureResult> = emptyList(),
    val liveSamplesMs: List<Double> = emptyList(),
    val packetLossPercent: Int = 0,
    val jitterMs: Double = 0.0,
    val gatewayAvgMs: Double? = null,
    val gatewayLossPercent: Int = 0,
    val dnsMatchesDoH: Boolean? = null,
    val dohResolvedIps: List<String> = emptyList(),
    val privateDnsActive: Boolean = false,
    val privateDnsServer: String = "",
    val arpTableReadable: Boolean = false,
    val arpDuplicateMacDetected: Boolean = false,
    val arpSummary: String = "",
    val outboundSocketSummary: String = "",
    val suspiciousOutboundCount: Int = 0,
    val tlsDaysUntilExpiry: Long? = null,
    val tlsHostnameVerified: Boolean? = null,
    val securityHeadersPresent: List<String> = emptyList(),
    val securityHeadersMissing: List<String> = emptyList(),
    val vpnOrProxyDetected: Boolean = false,
    val vpnOrProxyNote: String = "",
    val exposedServerBanner: String = "",
    val httpAvailabilityNote: String = "",
    val checksExecutedCount: Int = 7,
    val checksVerifiedCount: Int = 7
) {
    val activeAttackFindings: List<SecurityFinding>
        get() = findings.filter { it.direction != AttackDirection.VULNERABILITY_EXPOSURE }

    val vulnerabilityFindings: List<SecurityFinding>
        get() = findings.filter { it.direction == AttackDirection.VULNERABILITY_EXPOSURE }

    val serviceStoppingFindings: List<SecurityFinding>
        get() = findings.filter { it.canBreakInfrastructure }
}
