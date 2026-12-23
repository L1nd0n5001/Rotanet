package com.example.model

enum class NetToolSection(val label: String) {
    SUBNET("IP / CIDR"),
    WHOIS("WHOIS / RDAP"),
    MTU("MTU Test"),
    TCP("TCP Diag"),
    DHCP("DHCP / Link")
}

data class SubnetCalculationResult(
    val input: String,
    val ipAddress: String,
    val prefixLength: Int,
    val subnetMask: String,
    val wildcardMask: String,
    val networkAddress: String,
    val broadcastAddress: String,
    val firstUsableHost: String,
    val lastUsableHost: String,
    val totalAddresses: Long,
    val usableHosts: Long,
    val ipClass: String,
    val scope: String,
    val ipBinary: String,
    val maskBinary: String,
    val ipv6SuggestedPrefix: String,
    val technicalNote: String,
    val recommendation: String
)

data class Ipv6AnalysisResult(
    val input: String,
    val expanded: String,
    val compressed: String,
    val prefixLength: Int,
    val addressType: String,
    val scope: String,
    val totalSubnetsAt64: String,
    val technicalNote: String
)

data class WhoisRdapResult(
    val query: String,
    val source: String,
    val entityName: String,
    val handle: String,
    val asn: String,
    val country: String,
    val registrar: String,
    val statusList: List<String>,
    val abuseContact: String,
    val nameservers: List<String>,
    val registrationDate: String,
    val expirationDate: String,
    val networkRange: String,
    val rawExcerpt: String,
    val fetchedAtLabel: String,
    val errorMessage: String? = null,
    val recommendation: String = ""
)

data class MtuProbeStep(
    val payloadBytes: Int,
    val ipPacketBytes: Int,
    val success: Boolean,
    val rttMs: Double?,
    val note: String
)

data class MtuTestResult(
    val targetHost: String,
    val methodUsed: String,
    val interfaceMtu: Int?,
    val maxWorkingPayloadBytes: Int,
    val estimatedPathMtu: Int,
    val recommendedTcpMss: Int,
    val fragmentationRisk: String,
    val steps: List<MtuProbeStep>,
    val testedAtLabel: String,
    val technicalExplanation: String,
    val recommendation: String,
    val errorMessage: String? = null
)

data class TcpPortDiagnostic(
    val port: Int,
    val serviceName: String,
    val reachable: Boolean,
    val statusLabel: String,
    val minMs: Double?,
    val avgMs: Double?,
    val maxMs: Double?,
    val jitterMs: Double?,
    val lossPercent: Int,
    val samplesMs: List<Double>,
    val errorDetail: String = ""
)

data class TcpDiagnosticsResult(
    val targetHost: String,
    val resolvedIp: String,
    val attemptsPerPort: Int,
    val results: List<TcpPortDiagnostic>,
    val testedAtLabel: String,
    val technicalExplanation: String,
    val recommendation: String,
    val errorMessage: String? = null
)

data class DhcpLinkDiagnostics(
    val interfaceName: String,
    val transportLabel: String,
    val ipAddress: String,
    val subnetMask: String,
    val prefixLength: Int?,
    val gatewayIp: String,
    val dhcpServerIp: String,
    val dnsServers: List<String>,
    val privateDnsActive: Boolean,
    val privateDnsServer: String,
    val domains: String,
    val leaseDurationSeconds: Int?,
    val mtu: Int?,
    val linkDownstreamKbps: Int?,
    val linkUpstreamKbps: Int?,
    val wifiLinkSpeedMbps: Int?,
    val wifiRssiDbm: Int?,
    val wifiFrequencyMhz: Int?,
    val routesSummary: List<String>,
    val ipv6Addresses: List<String>,
    val capturedAtLabel: String,
    val alerts: List<String>,
    val recommendation: String
)

data class NetToolsState(
    val activeSection: NetToolSection = NetToolSection.SUBNET,
    val subnetInput: String = "192.168.1.25/24",
    val subnetResult: SubnetCalculationResult? = null,
    val ipv6Input: String = "2804:14c:100::1/64",
    val ipv6Result: Ipv6AnalysisResult? = null,
    val subnetError: String? = null,
    val whoisQuery: String = "",
    val isRunningWhois: Boolean = false,
    val whoisResult: WhoisRdapResult? = null,
    val mtuTarget: String = "1.1.1.1",
    val isRunningMtu: Boolean = false,
    val mtuResult: MtuTestResult? = null,
    val tcpTarget: String = "google.com",
    val tcpPortsInput: String = "80,443,53,22",
    val isRunningTcp: Boolean = false,
    val tcpResult: TcpDiagnosticsResult? = null,
    val isRefreshingDhcp: Boolean = false,
    val dhcpResult: DhcpLinkDiagnostics? = null
)

enum class ReportFormat(val extension: String, val mimeType: String, val label: String) {
    PDF("pdf", "application/pdf", "PDF"),
    CSV("csv", "text/csv", "CSV"),
    JSON("json", "application/json", "JSON")
}

data class ExportedReportSummary(
    val fileName: String,
    val absolutePath: String,
    val format: ReportFormat,
    val sizeBytes: Long,
    val createdAtMs: Long,
    val targetHost: String
)
