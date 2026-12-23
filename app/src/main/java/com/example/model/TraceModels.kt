package com.example.model

enum class VisualizationTab {
    HOME,
    DEVICE_PROFILE,
    PACKET_TRACER,
    SIMULATION,
    MAP_GEO,
    DETAILS,
    SECURITY,
    TERMINAL,
    WIFI_ANALYZER,
    HISTORY_BASELINE,
    LIVE_MONITOR,
    DNS_DUAL_STACK,
    NET_TOOLS,
    REPORTS
}

enum class GeoViewMode {
    MAP_2D,
    GLOBE_3D
}

enum class DetailsSubTab {
    JOURNEY,
    CLASSROOM
}

enum class TracePhase(val label: String, val stepIndex: Int) {
    IDLE("Pronto para rastrear", 0),
    TELEMETRY("1. Lendo origem e permissões", 1),
    DNS("2. Resolução DNS (UDP/53)", 2),
    TRACEROUTE("3. Rastreando saltos IP (TTL/ICMP)", 3),
    HANDSHAKE("4. Handshake TCP / TLS & HTTP", 4),
    COMPLETED("Rastreamento completo", 5)
}

data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
    val city: String = "",
    val region: String = "",
    val country: String = "",
    val countryCode: String = "",
    val isp: String = "",
    val asn: String = "",
    val org: String = "",
    val domain: String = ""
) {
    val displayLocation: String
        get() = listOfNotNull(
            city.takeIf { it.isNotBlank() },
            countryCode.ifBlank { country }.takeIf { it.isNotBlank() }
        ).joinToString(", ").ifBlank { "Localização Desconhecida" }
}

data class TraceHop(
    val hopNumber: Int,
    val ip: String,
    val hostname: String,
    val rttMs: Double?,
    val geo: GeoPoint?,
    val isRealIcmp: Boolean,
    val isOrigin: Boolean = false,
    val isDestination: Boolean = false,
    val ttlAtHop: Int = hopNumber,
    val roleLabel: String = "Roteador Intermediário",
    val protocolUsed: String = "IPv4 / ICMP",
    val protocols: List<String> = listOf("IPv4", "ICMP"),
    val livePingMs: Double? = null,
    val isPingingLive: Boolean = false,
    val livePingNote: String? = null,
    val realDeviceName: String = "",
    val deviceIdentifier: String = ""
)

data class DnsInspection(
    val inputTarget: String,
    val host: String,
    val scheme: String,
    val port: Int,
    val isRawIpInput: Boolean,
    val resolvedIps: List<String>,
    val primaryIp: String,
    val canonicalHost: String,
    val durationMs: Long,
    val protocolSummary: String,
    val dnsServerIp: String = "",
    val dnsServerName: String = ""
)

data class TransportInspection(
    val protocolLabel: String,
    val port: Int,
    val tcpHandshakeMs: Long?,
    val isTls: Boolean,
    val tlsVersion: String?,
    val cipherSuite: String?,
    val certIssuer: String?,
    val httpProtocol: String?,
    val httpStatusCode: Int?,
    val httpStatusMessage: String?,
    val serverHeader: String?,
    val httpDurationMs: Long?,
    val note: String = ""
)

data class DeviceTelemetry(
    val connectionType: String = "Desconhecida",
    val localIp: String = "127.0.0.1",
    val publicIp: String = "",
    val locationPermissionGranted: Boolean = false,
    val originGeo: GeoPoint? = null,
    val locationSourceLabel: String = "Aguardando permissão",
    val realDeviceName: String = "",
    val deviceIdentifier: String = "",
    val networkInterface: String = "",
    val gatewayIp: String = "",
    val gatewayMac: String = "",
    val gatewayDeviceName: String = "",
    val wifiSsid: String = "",
    val systemDnsIps: List<String> = emptyList()
)

data class PresetTarget(
    val label: String,
    val target: String,
    val badge: String
)

