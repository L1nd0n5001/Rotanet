package com.example

import com.example.model.GeoPoint
import com.example.model.TraceHop
import com.example.model.TraceSessionState
import com.example.network.WorldMapGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class ExampleUnitTest {
    @Test
    fun spherePoint_isUnitLength() {
        val p = WorldMapGeometry.latLonToSphere(-23.5505, -46.6333)
        val len = sqrt(p.x * p.x + p.y * p.y + p.z * p.z)
        assertEquals(1.0f, len, 0.001f)
    }

    @Test
    fun greatCircle_preservesEndpoints() {
        val pts = WorldMapGeometry.interpolateGreatCircle(-23.55, -46.63, 37.38, -122.08, 10)
        assertEquals(11, pts.size)
        assertEquals(-23.55, pts.first().first, 0.01)
        assertEquals(37.38, pts.last().first, 0.01)
    }

    @Test
    fun sessionState_filtersEstimatedBackboneWhenDisabled() {
        val hops = listOf(
            TraceHop(0, "1.1.1.1", "origin", 0.0, GeoPoint(0.0, 0.0), isRealIcmp = true, isOrigin = true),
            TraceHop(1, "198.18.1.1*", "ixp", 12.0, GeoPoint(10.0, 10.0), isRealIcmp = false),
            TraceHop(2, "8.8.8.8", "dns.google", 25.0, GeoPoint(37.0, -122.0), isRealIcmp = true, isDestination = true)
        )
        val state = TraceSessionState(hops = hops, includeEstimatedBackbone = false)
        assertEquals(2, state.visibleHops.size)
        assertTrue(state.visibleHops.none { !it.isRealIcmp })
    }

    @Test
    fun hopDetail_preservesProtocolsAndLivePing() {
        val hop = TraceHop(
            hopNumber = 3,
            ip = "8.8.8.8",
            hostname = "dns.google",
            rttMs = 24.5,
            geo = GeoPoint(37.3861, -122.0839, "Mountain View", countryCode = "US"),
            isRealIcmp = true,
            isDestination = true,
            protocols = listOf("TCP", "TLS/HTTPS", "ICMP", "IPv4"),
            livePingMs = 19.2,
            livePingNote = "ICMP Echo Reply ao vivo"
        )
        assertEquals(4, hop.protocols.size)
        assertTrue(hop.protocols.contains("TCP"))
        assertTrue(hop.protocols.contains("ICMP"))
        assertEquals(19.2, hop.livePingMs!!, 0.01)
    }

    @Test
    fun protocolFilter_isolatesMatchingProtocolHops() {
        val origin = TraceHop(
            hopNumber = 0,
            ip = "192.168.1.2",
            hostname = "device",
            rttMs = 0.0,
            geo = GeoPoint(0.0, 0.0),
            isRealIcmp = true,
            isOrigin = true,
            protocols = listOf("DNS", "UDP", "TCP", "TLS", "HTTP", "ICMP", "IPv4")
        )
        val router = TraceHop(
            hopNumber = 1,
            ip = "200.160.1.1",
            hostname = "isp-router",
            rttMs = 12.0,
            geo = GeoPoint(5.0, 5.0),
            isRealIcmp = true,
            protocols = listOf("ICMP", "IPv4")
        )
        val dest = TraceHop(
            hopNumber = 2,
            ip = "142.250.0.1",
            hostname = "google.com",
            rttMs = 30.0,
            geo = GeoPoint(37.0, -122.0),
            isRealIcmp = true,
            isDestination = true,
            protocols = listOf("TCP", "TLS", "HTTP", "ICMP", "DNS", "IPv4")
        )

        val state = TraceSessionState(
            hops = listOf(origin, router, dest),
            dns = com.example.model.DnsInspection(
                inputTarget = "https://google.com",
                host = "google.com",
                scheme = "https",
                port = 443,
                isRawIpInput = false,
                resolvedIps = listOf("142.250.0.1"),
                primaryIp = "142.250.0.1",
                canonicalHost = "google.com",
                durationMs = 14,
                protocolSummary = "DNS"
            ),
            transport = com.example.model.TransportInspection(
                protocolLabel = "HTTPS",
                port = 443,
                tcpHandshakeMs = 18,
                isTls = true,
                tlsVersion = "TLSv1.3",
                cipherSuite = "TLS_AES_128_GCM_SHA256",
                certIssuer = "Google Trust Services",
                httpProtocol = "H2",
                httpStatusCode = 200,
                httpStatusMessage = "OK",
                serverHeader = "gws",
                httpDurationMs = 32
            )
        )

        assertEquals(3, state.hopsForFilter(com.example.model.ProtocolFilter.ALL).size)
        assertEquals(3, state.hopsForFilter(com.example.model.ProtocolFilter.ICMP).size)
        assertEquals(2, state.hopsForFilter(com.example.model.ProtocolFilter.TCP).size)
        assertEquals(2, state.hopsForFilter(com.example.model.ProtocolFilter.TLS).size)
        assertEquals(2, state.hopsForFilter(com.example.model.ProtocolFilter.HTTP).size)
        assertEquals(2, state.hopsForFilter(com.example.model.ProtocolFilter.DNS).size)
    }

    @Test
    fun packetTracerBuilder_buildsOrderedPdusAndSupportsProtocolFiltering() {
        val telemetry = com.example.model.DeviceTelemetry(
            connectionType = "Wi-Fi",
            localIp = "192.168.1.15",
            publicIp = "200.10.20.30"
        )
        val dns = com.example.model.DnsInspection(
            inputTarget = "https://google.com",
            host = "google.com",
            scheme = "https",
            port = 443,
            isRawIpInput = false,
            resolvedIps = listOf("142.250.0.1"),
            primaryIp = "142.250.0.1",
            canonicalHost = "google.com",
            durationMs = 12,
            protocolSummary = "DNS"
        )
        val hops = listOf(
            TraceHop(0, "200.10.20.30", "Dispositivo", 0.0, GeoPoint(0.0, 0.0), isRealIcmp = true, isOrigin = true),
            TraceHop(1, "192.168.1.1", "Gateway", 2.0, GeoPoint(0.1, 0.1), isRealIcmp = true),
            TraceHop(2, "142.250.0.1", "google.com", 25.0, GeoPoint(37.0, -122.0), isRealIcmp = true, isDestination = true)
        )
        val transport = com.example.model.TransportInspection(
            protocolLabel = "HTTPS",
            port = 443,
            tcpHandshakeMs = 18,
            isTls = true,
            tlsVersion = "TLSv1.3",
            cipherSuite = "TLS_AES_128_GCM_SHA256",
            certIssuer = "Google Trust Services",
            httpProtocol = "H2",
            httpStatusCode = 200,
            httpStatusMessage = "OK",
            serverHeader = "gws",
            httpDurationMs = 30
        )

        val events = com.example.model.PacketTracerBuilder.buildEvents(telemetry, dns, hops, transport)
        // 2 DNS + 2 ICMP + 3 TCP + 2 TLS + 2 HTTP = 11 PDU events
        assertEquals(11, events.size)
        assertEquals("DNS", events.first().protocol)
        assertTrue(events.last().protocol.contains("HTTP"))
        assertTrue(events.all { it.osiLayers.isNotEmpty() })

        val filteredState = TraceSessionState(
            hops = hops,
            dns = dns,
            transport = transport,
            simulationEvents = events,
            selectedProtocolFilter = com.example.model.ProtocolFilter.TCP
        )
        assertEquals(3, filteredState.filteredPduEvents.size)
    }

    @Test
    fun destinationServiceName_infersFromTargetAndHonorsCustomOverride() {
        val inferredDns = com.example.model.inferRequestedServiceName("8.8.8.8", null, null)
        assertEquals("Google DNS (UDP/53)", inferredDns)

        val inferredGoogle = com.example.model.inferRequestedServiceName("https://google.com", null, null)
        assertEquals("Google Web (HTTPS)", inferredGoogle)

        val autoState = TraceSessionState(
            targetInput = "https://github.com",
            deviceDisplayName = "Celular J6 • Turma B",
            customDestinationServiceName = "Repositório Escolar",
            autoDetectServiceName = true
        )
        assertEquals("GitHub (HTTPS)", autoState.effectiveDestinationServiceName)

        val customState = autoState.copy(autoDetectServiceName = false)
        assertEquals("Repositório Escolar", customState.effectiveDestinationServiceName)
    }

    @Test
    fun packetTracerBuilder_usesCustomDeviceAndServiceNamesInEvents() {
        val telemetry = com.example.model.DeviceTelemetry(
            connectionType = "Wi-Fi",
            localIp = "192.168.1.15",
            publicIp = "200.10.20.30"
        )
        val dns = com.example.model.DnsInspection(
            inputTarget = "https://google.com",
            host = "google.com",
            scheme = "https",
            port = 443,
            isRawIpInput = false,
            resolvedIps = listOf("142.250.0.1"),
            primaryIp = "142.250.0.1",
            canonicalHost = "google.com",
            durationMs = 12,
            protocolSummary = "DNS"
        )
        val hops = listOf(
            TraceHop(0, "200.10.20.30", "Celular J6 • Aula", 0.0, GeoPoint(0.0, 0.0), isRealIcmp = true, isOrigin = true),
            TraceHop(1, "142.250.0.1", "google.com", 25.0, GeoPoint(37.0, -122.0), isRealIcmp = true, isDestination = true)
        )
        val events = com.example.model.PacketTracerBuilder.buildEvents(
            telemetry = telemetry,
            dns = dns,
            visibleHops = hops,
            transport = null,
            deviceName = "Celular J6 • Aula",
            destinationServiceName = "Portal de Pesquisas HTTPS"
        )
        assertTrue(events.any { it.sourceName.contains("Celular J6") })
        assertTrue(events.any { it.destName.contains("Portal de Pesquisas") })
    }

    @Test
    fun routerHopLabel_showsOriginCityAndSimpleIpMeaning() {
        val origin = TraceHop(
            hopNumber = 0,
            ip = "200.10.20.30",
            hostname = "Celular",
            rttMs = 0.0,
            geo = GeoPoint(-8.286, -35.035, city = "Cabo de Santo Agostinho", country = "Brasil", countryCode = "BR", isp = "Vivo"),
            isRealIcmp = true,
            isOrigin = true
        )
        val localRouter = TraceHop(
            hopNumber = 1,
            ip = "192.168.1.1",
            hostname = "Gateway",
            rttMs = 2.0,
            geo = GeoPoint(-8.286, -35.035, city = "Cabo de Santo Agostinho", country = "Brasil", countryCode = "BR"),
            isRealIcmp = true
        )
        val ispRouter = TraceHop(
            hopNumber = 2,
            ip = "189.40.10.1",
            hostname = "edge-cabo.isp.net",
            rttMs = 11.4,
            geo = GeoPoint(-8.286, -35.035, city = "Cabo de Santo Agostinho", country = "Brasil", countryCode = "BR", isp = "Claro Brasil"),
            isRealIcmp = true
        )
        val dest = TraceHop(
            hopNumber = 3,
            ip = "8.8.8.8",
            hostname = "dns.google",
            rttMs = 24.0,
            geo = GeoPoint(37.386, -122.084, city = "Mountain View", country = "EUA", countryCode = "US", isp = "Google LLC"),
            isRealIcmp = true,
            isDestination = true
        )

        assertEquals(
            "R1 = Wi-Fi Local (Cabo de Santo Agostinho)",
            com.example.model.formatRouterHopLabel(localRouter, index = 1, lastIndex = 3)
        )
        assertEquals(
            "R2 = Cabo de Santo Agostinho",
            com.example.model.formatRouterHopLabel(ispRouter, index = 2, lastIndex = 3)
        )
        assertEquals(
            "Google DNS (UDP/53)",
            com.example.model.formatRouterHopLabel(dest, index = 3, lastIndex = 3, destinationServiceName = "Google DNS (UDP/53)")
        )

        val localMeaning = com.example.model.friendlyHopMeaning(localRouter)
        assertTrue(localMeaning.contains("roteador Wi-Fi", ignoreCase = true))

        val ispMeaning = com.example.model.friendlyHopMeaning(ispRouter)
        assertTrue(ispMeaning.contains("Claro Brasil") && ispMeaning.contains("Cabo de Santo Agostinho"))

        val originMeaning = com.example.model.friendlyHopMeaning(origin)
        assertTrue(originMeaning.contains("Cabo de Santo Agostinho"))
    }

    @Test
    fun realDeviceIdentity_prefersRealNameAndIdentifierAcrossNodesAndPdus() {
        val routerWithRealIdentity = TraceHop(
            hopNumber = 1,
            ip = "192.168.1.1",
            hostname = "router.local",
            rttMs = 3.2,
            geo = GeoPoint(-8.286, -35.035, city = "Cabo de Santo Agostinho", countryCode = "BR"),
            isRealIcmp = true,
            realDeviceName = "Roteador TP-Link",
            deviceIdentifier = "192.168.1.1 • MAC DC:FE:07:11:22:33"
        )
        val ispWithoutExplicitId = TraceHop(
            hopNumber = 2,
            ip = "200.160.2.1",
            hostname = "gw.br",
            rttMs = 14.0,
            geo = GeoPoint(-23.55, -46.63, city = "São Paulo", countryCode = "BR", isp = "NIC.br", asn = "AS22548"),
            isRealIcmp = true
        )

        assertEquals("Roteador TP-Link", com.example.model.shortNodeMeaning(routerWithRealIdentity))
        assertEquals(
            "192.168.1.1 • MAC DC:FE:07:11:22:33",
            com.example.model.shortNodeIdentifier(routerWithRealIdentity)
        )
        assertEquals("200.160.2.1 • AS22548", com.example.model.shortNodeIdentifier(ispWithoutExplicitId))

        val telemetry = com.example.model.DeviceTelemetry(
            connectionType = "Wi-Fi",
            localIp = "192.168.1.25",
            publicIp = "200.10.20.30",
            realDeviceName = "Samsung Galaxy J6",
            deviceIdentifier = "ID-A1B2C3 • 192.168.1.25 • wlan0",
            gatewayIp = "192.168.1.1",
            gatewayDeviceName = "Roteador TP-Link"
        )
        val dns = com.example.model.DnsInspection(
            inputTarget = "https://google.com",
            host = "google.com",
            scheme = "https",
            port = 443,
            isRawIpInput = false,
            resolvedIps = listOf("142.250.0.1"),
            primaryIp = "142.250.0.1",
            canonicalHost = "google.com",
            durationMs = 11,
            protocolSummary = "DNS",
            dnsServerIp = "1.1.1.1",
            dnsServerName = "Cloudflare DNS (one.one.one.one)"
        )
        val origin = TraceHop(
            hopNumber = 0,
            ip = "192.168.1.25",
            hostname = "Samsung Galaxy J6",
            rttMs = 0.0,
            geo = GeoPoint(-8.286, -35.035),
            isRealIcmp = true,
            isOrigin = true,
            realDeviceName = "Samsung Galaxy J6",
            deviceIdentifier = "ID-A1B2C3 • 192.168.1.25 • wlan0"
        )
        val dest = TraceHop(
            hopNumber = 2,
            ip = "142.250.0.1",
            hostname = "gru06s72-in-f14.1e100.net",
            rttMs = 22.0,
            geo = GeoPoint(-23.55, -46.63, city = "São Paulo", countryCode = "BR", isp = "Google LLC", asn = "AS15169"),
            isRealIcmp = true,
            isDestination = true,
            realDeviceName = "gru06s72-in-f14.1e100.net",
            deviceIdentifier = "142.250.0.1 • AS15169 • TCP/443"
        )

        val events = com.example.model.PacketTracerBuilder.buildEvents(
            telemetry = telemetry,
            dns = dns,
            visibleHops = listOf(origin, routerWithRealIdentity, dest),
            transport = null,
            deviceName = telemetry.realDeviceName,
            destinationServiceName = "Google Web (HTTPS)"
        )

        val dnsReq = events.first()
        assertTrue(dnsReq.destName.startsWith("Cloudflare DNS"))
        assertEquals("1.1.1.1", dnsReq.destIp)
        assertTrue(dnsReq.sourceIp.contains("ID-A1B2C3"))
        assertTrue(dnsReq.osiLayers.any { it.summary.contains("Roteador TP-Link") })
    }

    @Test
    fun securityAuditEngine_detectsInboundOutboundAttacksAndInfrastructureBreakage() {
        val telemetry = com.example.model.DeviceTelemetry(
            connectionType = "Wi-Fi",
            localIp = "192.168.1.25",
            publicIp = "200.10.20.30",
            realDeviceName = "Samsung SM-J600GT",
            deviceIdentifier = "ID-A1B2C3 • wlan0",
            gatewayIp = "192.168.1.1",
            gatewayDeviceName = "Roteador TP-Link"
        )
        val dns = com.example.model.DnsInspection(
            inputTarget = "https://portal.escola.br",
            host = "portal.escola.br",
            scheme = "https",
            port = 443,
            isRawIpInput = false,
            resolvedIps = listOf("185.10.10.5"),
            primaryIp = "185.10.10.5",
            canonicalHost = "portal.escola.br",
            durationMs = 15,
            protocolSummary = "DNS",
            dnsServerIp = "192.168.1.1",
            dnsServerName = "DNS Roteador"
        )

        // 1. Healthy baseline
        val healthy = com.example.network.SecurityAuditEngine.evaluateAuditReport(
            targetHost = "portal.escola.br",
            targetIp = "185.10.10.5",
            telemetry = telemetry,
            dns = dns,
            hops = emptyList(),
            transport = com.example.model.TransportInspection(
                protocolLabel = "HTTPS (H2 + TLSv1.3)",
                port = 443,
                tcpHandshakeMs = 18,
                isTls = true,
                tlsVersion = "TLSv1.3",
                cipherSuite = "TLS_AES_128_GCM_SHA256",
                certIssuer = "Let's Encrypt",
                httpProtocol = "H2",
                httpStatusCode = 200,
                httpStatusMessage = "OK",
                serverHeader = "nginx",
                httpDurationMs = 24
            ),
            arpCheck = com.example.network.SecurityAuditEngine.ArpCheckResult(
                readable = true,
                entryCount = 3,
                duplicateMacDetected = false,
                duplicateDetails = "",
                summary = "3 nós sem conflito"
            ),
            socketCheck = com.example.network.SecurityAuditEngine.OutboundSocketCheckResult(
                readable = true,
                totalEstablished = 4,
                synSentCount = 0,
                suspiciousRemotePorts = emptyList(),
                summary = "4 conexões ativas"
            ),
            privateDnsActive = true,
            privateDnsServer = "dns.google",
            vpnOrProxyDetected = false,
            vpnOrProxyNote = "",
            dnsMatchesDoH = true,
            dohResolvedIps = listOf("185.10.10.5"),
            tlsHeaders = com.example.network.SecurityAuditEngine.TlsHeaderCheckResult(
                tlsVersion = "TLSv1.3",
                cipherSuite = "TLS_AES_128_GCM_SHA256",
                daysUntilExpiry = 60,
                presentHeaders = listOf("HSTS", "CSP"),
                missingHeaders = emptyList()
            ),
            portExposures = listOf(
                com.example.model.PortExposureResult(443, "HTTPS", isOpen = true, latencyMs = 18)
            ),
            liveSamplesMs = listOf(18.0, 20.0, 19.0, 21.0, 19.0),
            packetLossPercent = 0,
            jitterMs = 1.5,
            deviceApiLevel = 33
        )
        assertEquals(0, healthy.riskScore)
        assertEquals(false, healthy.willBreakAnySystem)
        assertTrue(healthy.activeAttackFindings.isEmpty())
        assertTrue(healthy.layerAssessments.all { it.status == com.example.model.InfraHealthStatus.HEALTHY })

        // 2. Attacked & breaking infrastructure scenario (with route hops, HTTP 503, exposed Server version)
        val routeHops = listOf(
            TraceHop(0, "192.168.1.25", "SM-J600GT", 0.0, GeoPoint(-8.28, -35.03), isRealIcmp = true, isOrigin = true),
            TraceHop(1, "192.168.1.1", "Roteador TP-Link", 3.0, GeoPoint(-8.28, -35.03), isRealIcmp = true),
            TraceHop(2, "200.160.1.1", "core-sp.isp.net", 215.0, GeoPoint(-23.55, -46.63, city = "São Paulo"), isRealIcmp = true, realDeviceName = "Roteador Core SP"),
            TraceHop(3, "185.10.10.5", "portal.escola.br", 240.0, GeoPoint(-23.55, -46.63), isRealIcmp = true, isDestination = true)
        )
        val underAttack = com.example.network.SecurityAuditEngine.evaluateAuditReport(
            targetHost = "portal.escola.br",
            targetIp = "185.10.10.5",
            telemetry = telemetry,
            dns = dns,
            hops = routeHops,
            transport = null,
            arpCheck = com.example.network.SecurityAuditEngine.ArpCheckResult(
                readable = true,
                entryCount = 4,
                duplicateMacDetected = true,
                duplicateDetails = "MAC AA:BB:CC:DD:EE:FF em 192.168.1.1, 192.168.1.99",
                summary = "ALERTA ARP"
            ),
            socketCheck = com.example.network.SecurityAuditEngine.OutboundSocketCheckResult(
                readable = true,
                totalEstablished = 6,
                synSentCount = 9,
                suspiciousRemotePorts = listOf("198.51.100.2" to 23),
                summary = "9 em SYN_SENT"
            ),
            privateDnsActive = false,
            privateDnsServer = "",
            vpnOrProxyDetected = false,
            vpnOrProxyNote = "",
            dnsMatchesDoH = false,
            dohResolvedIps = listOf("93.184.216.34"),
            tlsHeaders = com.example.network.SecurityAuditEngine.TlsHeaderCheckResult(
                tlsVersion = "TLSv1.0",
                cipherSuite = "TLS_RSA_WITH_RC4_128_SHA",
                daysUntilExpiry = -2,
                presentHeaders = emptyList(),
                missingHeaders = listOf("HSTS"),
                httpStatusCode = 503,
                serverBanner = "nginx/1.18.0"
            ),
            portExposures = listOf(
                com.example.model.PortExposureResult(23, "Telnet", isOpen = true, latencyMs = 20, isHighRisk = true)
            ),
            liveSamplesMs = listOf(220.0, 410.0),
            packetLossPercent = 60,
            jitterMs = 190.0,
            deviceApiLevel = 28
        )

        assertTrue(underAttack.willBreakAnySystem)
        assertTrue(underAttack.riskScore >= 80)
        assertTrue(underAttack.activeAttackFindings.any { it.direction == com.example.model.AttackDirection.INBOUND_SUFFERED })
        assertTrue(underAttack.activeAttackFindings.any { it.direction == com.example.model.AttackDirection.OUTBOUND_ORIGINATED })
        assertTrue(underAttack.findings.any { it.id == "arp_spoof" && it.canBreakInfrastructure && it.relatedHopIndex == 1 })
        assertTrue(underAttack.findings.any { it.id == "dns_hijack" && it.canBreakInfrastructure })
        assertTrue(underAttack.findings.any { it.id == "ddos_loss_critical" && it.canBreakInfrastructure && it.relatedHopIndex == 3 })
        assertTrue(underAttack.findings.any { it.id == "hop_bottleneck_2" && it.relatedHopIndex == 2 && it.occurrenceLocation.contains("R2") })
        assertTrue(underAttack.findings.any { it.id == "http_service_degraded" && it.canBreakInfrastructure })
        assertTrue(underAttack.findings.any { it.id == "server_banner_leak" && it.maliciousRequestVector.isNotBlank() })
        assertTrue(underAttack.findings.all { it.occurrenceLocation.isNotBlank() && it.maliciousRequestVector.isNotBlank() && it.serviceStopMechanism.isNotBlank() })
        assertTrue(underAttack.layerAssessments.any { it.willBreakSystem && it.status == com.example.model.InfraHealthStatus.AT_RISK_OF_BREAKAGE })
    }

    @Test
    fun linuxTerminalEngine_tokenizesShellArgsEvaluatesMathAndProvidesAptCatalog() {
        val tokens = com.example.network.LinuxTerminalEngine.tokenizeShellArgs(
            "apt-get install -y curl \"nmap-lite\" 'dnsutils'"
        )
        assertEquals(listOf("apt-get", "install", "-y", "curl", "nmap-lite", "dnsutils"), tokens)

        assertEquals(22.0, com.example.network.LinuxTerminalEngine.evalSimpleMath("2+4*5")!!, 0.001)
        assertEquals(null, com.example.network.LinuxTerminalEngine.evalSimpleMath("10/0"))

        val catalog = com.example.network.LinuxTerminalEngine.APT_CATALOG
        assertTrue(catalog.size >= 10)
        assertEquals(catalog.size, catalog.map { it.name }.toSet().size)
        assertTrue(catalog.all { it.commandsProvided.isNotEmpty() && it.sizeKb > 0 })
        assertTrue(catalog.any { it.name == "coreutils" && it.isPreinstalled })
        assertTrue(catalog.any { it.name == "curl" && !it.isPreinstalled })
    }

    @Test
    fun wifiAnalyzerEngine_calculatesChannelsScoresBestChannelAndParsesNeighbors() {
        assertEquals(6, com.example.network.WifiAnalyzerEngine.frequencyToChannel(2437))
        assertEquals(36, com.example.network.WifiAnalyzerEngine.frequencyToChannel(5180))
        assertEquals(149, com.example.network.WifiAnalyzerEngine.frequencyToChannel(5745))
        assertEquals(com.example.model.WifiBand.BAND_2_4_GHZ, com.example.network.WifiAnalyzerEngine.frequencyToBand(2437))
        assertEquals(com.example.model.WifiBand.BAND_5_GHZ, com.example.network.WifiAnalyzerEngine.frequencyToBand(5745))
        assertEquals(100, com.example.network.WifiAnalyzerEngine.rssiToPercent(-45))
        assertEquals("Excelente", com.example.network.WifiAnalyzerEngine.rssiToQualityLabel(-50))

        val networks = listOf(
            com.example.model.ScannedWifiNetwork("VizinhoA", "AA:BB:CC:11:22:33", "", -48, 100, 2412, 1, com.example.model.WifiBand.BAND_2_4_GHZ, 20, "WPA2"),
            com.example.model.ScannedWifiNetwork("VizinhoB", "AA:BB:CC:11:22:34", "", -52, 96, 2412, 1, com.example.model.WifiBand.BAND_2_4_GHZ, 20, "WPA2"),
            com.example.model.ScannedWifiNetwork("VizinhoC", "AA:BB:CC:11:22:35", "", -55, 90, 2437, 6, com.example.model.WifiBand.BAND_2_4_GHZ, 20, "WPA2"),
            com.example.model.ScannedWifiNetwork("MinhaRede5G", "50:C7:BF:01:02:03", "TP-Link", -49, 100, 5180, 36, com.example.model.WifiBand.BAND_5_GHZ, 80, "WPA3", isConnected = true)
        )

        val scores24 = com.example.network.WifiAnalyzerEngine.scoreChannels24(networks, currentChannel24 = 1)
        val best24 = scores24.firstOrNull { it.isRecommended }
        assertEquals(11, best24?.channel)

        val scores5 = com.example.network.WifiAnalyzerEngine.scoreChannels5(networks, currentChannel5 = 36)
        val best5 = scores5.firstOrNull { it.isRecommended }
        assertTrue(best5 != null && best5.channel != 36 && best5.interferenceScore == 0)

        val arp = com.example.network.WifiAnalyzerEngine.parseArpProcLine("192.168.1.42  0x1  0x2  00:16:6c:aa:bb:cc  *  wlan0")
        assertEquals("192.168.1.42", arp?.ip)
        assertEquals("00:16:6C:AA:BB:CC", arp?.mac)

        val neigh = com.example.network.WifiAnalyzerEngine.parseIpNeighLine("192.168.1.55 dev wlan0 lladdr 64:b4:73:11:22:33 REACHABLE")
        assertEquals("192.168.1.55", neigh?.ip)
        assertEquals("64:B4:73:11:22:33", neigh?.mac)
    }

    @Test
    fun securityAuditEngine_pinpointsGatewayFailureRouterPortsAndTlsMismatch() {
        val telemetry = com.example.model.DeviceTelemetry(
            connectionType = "Wi-Fi",
            localIp = "192.168.1.25",
            publicIp = "200.10.20.30",
            realDeviceName = "Samsung SM-J600GT",
            deviceIdentifier = "ID-A1B2C3 • wlan0",
            gatewayIp = "192.168.1.1",
            gatewayDeviceName = "Roteador TP-Link"
        )
        val dns = com.example.model.DnsInspection(
            inputTarget = "https://banco.exemplo.com",
            host = "banco.exemplo.com",
            scheme = "https",
            port = 443,
            isRawIpInput = false,
            resolvedIps = listOf("185.10.10.5"),
            primaryIp = "185.10.10.5",
            canonicalHost = "banco.exemplo.com",
            durationMs = 15,
            protocolSummary = "DNS",
            dnsServerIp = "1.1.1.1",
            dnsServerName = "Cloudflare DNS"
        )
        val report = com.example.network.SecurityAuditEngine.evaluateAuditReport(
            targetHost = "banco.exemplo.com",
            targetIp = "185.10.10.5",
            telemetry = telemetry,
            dns = dns,
            hops = listOf(
                TraceHop(0, "192.168.1.25", "SM-J600GT", 0.0, GeoPoint(-8.28, -35.03), isRealIcmp = true, isOrigin = true),
                TraceHop(1, "192.168.1.1", "TP-Link", 95.0, GeoPoint(-8.28, -35.03), isRealIcmp = true),
                TraceHop(2, "185.10.10.5", "banco.exemplo.com", 120.0, GeoPoint(-23.55, -46.63), isRealIcmp = true, isDestination = true)
            ),
            transport = null,
            arpCheck = com.example.network.SecurityAuditEngine.ArpCheckResult(true, 3, false, "", "3 nós válidos"),
            socketCheck = com.example.network.SecurityAuditEngine.OutboundSocketCheckResult(true, 2, 0, emptyList(), "2 ativos"),
            privateDnsActive = true,
            privateDnsServer = "one.one.one.one",
            vpnOrProxyDetected = false,
            vpnOrProxyNote = "",
            dnsMatchesDoH = true,
            dohResolvedIps = listOf("185.10.10.5"),
            tlsHeaders = com.example.network.SecurityAuditEngine.TlsHeaderCheckResult(
                tlsVersion = "TLSv1.3",
                cipherSuite = "TLS_AES_128_GCM_SHA256",
                daysUntilExpiry = 45,
                presentHeaders = listOf("HSTS"),
                missingHeaders = emptyList(),
                hostnameVerified = false
            ),
            portExposures = emptyList(),
            liveSamplesMs = listOf(110.0, 120.0),
            packetLossPercent = 0,
            jitterMs = 5.0,
            deviceApiLevel = 33,
            routerPortExposures = listOf(
                com.example.model.PortExposureResult(23, "Telnet-LAN", isOpen = true, latencyMs = 3, isHighRisk = true)
            ),
            gatewaySamplesMs = listOf(95.0),
            gatewayLossPercent = 66
        )

        assertTrue(report.findings.any { it.id == "gateway_instability" && it.canBreakInfrastructure && it.confidencePercent >= 90 })
        assertTrue(report.findings.any { it.id == "router_insecure_ports" && it.canBreakInfrastructure && it.relatedHopIndex == 1 })
        assertTrue(report.findings.any { it.id == "tls_hostname_mismatch" && it.canBreakInfrastructure && it.confidencePercent == 99 })
        assertTrue(report.checksVerifiedCount >= 6)
        assertEquals(66, report.gatewayLossPercent)
    }

    @Test
    fun osiModelBuilder_buildsAllSevenLayersWithLiveTelemetryAndDirectionOrdering() {
        val telemetry = com.example.model.DeviceTelemetry(
            connectionType = "Wi-Fi",
            localIp = "192.168.1.25",
            publicIp = "200.10.20.30",
            realDeviceName = "Samsung SM-J600GT",
            deviceIdentifier = "ID-A1B2C3 • wlan0",
            networkInterface = "wlan0",
            gatewayIp = "192.168.1.1",
            gatewayMac = "DC:FE:07:11:22:33",
            gatewayDeviceName = "Roteador TP-Link",
            wifiSsid = "Casa5G",
            locationPermissionGranted = true
        )
        val dns = com.example.model.DnsInspection(
            inputTarget = "https://google.com",
            host = "google.com",
            scheme = "https",
            port = 443,
            isRawIpInput = false,
            resolvedIps = listOf("142.250.0.1"),
            primaryIp = "142.250.0.1",
            canonicalHost = "google.com",
            durationMs = 12,
            protocolSummary = "DNS",
            dnsServerIp = "1.1.1.1"
        )
        val transport = com.example.model.TransportInspection(
            protocolLabel = "HTTPS",
            port = 443,
            tcpHandshakeMs = 18,
            isTls = true,
            tlsVersion = "TLSv1.3",
            cipherSuite = "TLS_AES_128_GCM_SHA256",
            certIssuer = "Google Trust Services",
            httpProtocol = "H2",
            httpStatusCode = 200,
            httpStatusMessage = "OK",
            serverHeader = "gws",
            httpDurationMs = 24
        )
        val wifiReport = com.example.model.WifiAnalysisReport(
            wifiEnabled = true,
            isConnectedToWifi = true,
            locationPermissionGranted = true,
            connectedWifi = com.example.model.ConnectedWifiSummary(
                ssid = "Casa5G",
                bssid = "DC:FE:07:11:22:33",
                rssiDbm = -52,
                signalPercent = 96,
                qualityLabel = "Excelente",
                frequencyMhz = 5180,
                channel = 36,
                band = com.example.model.WifiBand.BAND_5_GHZ,
                linkSpeedMbps = 433,
                wifiStandardLabel = "Wi-Fi 5 (802.11ac)",
                localIp = "192.168.1.25",
                gatewayIp = "192.168.1.1",
                subnetCidr = "192.168.1.0/24"
            ),
            bestChannel5 = com.example.model.WifiChannelScore(44, 5220, com.example.model.WifiBand.BAND_5_GHZ, 0, 0, null, isRecommended = true),
            estimatedPeopleCount = 3,
            totalActiveDevicesCount = 5
        )
        val securityAudit = com.example.model.SecurityAuditReport(
            findings = listOf(
                com.example.model.SecurityFinding(
                    id = "arp_spoof",
                    title = "Possível ARP Spoofing",
                    attackType = "MITM L2",
                    direction = com.example.model.AttackDirection.INBOUND_SUFFERED,
                    severity = com.example.model.SecuritySeverity.CRITICAL,
                    affectedLayer = com.example.model.InfrastructureLayer.LOCAL_ROUTER,
                    targetDevice = "192.168.1.1",
                    evidence = "MAC duplicado detectado",
                    canBreakInfrastructure = true,
                    breakageImpactSummary = "Desvio de tráfego",
                    mitigation = "Verificar tabela ARP"
                )
            ),
            arpSummary = "MAC duplicado",
            tlsHostnameVerified = true,
            tlsDaysUntilExpiry = 60
        )

        val state = TraceSessionState(
            telemetry = telemetry,
            dns = dns,
            transport = transport,
            hops = listOf(
                TraceHop(0, "192.168.1.25", "SM-J600GT", 0.0, GeoPoint(0.0, 0.0), isRealIcmp = true, isOrigin = true),
                TraceHop(1, "192.168.1.1", "TP-Link", 2.0, GeoPoint(0.0, 0.0), isRealIcmp = true),
                TraceHop(2, "142.250.0.1", "google.com", 22.0, GeoPoint(-23.5, -46.6, asn = "AS15169"), isRealIcmp = true, isDestination = true)
            ),
            wifiReport = wifiReport,
            securityAudit = securityAudit
        )

        val tx = com.example.model.OsiModelBuilder.buildFull7Layers(state, com.example.model.OsiEncapsulationDirection.ENCAPSULATION_TX)
        assertEquals(listOf(7, 6, 5, 4, 3, 2, 1), tx.layers.map { it.layerNumber })
        assertEquals(1500, tx.mtuBytes)
        assertEquals(1460, tx.mssBytes)

        val l6 = tx.layers.first { it.layerNumber == 6 }
        assertTrue(l6.liveFields.any { it.second.contains("TLSv1.3") })

        val l2 = tx.layers.first { it.layerNumber == 2 }
        assertTrue(l2.hasActiveAlert)
        assertTrue(l2.liveFields.any { it.second.contains("DC:FE:07:11:22:33") })
        assertTrue(l2.securityNotes.any { it.contains("ARP Spoofing") })

        val l1 = tx.layers.first { it.layerNumber == 1 }
        assertTrue(l1.liveFields.any { it.second.contains("-52 dBm") })
        assertTrue(l1.liveFields.any { it.second.contains("Ch 36") })

        val rx = com.example.model.OsiModelBuilder.buildFull7Layers(state, com.example.model.OsiEncapsulationDirection.DECAPSULATION_RX)
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7), rx.layers.map { it.layerNumber })
    }

    @Test
    fun termuxBridge_parsesCommandsDeepLinksSharedOutputsAndGeneratesSetup() {
        val pingCmd = com.example.network.TermuxBridge.parseCommandString("ping -c 4 8.8.8.8")
        assertEquals(com.example.model.TermuxCommandType.PING, pingCmd?.type)
        assertEquals("8.8.8.8", pingCmd?.target)

        val tracertCmd = com.example.network.TermuxBridge.parseCommandString("tracert google.com")
        assertEquals(com.example.model.TermuxCommandType.TRACEROUTE, tracertCmd?.type)
        assertEquals("google.com", tracertCmd?.target)

        val curlCmd = com.example.network.TermuxBridge.parseCommandString("curl -I https://github.com/trending")
        assertEquals(com.example.model.TermuxCommandType.HTTP_CURL, curlCmd?.type)
        assertEquals("https://github.com/trending", curlCmd?.target)

        val deepLink = com.example.network.TermuxBridge.parseDeepLinkUri(
            "rotanet://sync?cmd=tracert&target=1.1.1.1&source=Termux"
        )
        assertEquals(com.example.model.TermuxCommandType.TRACEROUTE, deepLink?.type)
        assertEquals("1.1.1.1", deepLink?.target)
        assertEquals("Termux", deepLink?.source)

        val sharedPing = com.example.network.TermuxBridge.parseSharedOutputOrText(
            "PING google.com (142.250.79.14) 56(84) bytes of data.\n64 bytes from gru06: time=14.2 ms"
        )
        assertEquals(com.example.model.TermuxCommandType.PING, sharedPing?.type)
        assertEquals("google.com", sharedPing?.target)

        val sharedTrace = com.example.network.TermuxBridge.parseSharedOutputOrText(
            "traceroute to 8.8.8.8 (8.8.8.8), 30 hops max, 60 byte packets"
        )
        assertEquals(com.example.model.TermuxCommandType.TRACEROUTE, sharedTrace?.type)
        assertEquals("8.8.8.8", sharedTrace?.target)

        val setupCmd = com.example.network.TermuxBridge.buildOneLineSetupCommand()
        assertTrue(setupCmd.contains("allow-external-apps=true"))
        assertTrue(setupCmd.contains(".rotanet_bridge.sh"))
        assertTrue(setupCmd.contains("base64 -d"))
        assertTrue(setupCmd.contains(".bashrc"))
        assertTrue(setupCmd.contains(".zshrc"))
    }

    @Test
    fun termuxBridge_buildsCompatShellAndHookWithValueFlagHandling() {
        val rotanetAlias = com.example.network.TermuxBridge.parseCommandString("rotanet github.com")
        assertEquals(com.example.model.TermuxCommandType.TRACEROUTE, rotanetAlias?.type)
        assertEquals("github.com", rotanetAlias?.target)

        val pingTrailingFlag = com.example.network.TermuxBridge.parseCommandString("ping 8.8.8.8 -c 4")
        assertEquals(com.example.model.TermuxCommandType.PING, pingTrailingFlag?.type)
        assertEquals("8.8.8.8", pingTrailingFlag?.target)

        val runnable = com.example.network.TermuxBridge.buildTermuxRunnableShellCommand(
            rawCommand = "tracert 8.8.8.8",
            termuxPackage = "com.termux"
        )
        assertTrue(runnable.contains("export PREFIX=\"/data/data/com.termux/files/usr\""))
        assertTrue(runnable.contains("traceroute"))
        assertTrue(runnable.contains("tracepath"))
        assertTrue(runnable.contains("ping -c 4"))

        val runnableNightly = com.example.network.TermuxBridge.buildTermuxRunnableShellCommand(
            rawCommand = "ping 1.1.1.1",
            termuxPackage = "com.termux.nightly"
        )
        assertTrue(runnableNightly.contains("/data/data/com.termux.nightly/files/usr"))
        assertTrue(runnableNightly.contains("ping -c 4 1.1.1.1"))

        val hook = com.example.network.TermuxBridge.buildTermuxHookScript()
        assertTrue(hook.contains("skip_next=1"))
        assertTrue(hook.contains("--es \"termux_cmd\""))
        assertTrue(hook.contains("--es \"termux_target\""))
        assertTrue(hook.contains("--es \"termux_raw\""))
        assertTrue(hook.contains("rotanet()"))
    }

    @Test
    fun baselineComparator_detectsDegradedImprovedChangedAndStableSnapshots() {
        val base = com.example.data.TraceHistoryEntity(
            id = 1L,
            targetInput = "https://google.com",
            normalizedHost = "google.com",
            resolvedIp = "142.250.79.14",
            hopCount = 8,
            avgLatencyMs = 20.0,
            gatewayLatencyMs = 2.0,
            gatewayIp = "192.168.1.1",
            dnsServerIp = "1.1.1.1",
            httpStatusCode = 200,
            riskScore = 5,
            wifiSsid = "Casa5G",
            asnPathSummary = "AS28573 → AS15169",
            hopIpsCsv = "192.168.1.1,142.250.79.14",
            isPinnedBaseline = true
        )

        val degraded = base.copy(id = 2L, avgLatencyMs = 70.0, isPinnedBaseline = false)
        val degradedCmp = com.example.network.BaselineComparator.compareSnapshots(degraded, base)
        assertEquals(com.example.model.BaselineDeltaStatus.DEGRADED, degradedCmp.status)
        assertEquals(50.0, degradedCmp.latencyDeltaMs, 0.01)

        val improved = base.copy(id = 3L, avgLatencyMs = 8.0, isPinnedBaseline = false)
        val improvedCmp = com.example.network.BaselineComparator.compareSnapshots(improved, base)
        assertEquals(com.example.model.BaselineDeltaStatus.IMPROVED, improvedCmp.status)
        assertTrue(improvedCmp.latencyDeltaMs < 0)

        val ipChanged = base.copy(id = 4L, resolvedIp = "172.217.28.100", isPinnedBaseline = false)
        val changedCmp = com.example.network.BaselineComparator.compareSnapshots(ipChanged, base)
        assertEquals(com.example.model.BaselineDeltaStatus.CHANGED, changedCmp.status)
        assertTrue(changedCmp.ipChanged)

        val stable = base.copy(id = 5L, avgLatencyMs = 21.5, isPinnedBaseline = false)
        val stableCmp = com.example.network.BaselineComparator.compareSnapshots(stable, base)
        assertEquals(com.example.model.BaselineDeltaStatus.STABLE, stableCmp.status)
    }

    @Test
    fun liveLatencyMonitorEngine_computesJitterAndClassifiesBufferbloatGrades() {
        val jitter = com.example.network.LiveLatencyMonitorEngine.computeJitterMs(listOf(10.0, 14.0, 12.0, 18.0))
        // diffs: |14-10|=4, |12-14|=2, |18-12|=6 => avg = 12/3 = 4.0
        assertEquals(4.0, jitter, 0.001)
        assertEquals(0.0, com.example.network.LiveLatencyMonitorEngine.computeJitterMs(listOf(15.0)), 0.001)

        assertEquals(
            com.example.model.BufferbloatGrade.A_PLUS,
            com.example.network.LiveLatencyMonitorEngine.classifyBufferbloatGrade(3.5)
        )
        assertEquals(
            com.example.model.BufferbloatGrade.A,
            com.example.network.LiveLatencyMonitorEngine.classifyBufferbloatGrade(18.0)
        )
        assertEquals(
            com.example.model.BufferbloatGrade.B,
            com.example.network.LiveLatencyMonitorEngine.classifyBufferbloatGrade(45.0)
        )
        assertEquals(
            com.example.model.BufferbloatGrade.C,
            com.example.network.LiveLatencyMonitorEngine.classifyBufferbloatGrade(120.0)
        )
        assertEquals(
            com.example.model.BufferbloatGrade.D,
            com.example.network.LiveLatencyMonitorEngine.classifyBufferbloatGrade(250.0)
        )
        assertEquals(
            com.example.model.BufferbloatGrade.F,
            com.example.network.LiveLatencyMonitorEngine.classifyBufferbloatGrade(480.0)
        )
    }

    @Test
    fun advancedDnsDualStackEngine_parsesDohJsonAndComparesIpv4VsIpv6() {
        val dohJson = """
            {
              "Status": 0,
              "AD": true,
              "Answer": [
                {"name": "example.com.", "type": 16, "TTL": 300, "data": "\"v=spf1 -all\""},
                {"name": "example.com.", "type": 1, "TTL": 120, "data": "93.184.216.34"}
              ]
            }
        """.trimIndent()

        val txtResult = com.example.network.AdvancedDnsDualStackEngine.parseDohJsonResponse(
            jsonText = dohJson,
            recordType = com.example.model.DnsRecordType.TXT,
            expectedTypeCode = 16,
            providerName = "Google DoH"
        )
        assertTrue(txtResult.dnssecAuthenticated)
        assertEquals(1, txtResult.records.size)
        assertEquals("v=spf1 -all", txtResult.records.first().data)
        assertEquals(300, txtResult.records.first().ttlSeconds)

        val v4 = com.example.model.DualStackProbeResult("IPv4 (A)", "93.184.216.34", reachable = true, tcpHandshakeMs = 24.0)
        val v6Faster = com.example.model.DualStackProbeResult("IPv6 (AAAA)", "2606:2800:220:1::248", reachable = true, tcpHandshakeMs = 15.0)
        val winnerV6 = com.example.network.AdvancedDnsDualStackEngine.determineDualStackWinner(v4, v6Faster, deviceHasGlobalIpv6 = true)
        assertTrue(winnerV6.startsWith("IPv6 venceu"))

        val v6Missing = com.example.model.DualStackProbeResult("IPv6 (AAAA)", "2606:2800:220:1::248", reachable = false, tcpHandshakeMs = null)
        val winnerV4Only = com.example.network.AdvancedDnsDualStackEngine.determineDualStackWinner(v4, v6Missing, deviceHasGlobalIpv6 = false)
        assertTrue(winnerV4Only.contains("sem IPv6 global"))
    }

    @Test
    fun componentIdentity_distinguishesLocalGatewayCgnatAndPublicServers() {
        assertTrue(com.example.model.isCgnatIpv4("100.64.10.1"))
        assertTrue(!com.example.model.isCgnatIpv4("8.8.8.8"))

        val compact = com.example.model.compactServerHostname("core01.spo.backbone.operadora.com.br", 24)
        assertTrue(compact.length <= 24)
        assertTrue(compact.contains("core01"))

        val origin = TraceHop(
            hopNumber = 0,
            ip = "192.168.1.25",
            hostname = "Samsung Galaxy J6",
            rttMs = 0.0,
            geo = GeoPoint(-8.286, -35.035, city = "Recife", countryCode = "BR"),
            isRealIcmp = true,
            isOrigin = true,
            realDeviceName = "Samsung Galaxy J6"
        )
        val localGateway = TraceHop(
            hopNumber = 1,
            ip = "192.168.1.1",
            hostname = "Roteador TP-Link Archer C6",
            rttMs = 2.4,
            geo = GeoPoint(-8.286, -35.035, city = "Recife", countryCode = "BR"),
            isRealIcmp = true,
            realDeviceName = "Roteador TP-Link Archer C6"
        )
        val cgnatHop = TraceHop(
            hopNumber = 2,
            ip = "100.64.25.1",
            hostname = "100.64.25.1",
            rttMs = 6.2,
            geo = GeoPoint(-8.286, -35.035, city = "Recife", countryCode = "BR", isp = "Operadora Fibra"),
            isRealIcmp = true,
            realDeviceName = "Roteador CGNAT da Operadora (100.64.25.1)"
        )
        val publicRouter = TraceHop(
            hopNumber = 3,
            ip = "200.160.2.1",
            hostname = "core01.spo.isp.net",
            rttMs = 18.5,
            geo = GeoPoint(-23.55, -46.63, city = "São Paulo", countryCode = "BR", isp = "ISP Nacional"),
            isRealIcmp = true,
            realDeviceName = "core01.spo.isp.net"
        )
        val estimatedIxp = TraceHop(
            hopNumber = 4,
            ip = "198.18.0.1*",
            hostname = "ix-sp.backbone",
            rttMs = 22.0,
            geo = GeoPoint(-23.55, -46.63, city = "São Paulo", countryCode = "BR"),
            isRealIcmp = false
        )
        val destServer = TraceHop(
            hopNumber = 5,
            ip = "8.8.8.8",
            hostname = "dns.google",
            rttMs = 28.0,
            geo = GeoPoint(37.386, -122.084, city = "Mountain View", countryCode = "US", isp = "Google LLC"),
            isRealIcmp = true,
            isDestination = true,
            realDeviceName = "dns.google"
        )

        assertEquals("ORIG", com.example.model.componentBadgeTag(origin, 0, 5, "192.168.1.1"))
        assertEquals("GW", com.example.model.componentBadgeTag(localGateway, 1, 5, "192.168.1.1"))
        assertEquals("CGNAT", com.example.model.componentBadgeTag(cgnatHop, 2, 5, "192.168.1.1"))
        assertEquals("R3", com.example.model.componentBadgeTag(publicRouter, 3, 5, "192.168.1.1"))
        assertEquals("IXP", com.example.model.componentBadgeTag(estimatedIxp, 4, 5, "192.168.1.1"))
        assertEquals("SRV", com.example.model.componentBadgeTag(destServer, 5, 5, "192.168.1.1"))

        val gwName = com.example.model.formatPacketTracerComponentName(localGateway, 1, 5, gatewayIp = "192.168.1.1")
        val cgnatName = com.example.model.formatPacketTracerComponentName(cgnatHop, 2, 5, gatewayIp = "192.168.1.1")
        val ispName = com.example.model.formatPacketTracerComponentName(publicRouter, 3, 5, gatewayIp = "192.168.1.1")
        val destName = com.example.model.formatPacketTracerComponentName(destServer, 5, 5, destinationServiceName = "Google DNS", gatewayIp = "192.168.1.1")

        assertTrue(gwName.contains("Roteador TP-Link Archer C6"))
        assertTrue(cgnatName.contains("CGNAT"))
        assertTrue(ispName.contains("core01.spo.isp.net"))
        assertEquals("Google DNS", destName)

        // Wi-Fi SSID appears only as secondary metadata on origin/gateway, never on ISP hops
        val gwSub = com.example.model.formatComponentRoleSubtitle(localGateway, wifiSsid = "Casa-5G", gatewayIp = "192.168.1.1")
        val ispSub = com.example.model.formatComponentRoleSubtitle(publicRouter, wifiSsid = "Casa-5G", gatewayIp = "192.168.1.1")
        val cgnatSub = com.example.model.formatComponentRoleSubtitle(cgnatHop, wifiSsid = "Casa-5G", gatewayIp = "192.168.1.1")

        assertTrue(gwSub.contains("Casa-5G"))
        assertTrue(!ispSub.contains("Casa-5G"))
        assertTrue(!cgnatSub.contains("Casa-5G"))
    }

    @Test
    fun subnetCalculator_computesIpv4AndIpv6Accurately() {
        val v4 = com.example.network.SubnetCalculatorEngine.calculateIpv4Subnet("192.168.1.25/24").getOrThrow()
        assertEquals("255.255.255.0", v4.subnetMask)
        assertEquals("0.0.0.255", v4.wildcardMask)
        assertEquals("192.168.1.0", v4.networkAddress)
        assertEquals("192.168.1.255", v4.broadcastAddress)
        assertEquals("192.168.1.1", v4.firstUsableHost)
        assertEquals("192.168.1.254", v4.lastUsableHost)
        assertEquals(254L, v4.usableHosts)

        val dotted = com.example.network.SubnetCalculatorEngine.calculateIpv4Subnet("10.10.20.5/255.255.255.240").getOrThrow()
        assertEquals(28, dotted.prefixLength)
        assertEquals("10.10.20.0", dotted.networkAddress)
        assertEquals("10.10.20.15", dotted.broadcastAddress)
        assertEquals(14L, dotted.usableHosts)

        val v6 = com.example.network.SubnetCalculatorEngine.analyzeIpv6("2804:14c:100::1/64").getOrThrow()
        assertEquals("2804:014c:0100:0000:0000:0000:0000:0001", v6.expanded)
        assertEquals("2804:14c:100::1", v6.compressed)
        assertTrue(v6.addressType.contains("Global Unicast"))

        val bad = com.example.network.SubnetCalculatorEngine.calculateIpv4Subnet("999.1.1.1/24")
        assertTrue(bad.isFailure)
    }

    @Test
    fun diagnosticLogger_redactsSensitiveTokens() {
        com.example.core.DiagnosticLogger.clear()
        com.example.core.DiagnosticLogger.info("AUTH", "Request token=supersecret123 Bearer abc.def.ghi")
        val latest = com.example.core.DiagnosticLogger.entries.value.first()
        assertTrue(!latest.message.contains("supersecret123"))
        assertTrue(latest.message.contains("[REDACTED]"))
        assertTrue(!latest.message.contains("abc.def.ghi"))
    }

    @Test
    fun intrusionDetectionEngine_parsesArpDetectsSpoofingAndBuildsAttackPath() {
        val sampleArp = """
            IP address       HW type     Flags       HW address            Mask     Device
            192.168.1.1      0x1         0x2         aa:bb:cc:dd:ee:01     *        wlan0
            192.168.1.50     0x1         0x2         aa:bb:cc:dd:ee:01     *        wlan0
            192.168.1.88     0x1         0x0         00:00:00:00:00:00     *        wlan0
        """.trimIndent()
        val parsed = com.example.network.IntrusionDetectionEngine.parseArpContent(sampleArp)
        assertEquals(2, parsed.size)

        val dupes = com.example.network.IntrusionDetectionEngine.detectDuplicateMacGroups(parsed)
        assertEquals(1, dupes.size)
        assertEquals(listOf("192.168.1.1", "192.168.1.50"), dupes["AA:BB:CC:DD:EE:01"])

        val sampleTcp = """
              sl  local_address rem_address   st tx_queue rx_queue tr tm->when retrnsmt   uid  timeout inode
               0: 0F01A8C0:C123 08080808:01BB 01 00000000:00000000 00:00000000 00000000 10123 0 12345
               1: 0F01A8C0:C124 08080808:01BB 03 00000000:00000000 00:00000000 00000000 10123 0 12346
        """.trimIndent()
        val tcpSnap = com.example.network.IntrusionDetectionEngine.parseProcNetTcpContent(sampleTcp)
        assertTrue(tcpSnap.readable)
        assertEquals(1, tcpSnap.establishedCount)
        assertEquals(1, tcpSnap.synRecvCount)
        assertEquals(2, tcpSnap.foreignIps["8.8.8.8"])

        val path = com.example.network.IntrusionDetectionEngine.buildAttackPath(
            attackerIp = "192.168.1.50",
            attackerMac = "AA:BB:CC:DD:EE:01",
            gatewayIp = "192.168.1.1",
            gatewayMac = "AA:BB:CC:DD:EE:01",
            localIp = "192.168.1.15",
            localIface = "wlan0"
        )
        assertEquals(3, path.size)
        assertEquals("SRC_ATK", path.first().roleCode)
        assertEquals("192.168.1.50", path.first().ip)
        assertEquals("RTR_GW", path[1].roleCode)
        assertEquals("DST_DEV", path.last().roleCode)
    }
}
