package com.example.model

import java.util.Locale

enum class OsiEncapsulationDirection(val label: String, val subtitle: String) {
    ENCAPSULATION_TX(
        label = "Envio (Encapsular 7→1)",
        subtitle = "Cada camada adiciona seu cabeçalho ao redor dos dados até virar sinal físico."
    ),
    DECAPSULATION_RX(
        label = "Recepção (Desencapsular 1→7)",
        subtitle = "O destino lê bits físicos e remove um cabeçalho por vez até entregar ao app."
    )
}

enum class OsiAccentRole {
    APP_CORAL,
    PRESENTATION_AMBER,
    SESSION_PURPLE,
    TRANSPORT_INDIGO,
    NETWORK_CYAN,
    DATALINK_EMERALD,
    PHYSICAL_STEEL
}

data class OsiLayerSpec(
    val layerNumber: Int,
    val name: String,
    val shortTitle: String,
    val tcpIpEquivalent: String,
    val pduName: String,
    val headerAdded: String,
    val estimatedOverheadBytes: Int,
    val protocols: String,
    val accentRole: OsiAccentRole,
    val actionTx: String,
    val actionRx: String,
    val headerFieldsBreakdown: List<Pair<String, String>>,
    val liveFields: List<Pair<String, String>>,
    val securityNotes: List<String>,
    val hasActiveAlert: Boolean
)

data class OsiStackAnalysis(
    val direction: OsiEncapsulationDirection,
    val layers: List<OsiLayerSpec>,
    val totalHeaderOverheadBytes: Int,
    val mtuBytes: Int,
    val mssBytes: Int
)

object OsiModelBuilder {