enum class ProtocolFilter(val label: String, val description: String) {
    ALL("Todos", "Exibindo todos os pacotes e PDUs da rota"),
    DNS("DNS", "Consulta UDP/53 para traduzir o domínio em endereço IP"),
    TCP("TCP", "Conexão fim-a-fim TCP (3-Way Handshake) Origem ↔ Destino"),
    TLS("TLS", "Túnel criptografado TLS/SSL na porta 443"),
    HTTP("HTTP", "Requisição e resposta HTTP/HTTPS na camada de aplicação"),
    ICMP("ICMP", "Sondas ICMP (Echo / Time Exceeded) salto a salto pelos roteadores")
}

enum class PduDirection {
    OUTBOUND,
    INBOUND,
    HOP_BY_HOP
}

data class PduOsiLayer(
    val layerNumber: Int,
    val layerName: String,
    val summary: String,
    val isHighlighted: Boolean = true
)

data class PacketTracerEvent(
    val id: Int,
    val timeMs: Double,
    val sourceName: String,
    val sourceIp: String,
    val destName: String,
    val destIp: String,
    val protocol: String,
    val filterCategory: ProtocolFilter,
    val info: String,
    val fromNodeId: String,
    val toNodeId: String,
    val relatedHopIndex: Int?,
    val direction: PduDirection,
    val osiLayers: List<PduOsiLayer>
)

data class TraceSessionState(
    val targetInput: String = "https://google.com",
    val isTracing: Boolean = false,
    val phase: TracePhase = TracePhase.IDLE,
    val telemetry: DeviceTelemetry = DeviceTelemetry(),
    val dns: DnsInspection? = null,
    val hops: List<TraceHop> = emptyList(),
    val transport: TransportInspection? = null,
    val selectedHopIndex: Int? = null,
    val trackCameraOnSelection: Boolean = true,
    val selectedProtocolFilter: ProtocolFilter = ProtocolFilter.ALL,
    val isFilterPanelExpanded: Boolean = true,
    val includeEstimatedBackbone: Boolean = true,
    val natFilteredWarning: Boolean = false,
    val errorMessage: String? = null,
    val showPermissionBanner: Boolean = true,
    val activeTab: VisualizationTab = VisualizationTab.HOME,
    val geoViewMode: GeoViewMode = GeoViewMode.MAP_2D,
    val detailsSubTab: DetailsSubTab = DetailsSubTab.JOURNEY,
    val isPlayingPacket: Boolean = true,
    val packetProgress: Float = 0f,
    val playbackSpeed: Float = 1f,
    val isSimulationMode: Boolean = true,
    val showEventListPanel: Boolean = true,
    val simulationEvents: List<PacketTracerEvent> = emptyList(),
    val activePduEventIndex: Int = 0,
    val inspectedPduEvent: PacketTracerEvent? = null,
    val deviceDisplayName: String = "Dispositivo Local",
    val hasCustomDeviceName: Boolean = false,
    val devicePresentation: String = "Demonstração em aula: acompanhando o caminho do pacote desde este aparelho até o serviço requisitado.",
    val customDestinationServiceName: String = "",
    val autoDetectServiceName: Boolean = true,
    val securityAudit: SecurityAuditReport? = null,
    val isScanningSecurity: Boolean = false,
    val isLiveSecurityMonitorEnabled: Boolean = false,
    val terminalState: LinuxTerminalState = LinuxTerminalState(),
    val wifiReport: WifiAnalysisReport? = null,
    val isScanningWifi: Boolean = false,
    val traceHistory: List<com.example.data.TraceHistoryEntity> = emptyList(),
    val baselineComparison: BaselineComparison? = null,
    val liveLatencySamples: List<LiveLatencySample> = emptyList(),
    val isLiveChartMonitoring: Boolean = false,
    val isRunningBufferbloat: Boolean = false,
    val bufferbloatProgress: Int = 0,
    val bufferbloatStatus: String = "Pronto para testar latência sob carga",
    val bufferbloatReport: BufferbloatReport? = null,
    val advancedDnsReport: AdvancedDnsDualStackReport? = null,
    val isRunningAdvancedDns: Boolean = false,
    val netToolsState: NetToolsState = NetToolsState(),
    val appPreferences: com.example.data.AppPreferences = com.example.data.AppPreferences(),
    val securityOccurrences: List<com.example.data.SecurityOccurrenceEntity> = emptyList(),
    val savedReports: List<com.example.data.SavedReportEntity> = emptyList(),
    val isExportingReport: Boolean = false,
    val lastReportStatus: String? = null,
    val intrusionMonitorState: IntrusionMonitorState = IntrusionMonitorState()
) {
    val effectiveDestinationServiceName: String
        get() = if (!autoDetectServiceName && customDestinationServiceName.isNotBlank()) {
            customDestinationServiceName.trim()
        } else {
            inferRequestedServiceName(targetInput, dns, transport)
        }
    val visibleHops: List<TraceHop>
        get() = if (includeEstimatedBackbone) {
            hops
        } else {
            hops.filter { it.isOrigin || it.isDestination || it.isRealIcmp }
        }

    val filteredHops: List<TraceHop>
        get() = hopsForFilter(selectedProtocolFilter)

    val filteredPduEvents: List<PacketTracerEvent>
        get() = if (selectedProtocolFilter == ProtocolFilter.ALL) {
            simulationEvents
        } else {
            simulationEvents.filter { it.filterCategory == selectedProtocolFilter }
        }

    fun hopsForFilter(filter: ProtocolFilter): List<TraceHop> {
        val base = visibleHops
        if (filter == ProtocolFilter.ALL) return base
        return base.filter { matchesFilter(it, filter) }
    }

    fun countHopsForFilter(filter: ProtocolFilter): Int = hopsForFilter(filter).size

    private fun matchesFilter(hop: TraceHop, filter: ProtocolFilter): Boolean {
        return when (filter) {
            ProtocolFilter.ALL -> true
            ProtocolFilter.DNS -> {
                val hasDnsActivity = dns != null &&
                    (!dns.isRawIpInput || dns.primaryIp == "8.8.8.8" || dns.primaryIp == "1.1.1.1")
                hasDnsActivity && (hop.isOrigin || hop.isDestination || hop.protocols.any {
                    it.contains("DNS", ignoreCase = true) || it.contains("UDP", ignoreCase = true)
                })
            }
            ProtocolFilter.TCP -> {
                val tcpActive = transport?.tcpHandshakeMs != null || hop.protocols.any {
                    it.contains("TCP", ignoreCase = true)
                }
                tcpActive && (hop.isOrigin || hop.isDestination || hop.protocols.any {
                    it.contains("TCP", ignoreCase = true)
                })
            }
            ProtocolFilter.TLS -> {
                val tlsActive = transport?.isTls == true || hop.protocols.any {
                    it.contains("TLS", ignoreCase = true)
                }
                tlsActive && (hop.isOrigin || hop.isDestination || hop.protocols.any {
                    it.contains("TLS", ignoreCase = true)
                })
            }
            ProtocolFilter.HTTP -> {
                val httpActive = transport?.httpStatusCode != null || hop.protocols.any {
                    it.contains("HTTP", ignoreCase = true)
                }
                httpActive && (hop.isOrigin || hop.isDestination || hop.protocols.any {
                    it.contains("HTTP", ignoreCase = true)
                })
            }
            ProtocolFilter.ICMP -> {
                hop.protocols.any { it.contains("ICMP", ignoreCase = true) }
            }
        }
    }
}

