package com.example.model

enum class BaselineDeltaStatus(val label: String) {
    IMPROVED("Mais Rápido"),
    STABLE("Estável"),
    DEGRADED("Degradado"),
    CHANGED("Rota / IP Alterado")
}

data class BaselineComparison(
    val baselineTimestampMs: Long,
    val baselineLatencyMs: Double,
    val currentLatencyMs: Double,
    val latencyDeltaMs: Double,
    val latencyDeltaPercent: Int,
    val baselineGatewayMs: Double?,
    val currentGatewayMs: Double?,
    val baselineIp: String,
    val currentIp: String,
    val ipChanged: Boolean,
    val baselineHopCount: Int,
    val currentHopCount: Int,
    val hopsChanged: Boolean,
    val baselineAsnPath: String,
    val currentAsnPath: String,
    val asnChanged: Boolean,
    val baselineRiskScore: Int,
    val currentRiskScore: Int,
    val status: BaselineDeltaStatus,
    val summary: String
)

data class LiveLatencySample(
    val index: Int,
    val timestampLabel: String,
    val gatewayMs: Double?,
    val targetMs: Double?,
    val targetLost: Boolean
)

enum class BufferbloatGrade(val code: String, val label: String, val advice: String) {
    A_PLUS("A+", "Sem Bufferbloat", "Excelente! Fila mínima no roteador mesmo sob carga alta."),
    A("A", "Baixo Atraso", "Ótima estabilidade para videochamadas, jogos e streaming."),
    B("B", "Leve Atraso", "Pequena fila sob carga pesada; bom para uso geral."),
    C("C", "Moderado", "Latência sobe sob download intenso; chamadas podem oscilar."),
    D("D", "Alto", "Fila expressiva no roteador. Recomenda ativar QoS / SQM."),
    F("F", "Severo", "Saturação de buffer no roteador! Ative SQM (CAKE/fq_codel) no roteador.")
}

data class BufferbloatReport(
    val targetHost: String,
    val idleAvgMs: Double,
    val idleJitterMs: Double,
    val loadedAvgMs: Double,
    val loadedMaxMs: Double,
    val bloatDeltaMs: Double,
    val estimatedThroughputMbps: Double,
    val grade: BufferbloatGrade,
    val idleSamplesMs: List<Double>,
    val loadedSamplesMs: List<Double>,
    val measuredAtLabel: String
)

enum class DnsRecordType(val label: String) {
    A("A (IPv4)"),
    AAAA("AAAA (IPv6)"),
    MX("MX (E-mail)"),
    NS("NS (Autoritativo)"),
    TXT("TXT / SPF / DMARC"),
    CAA("CAA (Certificados)")
}

data class DnsRecordEntry(
    val type: DnsRecordType,
    val name: String,
    val ttlSeconds: Int,
    val data: String
)

data class DualStackProbeResult(
    val protocolLabel: String,
    val ipAddress: String,
    val reachable: Boolean,
    val tcpHandshakeMs: Double?,
    val errorNote: String = ""
)

data class AdvancedDnsDualStackReport(
    val domain: String,
    val dohProvider: String,
    val dnssecAuthenticated: Boolean,
    val spfPresent: Boolean,
    val dmarcPresent: Boolean,
    val caaPresent: Boolean,
    val spfSummary: String,
    val dmarcSummary: String,
    val records: List<DnsRecordEntry>,
    val deviceHasIpv4: Boolean,
    val deviceHasGlobalIpv6: Boolean,
    val deviceIpv6Address: String,
    val ipv4Probe: DualStackProbeResult?,
    val ipv6Probe: DualStackProbeResult?,
    val dualStackWinner: String,
    val scannedAtLabel: String
)