    fun buildFull7Layers(
        state: TraceSessionState,
        direction: OsiEncapsulationDirection = OsiEncapsulationDirection.ENCAPSULATION_TX
    ): OsiStackAnalysis {
        val dns = state.dns
        val transport = state.transport
        val telemetry = state.telemetry
        val wifi = state.wifiReport
        val wifiConn = wifi?.connectedWifi
        val audit = state.securityAudit
        val findings = audit?.findings.orEmpty()

        val originIp = telemetry.publicIp.ifBlank { telemetry.localIp }
        val destIp = dns?.primaryIp ?: state.visibleHops.lastOrNull()?.ip ?: "8.8.8.8"
        val port = transport?.port ?: dns?.port ?: 443
        val isTls = transport?.isTls == true || port == 443
        val isDnsOnly = port == 53 && transport == null
        val hopCount = state.visibleHops.size.coerceAtLeast(1)
        val realIcmpCount = state.visibleHops.count { it.isRealIcmp }
        val destHop = state.visibleHops.lastOrNull { it.isDestination } ?: state.visibleHops.lastOrNull()
        val gatewayMacDisplay = telemetry.gatewayMac.ifBlank {
            wifiConn?.bssid?.takeIf { it.isNotBlank() } ?: "MAC do Gateway (L2)"
        }
        val dnsResolver = dns?.dnsServerIp?.ifBlank {
            telemetry.systemDnsIps.firstOrNull().orEmpty()
        }.orEmpty().ifBlank {
            if (audit?.privateDnsActive == true) "DoT (${audit.privateDnsServer})" else "Resolver do Sistema"
        }

        // Map security findings to each OSI layer
        val l7Findings = findings.filter {
            it.id in setOf(
                "dns_hijack", "http_service_degraded", "server_banner_leak",
                "missing_security_headers", "private_dns_off"
            )
        }
        val l6Findings = findings.filter {
            it.id in setOf(
                "tls_hostname_mismatch", "weak_tls_protocol",
                "cert_expiring_or_expired", "cleartext_http"
            )
        }
        val l5Findings = findings.filter {
            it.id in setOf("outbound_syn_flood", "outbound_suspicious_port", "vpn_proxy_tunnel")
        }
        val l4Findings = findings.filter {
            it.id in setOf(
                "high_risk_ports", "router_insecure_ports",
                "outbound_syn_flood", "ddos_loss_critical", "packet_loss_warning"
            )
        }
        val l3Findings = findings.filter {
            it.id == "gateway_instability" ||
                it.id == "latency_jitter_anomaly" ||
                it.id.startsWith("hop_bottleneck_")
        }
        val l2Findings = findings.filter { it.id == "arp_spoof" }

        val l1Congested = wifiConn != null && wifi?.channelScores24
            ?.firstOrNull { it.isCurrentChannel }
            ?.let { it.interferenceScore >= 60 } == true

        val l7 = OsiLayerSpec(
            layerNumber = 7,
            name = "Camada 7 • Aplicação",
            shortTitle = "Interface com o App, DNS & HTTP",
            tcpIpEquivalent = "Aplicação (TCP/IP)",
            pduName = "Dados / Mensagem L7",
            headerAdded = if (isDnsOnly) "DNS Query/Response Header (12B)" else "Cabeçalho HTTP + Host + User-Agent",
            estimatedOverheadBytes = if (isDnsOnly) 42 else 180,
            protocols = "${transport?.httpProtocol ?: dns?.scheme?.uppercase() ?: "HTTPS"} • DNS (UDP/53) • ALPN",
            accentRole = OsiAccentRole.APP_CORAL,
            actionTx = "O app solicita o serviço: primeiro consulta o DNS para obter o IP e monta a requisição HTTP/HTTPS (ex.: GET / Host: ${dns?.host ?: state.targetInput}).",
            actionRx = "O servidor ou o celular interpreta os cabeçalhos HTTP, lê o status (${transport?.httpStatusCode ?: 200}) e entrega o conteúdo já decodificado ao navegador/app.",
            headerFieldsBreakdown = listOf(
                "Operação" to if (isDnsOnly) "DNS Standard Query (Opcode=0, RD=1)" else "Método HEAD/GET • ${transport?.httpProtocol ?: "HTTP/2"}",
                "Host / SNI" to (dns?.host ?: state.targetInput),
                "Status L7" to (transport?.httpStatusCode?.let { "$it ${transport.httpStatusMessage.orEmpty()}" } ?: "Aguardando resposta"),
                "Resolver DNS" to dnsResolver
            ),
            liveFields = listOf(
                "Serviço Alvo" to state.effectiveDestinationServiceName,
                "Consulta DNS" to (dns?.let { "${it.host} -> ${it.primaryIp} (${it.durationMs}ms)" } ?: "Não resolvido"),
                "Servidor Web" to (transport?.serverHeader?.ifBlank { null }
                    ?: audit?.exposedServerBanner?.ifBlank { null }
                    ?: "Não exposto / Oculto"),
                "Duração HTTP" to (transport?.httpDurationMs?.let { "$it ms" } ?: "—")
            ),
            securityNotes = if (l7Findings.isNotEmpty()) {
                l7Findings.map { "[${it.severity.label}] ${it.title}: ${it.evidence}" }
            } else {
                listOf(
                    "Riscos típicos L7: DNS Spoofing, SQLi/XSS, vazamento de versão de servidor e ausência de HSTS/CSP.",
                    if (audit != null) "Auditoria L7: sem anomalias críticas detectadas para ${dns?.host ?: state.targetInput}." else "Rode o painel Segurança para auditar DoH e cabeçalhos HTTP."
                )
            },
            hasActiveAlert = l7Findings.any { it.canBreakInfrastructure || it.severity.weight >= 25 }
        )

        val l6 = OsiLayerSpec(
            layerNumber = 6,
            name = "Camada 6 • Apresentação",
            shortTitle = "Criptografia TLS, X.509 & Codificação",
            tcpIpEquivalent = "Aplicação (TCP/IP)",
            pduName = if (isTls) "Registro TLS Criptografado" else "Payload Texto Claro",
            headerAdded = if (isTls) "TLS Record Header (5B) + AEAD Auth Tag (16B)" else "Codificação UTF-8 / MIME (0B Cripto)",
            estimatedOverheadBytes = if (isTls) 29 else 0,
            protocols = if (isTls) {
                "${transport?.tlsVersion ?: "TLSv1.3"} • X.509 • ASN.1 • UTF-8 / gzip"
            } else {
                "Sem TLS (Texto Claro) • UTF-8 / ASCII"
            },
            accentRole = OsiAccentRole.PRESENTATION_AMBER,
            actionTx = "Converte texto/JSON em bytes UTF-8, aplica compressão e cifra tudo com chaves simétricas negociadas via TLS (${transport?.tlsVersion ?: "Handshake"}).",
            actionRx = "Valida a tag AEAD de integridade (evita adulteração em trânsito), descriptografa o registro TLS e converte os bytes de volta para texto legível.",
            headerFieldsBreakdown = listOf(
                "Record Layer" to if (isTls) "ContentType=23 (AppData) | Versão=${transport?.tlsVersion ?: "TLS"}" else "Ausente (dados trafegam visíveis no meio)",
                "Suíte Cifra" to (transport?.cipherSuite ?: if (isTls) "Negociação ECDHE/AEAD" else "Nenhuma (Texto plano)"),
                "Codificação" to "UTF-8 • DER/ASN.1 (Certificado X.509)",
                "Integridade" to if (isTls) "GCM/ChaCha20-Poly1305 AEAD Tag" else "Sem autenticação criptográfica L6"
            ),
            liveFields = listOf(
                "Criptografia" to if (isTls) "${transport?.tlsVersion ?: "TLS"} Ativo" else "Desativada (Texto claro)",
                "Certificado CA" to (transport?.certIssuer ?: "—"),
                "Hostname TLS" to when (audit?.tlsHostnameVerified) {
                    true -> "Válido (CN/SAN coincide)"
                    false -> "DIVERGENTE (Risco MITM)"
                    null -> if (isTls) "Verificado no handshake" else "Sem TLS"
                },
                "Expiração Cert." to (audit?.tlsDaysUntilExpiry?.let { "$it dias restantes" } ?: "—")
            ),
            securityNotes = if (l6Findings.isNotEmpty()) {
                l6Findings.map { "[${it.severity.label}] ${it.title}: ${it.evidence}" }
            } else {
                listOf(
                    "Riscos típicos L6: TLS Downgrade (1.0/1.1), certificado expirado/falso, cifras fracas (RC4/3DES) e tráfego HTTP sem cifra.",
                    if (isTls) "Canal L6 protegido com criptografia ponta-a-ponta até o servidor." else "Atenção: protocolo atual não usa criptografia L6."
                )
            },
            hasActiveAlert = l6Findings.isNotEmpty()
        )

        val l5 = OsiLayerSpec(
            layerNumber = 5,
            name = "Camada 5 • Sessão",
            shortTitle = "Diálogo, Sockets & Multiplexação",
            tcpIpEquivalent = "Aplicação (TCP/IP)",
            pduName = "Fluxo de Sessão / Stream",
            headerAdded = if (transport?.httpProtocol?.contains("2") == true || transport?.httpProtocol?.contains("H2", true) == true) {
                "HTTP/2 Frame Stream ID (9B) + TLS Session Ticket"
            } else {
                "Socket FD Android + Keep-Alive / Session ID"
            },
            estimatedOverheadBytes = 9,
            protocols = "Sockets POSIX • TLS Session Resumption • HTTP/2 Streams • NAT State",
            accentRole = OsiAccentRole.SESSION_PURPLE,
            actionTx = "Abre e mantém o diálogo (Socket local no Android), atribui IDs de fluxo (Streams HTTP/2) e mantém a tabela de estado NAT ativa no roteador.",
            actionRx = "Sincroniza checkpoints, reaproveita sessões TLS em cache (0-RTT / Session Ticket) e encerra o diálogo ordenadamente ao fim da resposta.",
            headerFieldsBreakdown = listOf(
                "Modo Diálogo" to "Full-Duplex (envio e recepção simultâneos)",
                "Multiplexação" to if (transport?.httpProtocol?.contains("2", true) == true) "HTTP/2 Streams paralelos em 1 TCP" else "Sequencial / Keep-Alive HTTP/1.1",
                "Estado NAT" to if (telemetry.publicIp.isNotBlank() && telemetry.localIp != telemetry.publicIp) "Tabela NAT Stateful (LAN ↔ WAN)" else "Sessão IP direta",
                "Retomada" to if (isTls) "TLS Session ID / Ticket ativo" else "Sem Session Ticket"
            ),
            liveFields = listOf(
                "Host Local" to telemetry.realDeviceName.ifBlank { state.deviceDisplayName },
                "ID Dispositivo" to telemetry.deviceIdentifier.ifBlank { telemetry.localIp },
                "Sockets /proc" to (audit?.outboundSocketSummary?.ifBlank { null } ?: "Sob demanda na auditoria"),
                "Túnel / VPN" to (if (audit?.vpnOrProxyDetected == true) audit.vpnOrProxyNote else "Nenhum túnel VPN/Proxy detectado")
            ),
            securityNotes = if (l5Findings.isNotEmpty()) {
                l5Findings.map { "[${it.severity.label}] ${it.title}: ${it.evidence}" }
            } else {
                listOf(
                    "Riscos típicos L5: Sequestro de sessão (Session Hijacking), exaustão de tabela NAT/conexões simultâneas e conexões persistentes suspeitas.",
                    "A camada de Sessão coordena quando conversar, pausar e retomar sem refazer todo o custo de autenticação."
                )
            },
            hasActiveAlert = l5Findings.any { it.severity.weight >= 25 }
        )

        val l4 = OsiLayerSpec(
            layerNumber = 4,
            name = "Camada 4 • Transporte",
            shortTitle = "Portas, 3-Way Handshake & Controle",
            tcpIpEquivalent = "Transporte (TCP/IP)",
            pduName = if (isDnsOnly) "Datagrama UDP" else "Segmento TCP",
            headerAdded = if (isDnsOnly) "UDP Header (8B: Portas + Comprimento + Checksum)" else "TCP Header (20B mín.: Portas + Seq/Ack + Flags + Window)",
            estimatedOverheadBytes = if (isDnsOnly) 8 else 20,
            protocols = "TCP (Porta $port) • UDP/53 (DNS) • Portas Efêmeras",
            accentRole = OsiAccentRole.TRANSPORT_INDIGO,
            actionTx = "Fatia os dados em segmentos menores que o MSS (1460B), abre a conexão com SYN→SYN-ACK→ACK e numera cada byte (Seq/Ack) para garantir entrega.",
            actionRx = "Confere o checksum L4, reordena segmentos fora de ordem, descarta duplicatas e envia ACKs confirmando recebimento ao remetente.",
            headerFieldsBreakdown = listOf(
                "Portas L4" to "Origem=Efêmera (49152–65535) -> Destino=$port",
                "Flags TCP" to "SYN • SYN-ACK • ACK • PSH • FIN • RST",
                "MSS & Janela" to "MSS=1460 B | Controle de Fluxo (Window Size)",
                "Confiabilidade" to if (isDnsOnly) "UDP sem conexão (rápido, sem retransmissão)" else "TCP orientado a conexão (retransmite perdas)"
            ),
            liveFields = listOf(
                "Protocolo / Porta" to "${transport?.protocolLabel ?: "TCP"} • Porta $port",
                "TCP Handshake" to (transport?.tcpHandshakeMs?.let { "$it ms (SYN→ACK)" } ?: "—"),
                "Perda & Jitter" to (audit?.let {
                    "${it.packetLossPercent}% perda • Jitter ${String.format(Locale.US, "%.1f", it.jitterMs)} ms"
                } ?: "Sem amostra contínua"),
                "Portas Abertas" to (audit?.let {
                    val targetOpen = it.portExposures.count { p -> p.isOpen }
                    val routerOpen = it.routerPortExposures.count { p -> p.isOpen }
                    "$targetOpen no alvo • $routerOpen no roteador"
                } ?: "—")
            ),
            securityNotes = if (l4Findings.isNotEmpty()) {
                l4Findings.map { "[${it.severity.label}] ${it.title}: ${it.evidence}" }
            } else {
                listOf(
                    "Riscos típicos L4: SYN Flood (esgota fila de conexões), UDP Amplification, Port Scan e serviços administrativos abertos (Telnet/23, FTP/21).",
                    "O controle de congestionamento TCP reduz automaticamente a velocidade se detectar perda de pacotes."
                )
            },
            hasActiveAlert = l4Findings.isNotEmpty()
        )

        val l3 = OsiLayerSpec(
            layerNumber = 3,
            name = "Camada 3 • Rede",
            shortTitle = "Endereçamento IP, TTL & Roteamento",
            tcpIpEquivalent = "Internet (TCP/IP)",
            pduName = "Pacote IP (IPv4 / IPv6)",
            headerAdded = "IPv4 Header (20B: Version=4, TTL=64, Protocolo, IP Origem/Destino)",
            estimatedOverheadBytes = 20,
            protocols = "IPv4 / IPv6 • ICMP (Traceroute) • BGP (Sistemas Autônomos)",
            accentRole = OsiAccentRole.NETWORK_CYAN,
            actionTx = "Encapsula o segmento com IP de Origem ($originIp) e IP de Destino ($destIp) — que permanecem fixos até o fim — e define TTL=64.",
            actionRx = "Cada roteador da rota lê o IP Destino, subtrai 1 do TTL (se chegar a 0 devolve ICMP Time Exceeded) e decide o próximo salto pela tabela BGP.",
            headerFieldsBreakdown = listOf(
                "Versão / Tamanho" to "IPv4 (IHL=20B) • Total Max = 1500B (MTU)",
                "Campo TTL" to "Inicial=64 • Restante aprox.=${(64 - hopCount).coerceAtLeast(1)} ($hopCount saltos)",
                "Proto Interno" to if (isDnsOnly) "17 (UDP) / 1 (ICMP Sonda)" else "6 (TCP) / 1 (ICMP Sonda)",
                "Endereços L3" to "Src=$originIp -> Dst=$destIp (Fixos na rota)"
            ),
            liveFields = listOf(
                "LAN -> IP Público" to "${telemetry.localIp} -> ${telemetry.publicIp.ifBlank { "—" }}",
                "IP & ASN Destino" to (destHop?.geo?.asn?.takeIf { it.isNotBlank() }?.let { "$destIp ($it)" } ?: destIp),
                "Gateway L3" to telemetry.gatewayIp.ifBlank { "—" },
                "Saltos Medidos" to "$hopCount nós ($realIcmpCount ICMP reais)"
            ),
            securityNotes = if (l3Findings.isNotEmpty()) {
                l3Findings.map { "[${it.severity.label}] ${it.title}: ${it.evidence}" }
            } else {
                listOf(
                    "Riscos típicos L3: IP Spoofing, ICMP Flood (DDoS), BGP Hijacking de prefixos e gargalo no gateway R1.",
                    "Nota: o IP Privado local (${telemetry.localIp}) passa por NAT no roteador para sair com IP Público."
                )
            },
            hasActiveAlert = l3Findings.isNotEmpty()
        )

        val l2 = OsiLayerSpec(
            layerNumber = 2,
            name = "Camada 2 • Enlace de Dados",
            shortTitle = "Quadros, Endereço MAC & ARP na LAN",
            tcpIpEquivalent = "Acesso à Rede (TCP/IP)",
            pduName = "Quadro (Frame 802.11 / 802.3)",
            headerAdded = "Header MAC (14–24B: MAC Origem/Destino) + Trailer FCS/CRC-32 (4B)",
            estimatedOverheadBytes = 22,
            protocols = "IEEE 802.11 (${wifiConn?.wifiStandardLabel ?: telemetry.connectionType}) • ARP • MAC Salto-a-Salto",
            accentRole = OsiAccentRole.DATALINK_EMERALD,
            actionTx = "Usa ARP para descobrir o MAC do roteador (${gatewayMacDisplay}), envolve o pacote IP no quadro com MAC Origem→Destino e anexa CRC-32.",
            actionRx = "Verifica o CRC-32 no fim do quadro (descarta se corrompido). Se o MAC de destino bater, remove o quadro L2; roteadores reescrevem o MAC a cada salto!",
            headerFieldsBreakdown = listOf(
                "Endereços MAC" to "Origem=${telemetry.networkInterface.ifBlank { "wlan0" }} -> Próximo Salto=$gatewayMacDisplay",
                "Protocolo ARP" to "Resolve IP ${telemetry.gatewayIp.ifBlank { "Gateway" }} <-> Endereço físico MAC",
                "Cifra Link L2" to (wifi?.nearbyNetworks?.firstOrNull { it.isConnected }?.security ?: "WPA2/WPA3 ou Link Operadora"),
                "Trailer FCS" to "CRC-32 (4 Bytes no final do quadro para checar erros)"
            ),
            liveFields = listOf(
                "Interface / Rede" to (wifiConn?.let { "${it.ssid} (${telemetry.networkInterface.ifBlank { "wlan0" }})" }
                    ?: "${telemetry.connectionType} (${telemetry.networkInterface.ifBlank { "—" }})"),
                "Roteador / BSSID" to "${telemetry.gatewayDeviceName.ifBlank { "Gateway" }} • $gatewayMacDisplay",
                "Tabela ARP" to (audit?.arpSummary?.ifBlank { null } ?: "Aguardando auditoria"),
                "Dispositivos LAN" to (wifi?.let { "${it.totalActiveDevicesCount} ativos (~${it.estimatedPeopleCount} pessoas)" } ?: "—")
            ),
            securityNotes = if (l2Findings.isNotEmpty()) {
                l2Findings.map { "[${it.severity.label}] ${it.title}: ${it.evidence}" }
            } else {
                listOf(
                    "Riscos típicos L2: ARP Spoofing/Poisoning (MITM na mesma rede Wi-Fi), MAC Flooding em switches e ataque Deauth 802.11.",
                    "Diferença crucial: enquanto o IP é fim-a-fim, o endereço MAC muda em cada roteador do caminho."
                )
            },
            hasActiveAlert = l2Findings.isNotEmpty()
        )

        val l1 = OsiLayerSpec(
            layerNumber = 1,
            name = "Camada 1 • Física",
            shortTitle = "Bits, Sinais de Rádio RF & Fibra Óptica",
            tcpIpEquivalent = "Acesso à Rede (TCP/IP)",
            pduName = "Bits (0/1) • Símbolos RF / Luz",
            headerAdded = "Preâmbulo Físico + SFD (8B sincronismo de clock)",
            estimatedOverheadBytes = 8,
            protocols = "RF Wi-Fi 2.4/5 GHz (OFDM/QAM) • 4G/5G NR • Fibra Óptica DWDM",
            accentRole = OsiAccentRole.PHYSICAL_STEEL,
            actionTx = "Converte cada bit do quadro em ondas eletromagnéticas na antena do celular até o roteador, seguindo depois por cabos Ethernet e fibra óptica.",
            actionRx = "A antena/transceptor capta variações de fase, amplitude e frequência (OFDM/QAM), sincroniza pelo preâmbulo e reconstrói os bits 0 e 1.",
            headerFieldsBreakdown = listOf(
                "Portadora / Canal" to (wifiConn?.let { "${it.band.label} • Canal ${it.channel} (${it.frequencyMhz} MHz)" } ?: telemetry.connectionType),
                "Taxa Link L1" to (wifiConn?.let { "${it.linkSpeedMbps} Mbps nominal (${it.wifiStandardLabel})" } ?: "Taxa adaptativa pelo SNR"),
                "Sinal Recebido" to (wifiConn?.let { "${it.rssiDbm} dBm (${it.signalPercent}% • ${it.qualityLabel})" } ?: "Sem leitura Wi-Fi RSSI"),
                "Meio Tronco" to "Rádio local -> Par Trançado / Fibra Óptica Submarina"
            ),
            liveFields = listOf(
                "Sinal Wi-Fi" to (wifiConn?.let { "${it.rssiDbm} dBm (${it.qualityLabel})" } ?: "Conexão ${telemetry.connectionType}"),
                "Canal Atual" to (wifiConn?.let { "Ch ${it.channel} (${it.band.label})" } ?: "—"),
                "Melhor Canal" to (wifi?.let { w ->
                    val c5 = w.bestChannel5?.let { "5GHz Ch ${it.channel}" }
                    val c24 = w.bestChannel24?.let { "2.4GHz Ch ${it.channel}" }
                    listOfNotNull(c5, c24).joinToString(" • ").ifBlank { "Analisar Wi-Fi" }
                } ?: "Abra a aba Wi-Fi para medir"),
                "Permissão RF" to if (telemetry.locationPermissionGranted) "Concedida (Scan/BSSID ativo)" else "Negada (Sem scan BSSID)"
            ),
            securityNotes = buildList {
                if (l1Congested) {
                    add("[Atenção] Interferência alta detectada no canal atual (${wifiConn?.channel}) — degrada SNR e causa retransmissões.")
                }
                add("Riscos típicos L1: Interferência co-canal, atenuação por paredes, Jamming de rádio (bloqueio RF) e corte físico de fibra.")
            },
            hasActiveAlert = l1Congested
        )

        val baseList = listOf(l7, l6, l5, l4, l3, l2, l1)
        val ordered = if (direction == OsiEncapsulationDirection.ENCAPSULATION_TX) {
            baseList
        } else {
            baseList.reversed()
        }

        val totalHeaderOverhead = (if (isDnsOnly) 8 else 20) + 20 + 22 + (if (isTls) 29 else 0)
        return OsiStackAnalysis(
            direction = direction,
            layers = ordered,
            totalHeaderOverheadBytes = totalHeaderOverhead,
            mtuBytes = 1500,
            mssBytes = 1460
        )
    }
}