fun inferRequestedServiceName(
    targetInput: String,
    dns: DnsInspection?,
    transport: TransportInspection?
): String {
    val host = dns?.host?.lowercase() ?: targetInput.trim()
        .removePrefix("https://")
        .removePrefix("http://")
        .substringBefore("/")
        .substringBefore(":")
        .lowercase()

    val primaryIp = dns?.primaryIp ?: host
    val port = transport?.port ?: dns?.port ?: 443
    val protoTag = when {
        transport?.httpProtocol != null && transport.isTls -> "HTTPS"
        transport?.httpProtocol != null -> "HTTP"
        transport?.isTls == true || port == 443 -> "HTTPS"
        port == 80 -> "HTTP"
        port == 53 -> "DNS"
        else -> "TCP/$port"
    }

    return when {
        primaryIp == "8.8.8.8" || host == "dns.google" -> "Google DNS (UDP/53)"
        primaryIp == "1.1.1.1" || host == "one.one.one.one" -> "Cloudflare DNS (UDP/53)"
        host.contains("google") -> "Google Web ($protoTag)"
        host.contains("github") -> "GitHub ($protoTag)"
        host.contains("wikipedia") -> "Wikipedia ($protoTag)"
        host.contains("registro.br") -> "Registro.br ($protoTag)"
        dns?.isRawIpInput == true -> "Serviço IP ($primaryIp)"
        host.isNotBlank() -> "Serviço $protoTag (${host.take(18)})"
        else -> "Serviço Requisitado"
    }
}

