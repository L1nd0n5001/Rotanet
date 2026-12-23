package com.example.model

object PacketTracerBuilder {

    const val DNS_NODE_ID = "dns_server"

    fun nodeIdForHopIndex(index: Int): String = "hop_$index"

    fun shouldShowDnsNode(dns: DnsInspection?): Boolean {
        if (dns == null) return false
        return !dns.isRawIpInput || dns.primaryIp == "8.8.8.8" || dns.primaryIp == "1.1.1.1"
    }

    fun buildEvents(
        telemetry: DeviceTelemetry,
        dns: DnsInspection?,
        visibleHops: List<TraceHop>,
        transport: TransportInspection?,
        deviceName: String = "Celular J6 • Aluno",
        destinationServiceName: String = ""
    ): List<PacketTracerEvent> {
        if (visibleHops.isEmpty()) return emptyList()

        val events = mutableListOf<PacketTracerEvent>()
        var nextId = 1
        var runningTimeMs = 0.0

        val originHop = visibleHops.first()
        val destHop = visibleHops.last()
        val originIp = telemetry.localIp.ifBlank { originHop.ip }
        val publicIp = telemetry.publicIp.ifBlank { originHop.ip }
        val deviceShort = deviceName.trim().ifBlank { "Dispositivo" }.take(28)
        val originLabel = "$deviceShort (${telemetry.connectionType})"
        val destLabel = destinationServiceName.trim()
            .ifBlank { destHop.hostname.ifBlank { "Srv-Destino" } }
            .take(30)
        val lastIndex = visibleHops.lastIndex

        // 1. DNS Query & Response (if domain resolution or DNS server target)
        if (dns != null && shouldShowDnsNode(dns)) {
            val dnsQueryTime = 0.0
            val dnsDisplay = dns.dnsServerName.ifBlank { "DNS (Tradutor IP)" }.take(28)
            val dnsAddr = dns.dnsServerIp.ifBlank { "UDP/53" }
            events += PacketTracerEvent(
                id = nextId++,
                timeMs = dnsQueryTime,
                sourceName = deviceShort,
                sourceIp = telemetry.deviceIdentifier.ifBlank { originIp },
                destName = dnsDisplay,
                destIp = dnsAddr,
                protocol = "DNS",
                filterCategory = ProtocolFilter.DNS,
                info = "Consulta A: ${dns.host}",
                fromNodeId = nodeIdForHopIndex(0),
                toNodeId = DNS_NODE_ID,
                relatedHopIndex = 0,
                direction = PduDirection.OUTBOUND,
                osiLayers = listOf(
                    PduOsiLayer(7, "Aplicação", "DNS Standard Query (Tipo A) para '${dns.host}'"),
                    PduOsiLayer(4, "Transporte", "UDP Porta Origem: 54321 -> Porta Destino: 53"),
                    PduOsiLayer(3, "Rede", "IPv4 Origem: $originIp -> DNS $dnsDisplay ($dnsAddr)"),
                    PduOsiLayer(2, "Enlace", "Quadro ${telemetry.connectionType} -> ${telemetry.gatewayDeviceName.ifBlank { "Gateway Local" }}"),
                    PduOsiLayer(1, "Física", "Interface ${telemetry.networkInterface.ifBlank { telemetry.connectionType }}")
                )
            )

            runningTimeMs += dns.durationMs.toDouble().coerceAtLeast(2.0)
            events += PacketTracerEvent(
                id = nextId++,
                timeMs = runningTimeMs,
                sourceName = dnsDisplay,
                sourceIp = dnsAddr,
                destName = deviceShort,
                destIp = telemetry.deviceIdentifier.ifBlank { originIp },
                protocol = "DNS",
                filterCategory = ProtocolFilter.DNS,
                info = "Resposta IP: ${dns.primaryIp}",
                fromNodeId = DNS_NODE_ID,
                toNodeId = nodeIdForHopIndex(0),
                relatedHopIndex = 0,
                direction = PduDirection.INBOUND,
                osiLayers = listOf(
                    PduOsiLayer(7, "Aplicação", "DNS Response: ${dns.host} -> ${dns.resolvedIps.take(2).joinToString(", ")}"),
                    PduOsiLayer(4, "Transporte", "UDP Porta Origem: 53 -> Porta Destino: 54321"),
                    PduOsiLayer(3, "Rede", "IPv4 Origem: $dnsAddr -> Destino: $originIp"),
                    PduOsiLayer(2, "Enlace", "Quadro recebido pela interface ${telemetry.networkInterface.ifBlank { "local" }}"),
                    PduOsiLayer(1, "Física", "Interface ${telemetry.connectionType}")
                )
            )
        }

        // 2. Hop-by-hop ICMP / TTL traceroute progression
        for (i in 0 until visibleHops.lastIndex) {
            val fromHop = visibleHops[i]
            val toHop = visibleHops[i + 1]
            val hopTime = toHop.rttMs ?: ((i + 1) * 12.0)
            runningTimeMs = maxOf(runningTimeMs + 2.0, hopTime)

            val fromShort = deviceShortName(fromHop, i, lastIndex, deviceShort, destLabel, telemetry.gatewayIp)
            val toShort = deviceShortName(toHop, i + 1, lastIndex, deviceShort, destLabel, telemetry.gatewayIp)

            val info = when {
                toHop.isDestination -> "ICMP Echo Reply • Chegou a $destLabel (${toHop.ip})"
                !toHop.isRealIcmp -> "$toShort (TTL=${toHop.ttlAtHop}) • Backbone estimado"
                else -> "Passou por $toShort • TTL=${toHop.ttlAtHop} (ICMP Time Exceeded)"
            }

            events += PacketTracerEvent(
                id = nextId++,
                timeMs = runningTimeMs,
                sourceName = fromShort,
                sourceIp = fromHop.ip,
                destName = toShort,
                destIp = toHop.ip,
                protocol = "ICMP",
                filterCategory = ProtocolFilter.ICMP,
                info = info,
                fromNodeId = nodeIdForHopIndex(i),
                toNodeId = nodeIdForHopIndex(i + 1),
                relatedHopIndex = i + 1,
                direction = PduDirection.HOP_BY_HOP,
                osiLayers = listOf(
                    PduOsiLayer(7, "Aplicação", "Sonda Traceroute para $destLabel", isHighlighted = false),
                    PduOsiLayer(4, "Transporte", "Controle ICMP Tipo ${if (toHop.isDestination) "0 (Echo Reply)" else "11 (Time Exceeded)"}", isHighlighted = true),
                    PduOsiLayer(3, "Rede", "IPv4 Origem: $publicIp ($deviceShort) -> Destino: ${destHop.ip} ($destLabel) | TTL=${toHop.ttlAtHop}"),
                    PduOsiLayer(2, "Enlace", "Troca de endereço MAC salto a salto ($fromShort -> $toShort)"),
                    PduOsiLayer(1, "Física", if (i == 0) telemetry.connectionType else "Link WAN / Fibra Óptica")
                )
            )
        }

        // 3. TCP 3-Way Handshake (if route reaches a TCP port)
        val port = transport?.port ?: dns?.port ?: 443
        if (transport?.tcpHandshakeMs != null && visibleHops.size >= 2) {
            val tcpMs = transport.tcpHandshakeMs.toDouble()
            runningTimeMs += (tcpMs * 0.4).coerceAtLeast(3.0)
            events += PacketTracerEvent(
                id = nextId++,
                timeMs = runningTimeMs,
                sourceName = deviceShort,
                sourceIp = publicIp,
                destName = destLabel,
                destIp = destHop.ip,
                protocol = "TCP",
                filterCategory = ProtocolFilter.TCP,
                info = "SYN -> $destLabel (Porta $port)",
                fromNodeId = nodeIdForHopIndex(0),
                toNodeId = nodeIdForHopIndex(lastIndex),
                relatedHopIndex = lastIndex,
                direction = PduDirection.OUTBOUND,
                osiLayers = listOf(
                    PduOsiLayer(7, "Aplicação", "Aguardando abertura do socket para $destLabel", isHighlighted = false),
                    PduOsiLayer(4, "Transporte", "TCP Flag: [SYN] • Porta Origem: 51842 -> Porta Destino: $port • Seq=0"),
                    PduOsiLayer(3, "Rede", "IPv4 Origem: $publicIp -> Destino: ${destHop.ip} (TTL=64)"),
                    PduOsiLayer(2, "Enlace", "Encapsulamento Ethernet/Wi-Fi até o Gateway"),
                    PduOsiLayer(1, "Física", originLabel)
                )
            )

            runningTimeMs += (tcpMs * 0.4).coerceAtLeast(3.0)
            events += PacketTracerEvent(
                id = nextId++,
                timeMs = runningTimeMs,
                sourceName = destLabel,
                sourceIp = destHop.ip,
                destName = deviceShort,
                destIp = publicIp,
                protocol = "TCP",
                filterCategory = ProtocolFilter.TCP,
                info = "SYN-ACK <- Porta $port (${transport.tcpHandshakeMs} ms)",
                fromNodeId = nodeIdForHopIndex(lastIndex),
                toNodeId = nodeIdForHopIndex(0),
                relatedHopIndex = lastIndex,
                direction = PduDirection.INBOUND,
                osiLayers = listOf(
                    PduOsiLayer(7, "Aplicação", "Serviço '$destLabel' aceitou conexão", isHighlighted = false),
                    PduOsiLayer(4, "Transporte", "TCP Flag: [SYN, ACK] • Porta $port -> 51842 • Seq=0 Ack=1"),
                    PduOsiLayer(3, "Rede", "IPv4 Origem: ${destHop.ip} -> Destino: $publicIp"),
                    PduOsiLayer(2, "Enlace", "Retorno salto a salto pelos roteadores"),
                    PduOsiLayer(1, "Física", "Fibra Óptica -> ${telemetry.connectionType}")
                )
            )

            runningTimeMs += (tcpMs * 0.2).coerceAtLeast(2.0)
            events += PacketTracerEvent(
                id = nextId++,
                timeMs = runningTimeMs,
                sourceName = deviceShort,
                sourceIp = publicIp,
                destName = destLabel,
                destIp = destHop.ip,
                protocol = "TCP",
                filterCategory = ProtocolFilter.TCP,
                info = "ACK -> Conexão TCP estabelecida",
                fromNodeId = nodeIdForHopIndex(0),
                toNodeId = nodeIdForHopIndex(lastIndex),
                relatedHopIndex = lastIndex,
                direction = PduDirection.OUTBOUND,
                osiLayers = listOf(
                    PduOsiLayer(7, "Aplicação", "Pronto para enviar TLS/HTTP ao serviço $destLabel", isHighlighted = false),
                    PduOsiLayer(4, "Transporte", "TCP Flag: [ACK] • Seq=1 Ack=1 (ESTABLISHED)"),
                    PduOsiLayer(3, "Rede", "IPv4 Origem: $publicIp -> Destino: ${destHop.ip}"),
                    PduOsiLayer(2, "Enlace", "Quadro encaminhado pelo gateway local"),
                    PduOsiLayer(1, "Física", originLabel)
                )
            )
        }

        // 4. TLS Handshake (if HTTPS / TLS)
        if (transport?.isTls == true && visibleHops.size >= 2) {
            runningTimeMs += 6.0
            val host = dns?.host ?: destLabel
            events += PacketTracerEvent(
                id = nextId++,
                timeMs = runningTimeMs,
                sourceName = deviceShort,
                sourceIp = publicIp,
                destName = destLabel,
                destIp = destHop.ip,
                protocol = "TLS",
                filterCategory = ProtocolFilter.TLS,
                info = "ClientHello (SNI: $host)",
                fromNodeId = nodeIdForHopIndex(0),
                toNodeId = nodeIdForHopIndex(lastIndex),
                relatedHopIndex = lastIndex,
                direction = PduDirection.OUTBOUND,
                osiLayers = listOf(
                    PduOsiLayer(7, "Aplicação", "Negociação segura com $destLabel"),
                    PduOsiLayer(6, "Apresentação", "TLS ClientHello • SNI=$host • Suporte TLS 1.3/1.2"),
                    PduOsiLayer(4, "Transporte", "TCP Porta $port (Canal estabelecido)"),
                    PduOsiLayer(3, "Rede", "IPv4 Origem: $publicIp -> Destino: ${destHop.ip}"),
                    PduOsiLayer(2, "Enlace", "Encapsulamento L2 até o próximo roteador")
                )
            )

            runningTimeMs += 8.0
            val tlsSummary = listOfNotNull(
                transport.tlsVersion,
                transport.cipherSuite,
                transport.certIssuer?.let { "CA: $it" }
            ).joinToString(" • ").ifBlank { "Certificado verificado" }

            events += PacketTracerEvent(
                id = nextId++,
                timeMs = runningTimeMs,
                sourceName = destLabel,
                sourceIp = destHop.ip,
                destName = deviceShort,
                destIp = publicIp,
                protocol = "TLS",
                filterCategory = ProtocolFilter.TLS,
                info = "ServerHello & Certificado ($tlsSummary)",
                fromNodeId = nodeIdForHopIndex(lastIndex),
                toNodeId = nodeIdForHopIndex(0),
                relatedHopIndex = lastIndex,
                direction = PduDirection.INBOUND,
                osiLayers = listOf(
                    PduOsiLayer(7, "Aplicação", "Chaves de sessão TLS negociadas com $destLabel"),
                    PduOsiLayer(6, "Apresentação", tlsSummary),
                    PduOsiLayer(4, "Transporte", "TCP Porta $port -> 51842"),
                    PduOsiLayer(3, "Rede", "IPv4 Origem: ${destHop.ip} -> Destino: $publicIp"),
                    PduOsiLayer(2, "Enlace", "Retorno criptografado pela rota IP")
                )
            )
        }

        // 5. HTTP Request & Response
        if (transport?.httpStatusCode != null && visibleHops.size >= 2) {
            val host = dns?.host ?: destHop.ip
            val httpProto = transport.httpProtocol ?: "HTTP/1.1"
            runningTimeMs += 5.0
            events += PacketTracerEvent(
                id = nextId++,
                timeMs = runningTimeMs,
                sourceName = deviceShort,
                sourceIp = publicIp,
                destName = destLabel,
                destIp = destHop.ip,
                protocol = if (transport.isTls) "HTTPS" else "HTTP",
                filterCategory = ProtocolFilter.HTTP,
                info = "GET / ($httpProto) -> $destLabel",
                fromNodeId = nodeIdForHopIndex(0),
                toNodeId = nodeIdForHopIndex(lastIndex),
                relatedHopIndex = lastIndex,
                direction = PduDirection.OUTBOUND,
                osiLayers = listOf(
                    PduOsiLayer(7, "Aplicação", "$httpProto GET / • Host: $host ($destLabel)${if (transport.isTls) " [TLS]" else ""}"),
                    PduOsiLayer(4, "Transporte", "TCP Porta $port (Segmento de dados PSH, ACK)"),
                    PduOsiLayer(3, "Rede", "IPv4 Origem: $publicIp -> Destino: ${destHop.ip}"),
                    PduOsiLayer(2, "Enlace", "Quadro L2 enviado pelo gateway"),
                    PduOsiLayer(1, "Física", originLabel)
                )
            )

            runningTimeMs += (transport.httpDurationMs?.toDouble() ?: 15.0)
            events += PacketTracerEvent(
                id = nextId++,
                timeMs = runningTimeMs,
                sourceName = destLabel,
                sourceIp = destHop.ip,
                destName = deviceShort,
                destIp = publicIp,
                protocol = if (transport.isTls) "HTTPS" else "HTTP",
                filterCategory = ProtocolFilter.HTTP,
                info = "${transport.httpStatusCode} ${transport.httpStatusMessage ?: "OK"} (${transport.httpDurationMs ?: 0} ms)",
                fromNodeId = nodeIdForHopIndex(lastIndex),
                toNodeId = nodeIdForHopIndex(0),
                relatedHopIndex = lastIndex,
                direction = PduDirection.INBOUND,
                osiLayers = listOf(
                    PduOsiLayer(7, "Aplicação", "HTTP ${transport.httpStatusCode} ${transport.httpStatusMessage ?: "OK"} • Serviço: $destLabel (${transport.serverHeader ?: "Web Server"})"),
                    PduOsiLayer(4, "Transporte", "TCP Porta $port -> 51842 (Payload entregue)"),
                    PduOsiLayer(3, "Rede", "IPv4 Origem: ${destHop.ip} -> Destino: $publicIp"),
                    PduOsiLayer(2, "Enlace", "Retorno até interface ${telemetry.connectionType}"),
                    PduOsiLayer(1, "Física", "Página recebida por $deviceShort")
                )
            )
        }

        return events
    }

    fun deviceShortName(
        hop: TraceHop,
        index: Int,
        lastIndex: Int,
        deviceName: String = "Celular J6 • Aluno",
        destinationServiceName: String = "",
        gatewayIp: String = ""
    ): String {
        return formatPacketTracerComponentName(
            hop = hop,
            index = index,
            lastIndex = lastIndex,
            deviceName = deviceName,
            destinationServiceName = destinationServiceName,
            gatewayIp = gatewayIp
        ).take(36)
    }
}