fun isPrivateIpv4(ip: String): Boolean {
    val clean = ip.removeSuffix("*").substringBefore(" ").trim()
    return clean.startsWith("10.") ||
        clean.startsWith("192.168.") ||
        clean.startsWith("127.") ||
        (clean.startsWith("172.") && (clean.split(".").getOrNull(1)?.toIntOrNull() in 16..31))
}

fun isCgnatIpv4(ip: String): Boolean {
    val clean = ip.removeSuffix("*").substringBefore(" ").trim()
    val parts = clean.split(".")
    val a = parts.getOrNull(0)?.toIntOrNull() ?: return false
    val b = parts.getOrNull(1)?.toIntOrNull() ?: return false
    return a == 100 && b in 64..127
}

fun compactServerHostname(raw: String, maxLen: Int = 28): String {
    val clean = raw.trim().trimEnd('.')
    if (clean.length <= maxLen) return clean
    val parts = clean.split(".").filter { it.isNotBlank() }
    if (parts.size >= 3) {
        val lastTwo = "${parts[parts.size - 2]}.${parts.last()}"
        val head = parts.first().take((maxLen - lastTwo.length - 1).coerceAtLeast(6))
        val candidate = "$head.$lastTwo"
        if (candidate.length <= maxLen) return candidate
    }
    return clean.take(maxLen - 1) + "…"
}

fun componentBadgeTag(
    hop: TraceHop,
    index: Int,
    lastIndex: Int,
    gatewayIp: String = ""
): String {
    val cleanIp = hop.ip.removeSuffix("*").substringBefore(" ").trim()
    val isGw = !hop.isOrigin && !hop.isDestination && (
        (gatewayIp.isNotBlank() && cleanIp == gatewayIp) ||
            (gatewayIp.isBlank() && index == 1 && isPrivateIpv4(cleanIp))
        )
    return when {
        hop.isOrigin -> "ORIG"
        hop.isDestination || (lastIndex > 0 && index == lastIndex) -> "SRV"
        isGw -> "GW"
        isCgnatIpv4(cleanIp) -> "CGNAT"
        !hop.isRealIcmp -> if (hop.hostname.contains("IX", ignoreCase = true) || hop.realDeviceName.contains("IX", ignoreCase = true)) "IXP" else "WAN"
        else -> "R${index.coerceAtLeast(1)}"
    }
}

fun formatPacketTracerComponentName(
    hop: TraceHop,
    index: Int,
    lastIndex: Int,
    deviceName: String = "Celular J6 • Aluno",
    destinationServiceName: String = "",
    gatewayIp: String = ""
): String {
    if (hop.isOrigin) return deviceName.trim().ifBlank { "Dispositivo" }

    val cleanIp = hop.ip.removeSuffix("*").substringBefore(" ").trim()
    val cleanReal = hop.realDeviceName.trim()
        .takeIf { it.isNotBlank() && it != hop.ip && it != cleanIp }.orEmpty()
    val cleanHost = hop.hostname.trim()
        .takeIf { it.isNotBlank() && it != hop.ip && it != cleanIp }.orEmpty()
    val cleanIsp = hop.geo?.isp?.trim().orEmpty()
        .takeIf {
            it.isNotBlank() &&
                !it.equals("Roteador / Gateway Local", ignoreCase = true) &&
                !it.equals("Rede Ativa", ignoreCase = true)
        }.orEmpty()
    val cleanOrg = hop.geo?.org?.trim().orEmpty()

    if (hop.isDestination || (lastIndex > 0 && index == lastIndex)) {
        val svc = destinationServiceName.trim()
        val serverHost = when {
            cleanHost.isNotBlank() -> compactServerHostname(cleanHost, 26)
            cleanReal.isNotBlank() && !cleanReal.equals(svc, ignoreCase = true) -> compactServerHostname(cleanReal, 26)
            else -> ""
        }
        return when {
            svc.isNotBlank() -> svc
            serverHost.isNotBlank() -> serverHost
            else -> inferRequestedServiceName(cleanIp, null, null)
        }
    }

    val isGw = (gatewayIp.isNotBlank() && cleanIp == gatewayIp) ||
        (gatewayIp.isBlank() && index == 1 && isPrivateIpv4(cleanIp))
    if (isGw) {
        val gwTitle = when {
            cleanReal.isNotBlank() -> cleanReal
            cleanHost.isNotBlank() && !cleanHost.equals("Gateway / Roteador Local", ignoreCase = true) -> cleanHost
            cleanIsp.isNotBlank() -> cleanIsp
            else -> "Gateway Local ($cleanIp)"
        }
        return "R${index.coerceAtLeast(1)} • $gwTitle"
    }

    if (isCgnatIpv4(cleanIp) || isPrivateIpv4(cleanIp)) {
        val internalTitle = when {
            cleanHost.isNotBlank() && !cleanHost.startsWith("Roteador Wi-Fi", ignoreCase = true) ->
                compactServerHostname(cleanHost, 26)
            cleanReal.isNotBlank() && !cleanReal.startsWith("Roteador Wi-Fi", ignoreCase = true) ->
                compactServerHostname(cleanReal, 26)
            isCgnatIpv4(cleanIp) -> "CGNAT Operadora"
            else -> "Roteador Interno ISP"
        }
        return "R${index.coerceAtLeast(1)} • $internalTitle"
    }

    if (!hop.isRealIcmp) {
        val backboneTitle = when {
            cleanReal.isNotBlank() -> cleanReal
            cleanHost.isNotBlank() -> cleanHost
            cleanIsp.isNotBlank() -> cleanIsp
            else -> "Backbone #${hop.hopNumber.coerceAtLeast(1)}"
        }
        return "R${index.coerceAtLeast(1)} • ${backboneTitle.take(28)}"
    }

    val routerTitle = when {
        cleanHost.isNotBlank() -> compactServerHostname(cleanHost, 28)
        cleanReal.isNotBlank() -> compactServerHostname(cleanReal, 28)
        cleanOrg.isNotBlank() -> "Roteador ${cleanOrg.take(22)}"
        cleanIsp.isNotBlank() -> "Roteador ${cleanIsp.take(22)}"
        else -> "Roteador ISP ($cleanIp)"
    }
    return "R${index.coerceAtLeast(1)} • $routerTitle"
}

fun formatComponentRoleSubtitle(
    hop: TraceHop,
    wifiSsid: String = "",
    gatewayIp: String = "",
    destinationServiceName: String = ""
): String {
    val cleanIp = hop.ip.removeSuffix("*").substringBefore(" ").trim()
    val cleanCity = hop.geo?.city?.trim().orEmpty()
        .takeIf {
            it.isNotBlank() &&
                it.lowercase() !in genericGeoPlaceholders &&
                !it.startsWith("Nó Backbone", ignoreCase = true)
        }.orEmpty()
    val cleanIsp = hop.geo?.isp?.trim().orEmpty()
        .takeIf {
            it.isNotBlank() &&
                !it.equals("Roteador / Gateway Local", ignoreCase = true) &&
                !it.equals("Roteador Local", ignoreCase = true)
        }.orEmpty()
    val cleanHost = hop.hostname.trim()
        .takeIf { it.isNotBlank() && it != hop.ip && it != cleanIp }.orEmpty()
    val place = listOfNotNull(
        cleanCity.takeIf { it.isNotBlank() },
        hop.geo?.countryCode?.takeIf { it.isNotBlank() }
    ).joinToString(", ")

    val isGw = !hop.isOrigin && !hop.isDestination && (
        (gatewayIp.isNotBlank() && cleanIp == gatewayIp) ||
            (gatewayIp.isBlank() && hop.hopNumber == 1 && isPrivateIpv4(cleanIp))
        )

    return when {
        hop.isOrigin -> {
            listOfNotNull(
                wifiSsid.takeIf { it.isNotBlank() }?.let { "Wi-Fi: $it" },
                cleanCity.takeIf { it.isNotBlank() }
            ).joinToString(" • ").ifBlank { "Dispositivo de Origem" }
        }
        hop.isDestination -> {
            val hostHint = cleanHost.takeIf {
                it.isNotBlank() && !it.equals(destinationServiceName, ignoreCase = true)
            }?.let { compactServerHostname(it, 26) }
            listOfNotNull(
                hostHint,
                place.takeIf { it.isNotBlank() },
                cleanIsp.takeIf { it.isNotBlank() && hostHint == null }
            ).distinct().joinToString(" • ").ifBlank { "Servidor Destino" }
        }
        isGw -> {
            listOfNotNull(
                "Gateway LAN",
                wifiSsid.takeIf { it.isNotBlank() }?.let { "Wi-Fi: $it" }
            ).joinToString(" • ")
        }
        isCgnatIpv4(cleanIp) -> {
            listOfNotNull("CGNAT (Operadora)", cleanIsp.takeIf { it.isNotBlank() && it != "CGNAT Operadora" })
                .joinToString(" • ")
        }
        isPrivateIpv4(cleanIp) -> "Roteador Privado / Rede Interna"
        !hop.isRealIcmp -> {
            listOfNotNull(
                "Backbone Estimado",
                place.takeIf { it.isNotBlank() } ?: cleanIsp.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
        }
        else -> {
            listOfNotNull(
                cleanIsp.takeIf { it.isNotBlank() },
                place.takeIf { it.isNotBlank() }
            ).joinToString(" • ").ifBlank { "Roteador Intermediário ISP" }
        }
    }
}

private val genericGeoPlaceholders = setOf(
    "localização desconhecida",
    "origem local",
    "servidor destino",
    "rede local",
    "seu dispositivo",
    "sua localização (gps)"
)

fun resolveHopOriginName(hop: TraceHop): String {
    val cleanCity = hop.geo?.city?.trim().orEmpty()
        .takeIf {
            it.isNotBlank() &&
                it.lowercase() !in genericGeoPlaceholders &&
                !it.startsWith("Nó Backbone", ignoreCase = true)
        }.orEmpty()

    val cleanIsp = hop.geo?.isp?.trim().orEmpty()
        .takeIf {
            it.isNotBlank() &&
                !it.equals("Roteador / Gateway Local", ignoreCase = true) &&
                !it.equals("Rede Ativa", ignoreCase = true) &&
                !it.equals("Operadora / IXP Metropolitana", ignoreCase = true)
        }.orEmpty()

    val cleanCountry = hop.geo?.country?.trim().orEmpty()
    val cleanHost = hop.hostname.trim()
        .takeIf {
            it.isNotBlank() &&
                it != hop.ip &&
                !it.equals("Gateway / Roteador Local", ignoreCase = true) &&
                !it.equals("ixp-metropolitano.backbone", ignoreCase = true)
        }.orEmpty()

    if (isPrivateIpv4(hop.ip)) {
        return if (cleanCity.isNotBlank()) "Wi-Fi Local ($cleanCity)" else "Roteador Wi-Fi Local"
    }

    if (!hop.isRealIcmp) {
        return when {
            cleanCity.isNotBlank() && cleanHost.contains("IX", ignoreCase = true) -> "$cleanCity (IXP)"
            cleanCity.isNotBlank() -> "$cleanCity (Backbone)"
            cleanIsp.isNotBlank() -> cleanIsp.take(24)
            else -> "Backbone #${hop.hopNumber.coerceAtLeast(1)}"
        }
    }

    return when {
        cleanCity.isNotBlank() -> cleanCity
        cleanIsp.isNotBlank() -> cleanIsp.take(24)
        cleanCountry.isNotBlank() -> cleanCountry
        cleanHost.isNotBlank() -> cleanHost.substringBefore(".").take(22)
        else -> "Roteador ISP"
    }
}

fun formatRouterHopLabel(
    hop: TraceHop,
    index: Int,
    lastIndex: Int,
    deviceName: String = "Celular J6 • Aluno",
    destinationServiceName: String = ""
): String {
    return when {
        hop.isOrigin -> deviceName.trim().ifBlank { "Dispositivo" }
        hop.isDestination || (lastIndex > 0 && index == lastIndex) -> {
            destinationServiceName.trim()
                .ifBlank { inferRequestedServiceName(hop.hostname.ifBlank { hop.ip }, null, null) }
        }
        else -> {
            val routerNum = index.coerceAtLeast(1)
            "R$routerNum = ${resolveHopOriginName(hop)}"
        }
    }
}

fun shortNodeMeaning(
    hop: TraceHop,
    destinationServiceName: String = ""
): String {
    val realName = hop.realDeviceName.trim()
        .takeIf { it.isNotBlank() && it != hop.ip }
    if (realName != null) {
        return realName
    }

    val cleanCity = hop.geo?.city?.trim().orEmpty()
        .takeIf {
            it.isNotBlank() &&
                it.lowercase() !in genericGeoPlaceholders &&
                !it.startsWith("Nó Backbone", ignoreCase = true)
        }.orEmpty()
    val cleanIsp = hop.geo?.isp?.trim().orEmpty()
        .takeIf { it.isNotBlank() && !it.equals("Roteador / Gateway Local", ignoreCase = true) }
        .orEmpty()

    return when {
        hop.isOrigin -> cleanCity.ifBlank { "Dispositivo Origem" }
        hop.isDestination -> {
            val place = cleanCity.ifBlank { hop.geo?.country.orEmpty() }
            listOfNotNull(
                place.takeIf { it.isNotBlank() },
                cleanIsp.takeIf { it.isNotBlank() }
            ).joinToString(" • ").ifBlank {
                destinationServiceName.ifBlank { "Servidor Destino" }
            }
        }
        isPrivateIpv4(hop.ip) -> "Roteador Wi-Fi (Rede Local)"
        !hop.isRealIcmp -> cleanIsp.ifBlank { "Backbone / Troca de Tráfego" }
        else -> cleanIsp.ifBlank { cleanCity.ifBlank { "Roteador de Operadora" } }
    }
}

fun shortNodeIdentifier(hop: TraceHop): String {
    val explicit = hop.deviceIdentifier.trim()
    if (explicit.isNotBlank()) return explicit
    val asn = hop.geo?.asn?.trim()?.takeIf { it.isNotBlank() }
    return if (asn != null) "${hop.ip} • $asn" else hop.ip
}

fun friendlyHopMeaning(
    hop: TraceHop,
    dns: DnsInspection? = null,
    transport: TransportInspection? = null,
    destinationServiceName: String = ""
): String {
    val loc = hop.geo?.displayLocation?.takeIf { it != "Localização Desconhecida" }
    val isp = hop.geo?.isp?.trim().orEmpty()
        .takeIf { it.isNotBlank() && !it.equals("Roteador / Gateway Local", ignoreCase = true) }

    return when {
        hop.isOrigin -> {
            val originPlace = loc?.let { " localizado em $it" }.orEmpty()
            "Seu aparelho na rede${originPlace} — ponto de partida que envia o pedido até o destino."
        }
        hop.isDestination -> {
            val svc = destinationServiceName.ifBlank {
                inferRequestedServiceName(dns?.host ?: hop.hostname.ifBlank { hop.ip }, dns, transport)
            }
            val owner = listOfNotNull(isp, loc).joinToString(" • ")
            if (owner.isNotBlank()) {
                "Significado: servidor do serviço '$svc' ($owner), que responde à sua requisição."
            } else {
                "Significado: servidor final do serviço '$svc' que responde à sua requisição."
            }
        }
        isPrivateIpv4(hop.ip) -> {
            val cityHint = loc?.let { " em $it" }.orEmpty()
            "Significado: IP privado da rede local — é o roteador Wi-Fi/modem$cityHint que liga seu celular à internet."
        }
        !hop.isRealIcmp -> {
            val cityHint = hop.geo?.city?.takeIf { it.isNotBlank() && !it.startsWith("Nó Backbone") }
            if (cityHint != null) {
                "Significado: ponto de fibra/troca de tráfego em $cityHint (estimado porque o firewall/NAT ocultou o IP real)."
            } else {
                "Significado: roteador intermediário da operadora no caminho (estimado porque o NAT ocultou a resposta ICMP)."
            }
        }
        else -> {
            val opText = isp?.let { "da operadora $it " }.orEmpty()
            val locText = loc?.let { "em $it " }.orEmpty()
            "Significado: roteador ${opText}${locText}que recebe o pacote e encaminha para o próximo salto da rota."
        }
    }
}

