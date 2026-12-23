package com.example.network

import android.content.Context
import com.example.core.DiagnosticLogger
import com.example.model.AttackPathNode
import com.example.model.DeviceTelemetry
import com.example.model.DiscoveredLanDevice
import com.example.model.NetworkAlertCategory
import com.example.model.NetworkSecurityAlert
import com.example.model.SecuritySeverity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class IntrusionScanResult(
    val devices: List<DiscoveredLanDevice>,
    val alerts: List<NetworkSecurityAlert>,
    val arpReadable: Boolean,
    val arpRestrictionNote: String,
    val detectedGatewayMac: String,
    val scannedAtLabel: String,
    val statusMessage: String
)

data class ArpEntry(
    val ip: String,
    val mac: String,
    val iface: String
)

data class TcpSocketSnapshot(
    val readable: Boolean,
    val synRecvCount: Int,
    val establishedCount: Int,
    val foreignIps: Map<String, Int>
)

class IntrusionDetectionEngine(private val context: Context) {

    companion object {
        private const val UNAVAILABLE_MAC = "Indisponível (restrição Android)"
        private val ROUTER_RISKY_PORTS = listOf(
            21 to "FTP (sem criptografia)",
            22 to "SSH",
            23 to "Telnet (inseguro)",
            80 to "HTTP Admin",
            445 to "SMB",
            7547 to "TR-069 (ISP)",
            8080 to "HTTP Admin Alternativo"
        )

        internal fun parseArpContent(content: String): List<ArpEntry> {
            return content.lineSequence()
                .drop(1)
                .mapNotNull { raw ->
                    val cols = raw.trim().split(Regex("\\s+"))
                    if (cols.size >= 6) {
                        val ip = cols[0].trim()
                        val mac = cols[3].trim().uppercase(Locale.US)
                        val iface = cols[5].trim()
                        if (ip.count { it == '.' } == 3 &&
                            mac.matches(Regex("([0-9A-F]{2}:){5}[0-9A-F]{2}")) &&
                            mac != "00:00:00:00:00:00"
                        ) {
                            ArpEntry(ip = ip, mac = mac, iface = iface)
                        } else null
                    } else null
                }
                .toList()
        }

        internal fun parseIpNeighOutput(output: String): List<ArpEntry> {
            val regex = Regex("""^(\d{1,3}(?:\.\d{1,3}){3})\s+dev\s+(\S+).*lladdr\s+([0-9a-fA-F:]{17})""")
            return output.lineSequence()
                .mapNotNull { line ->
                    val m = regex.find(line.trim()) ?: return@mapNotNull null
                    val mac = m.groupValues[3].uppercase(Locale.US)
                    if (mac == "00:00:00:00:00:00") return@mapNotNull null
                    ArpEntry(ip = m.groupValues[1], mac = mac, iface = m.groupValues[2])
                }
                .toList()
        }

        internal fun detectDuplicateMacGroups(entries: List<ArpEntry>): Map<String, List<String>> {
            return entries
                .groupBy { it.mac.uppercase(Locale.US) }
                .filter { (_, list) -> list.map { it.ip }.distinct().size >= 2 }
                .mapValues { (_, list) -> list.map { it.ip }.distinct().sorted() }
        }

        internal fun parseProcNetTcpContent(content: String): TcpSocketSnapshot {
            var synRecv = 0
            var established = 0
            val foreignCounts = mutableMapOf<String, Int>()
            content.lineSequence().drop(1).forEach { line ->
                val cols = line.trim().split(Regex("\\s+"))
                if (cols.size >= 4) {
                    val remAddrHex = cols[2]
                    val stateHex = cols[3].uppercase(Locale.US)
                    val remoteIp = decodeLittleEndianHexIpv4(remAddrHex.substringBefore(":"))
                    when (stateHex) {
                        "03" -> synRecv++
                        "01" -> established++
                    }
                    if (remoteIp != null && remoteIp != "0.0.0.0" && remoteIp != "127.0.0.1") {
                        foreignCounts[remoteIp] = (foreignCounts[remoteIp] ?: 0) + 1
                    }
                }
            }
            return TcpSocketSnapshot(
                readable = true,
                synRecvCount = synRecv,
                establishedCount = established,
                foreignIps = foreignCounts
            )
        }

        private fun decodeLittleEndianHexIpv4(hexIp: String): String? {
            if (hexIp.length != 8) return null
            return runCatching {
                val b0 = hexIp.substring(6, 8).toInt(16)
                val b1 = hexIp.substring(4, 6).toInt(16)
                val b2 = hexIp.substring(2, 4).toInt(16)
                val b3 = hexIp.substring(0, 2).toInt(16)
                "$b0.$b1.$b2.$b3"
            }.getOrNull()
        }

        internal fun buildAttackPath(
            attackerIp: String,
            attackerMac: String,
            gatewayIp: String,
            gatewayMac: String,
            localIp: String,
            localIface: String,
            isExternalAttack: Boolean = false
        ): List<AttackPathNode> {
            val nodes = mutableListOf<AttackPathNode>()
            nodes.add(
                AttackPathNode(
                    label = if (isExternalAttack) "Origem Remota" else "Atacante / Novo Host",
                    ip = attackerIp,
                    mac = attackerMac,
                    roleCode = "SRC_ATK",
                    isThreat = true
                )
            )
            if (isExternalAttack) {
                nodes.add(
                    AttackPathNode(
                        label = "Internet / ISP",
                        ip = "WAN",
                        mac = "L3/BGP",
                        roleCode = "WAN_ISP"
                    )
                )
            }
            if (gatewayIp.isNotBlank() && gatewayIp != attackerIp) {
                nodes.add(
                    AttackPathNode(
                        label = "Roteador / Gateway",
                        ip = gatewayIp,
                        mac = gatewayMac.ifBlank { UNAVAILABLE_MAC },
                        roleCode = "RTR_GW",
                        isGateway = true
                    )
                )
            }
            nodes.add(
                AttackPathNode(
                    label = "Seu Aparelho",
                    ip = localIp.ifBlank { "127.0.0.1" },
                    mac = localIface.ifBlank { "LAN" },
                    roleCode = "DST_DEV",
                    isTargetSelf = true
                )
            )
            return nodes
        }
    }

    suspend fun scanNetworkForIntrusions(
        telemetry: DeviceTelemetry,
        trustedKeys: Set<String>,
        gatewayBaselineMac: String,
        enableNewDeviceAlerts: Boolean,
        enableRouterAlerts: Boolean,
        enableAttackAlerts: Boolean
    ): IntrusionScanResult = withContext(Dispatchers.IO) {
        val nowLabel = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(Date())
        val localIp = telemetry.localIp.ifBlank { "127.0.0.1" }
        val gatewayIp = telemetry.gatewayIp.trim()
        val gwMacFromTelemetry = telemetry.gatewayMac.trim().uppercase(Locale.US)

        // 1. Read real ARP / neighbor cache
        val (arpEntries, arpReadable, arpNote) = readNeighborTable()
        val arpByIp = arpEntries.associateBy { it.ip }.toMutableMap()
        if (gatewayIp.isNotBlank() && gwMacFromTelemetry.isNotBlank() && !arpByIp.containsKey(gatewayIp)) {
            arpByIp[gatewayIp] = ArpEntry(gatewayIp, gwMacFromTelemetry, telemetry.networkInterface)
        }

        // 2. Real bounded LAN host discovery around gateway & local IP
        val discoveredMap = mutableMapOf<String, DiscoveredLanDevice>()
        val probeTargets = buildLanProbeTargets(localIp, gatewayIp, arpByIp.keys)

        coroutineScope {
            val probeResults = probeTargets.map { candidateIp ->
                async {
                    val isSelf = candidateIp == localIp
                    val isGw = candidateIp == gatewayIp
                    if (isSelf) {
                        DiscoveredLanDevice(
                            ip = localIp,
                            mac = telemetry.networkInterface.ifBlank { "LOCAL" },
                            isLocalSelf = true,
                            vendor = android.os.Build.MANUFACTURER.orEmpty(),
                            discoverySource = "Interface local",
                            isTrusted = true,
                            rttMs = 0L,
                            lastSeenLabel = nowLabel
                        )
                    } else {
                        val arpEntry = arpByIp[candidateIp]
                        val start = System.nanoTime()
                        val reachable = runCatching {
                            InetAddress.getByName(candidateIp).isReachable(180)
                        }.getOrDefault(false)
                        val quickPorts = if (isGw) {
                            probePorts(candidateIp, ROUTER_RISKY_PORTS.map { it.first }, timeoutMs = 190)
                        } else if (!reachable && arpEntry == null) {
                            probePorts(candidateIp, listOf(80, 443, 22, 445, 53, 8080), timeoutMs = 110)
                        } else emptyList()
                        val rttMs = if (reachable || quickPorts.isNotEmpty()) {
                            ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
                        } else null

                        if (reachable || quickPorts.isNotEmpty() || arpEntry != null || isGw) {
                            val resolvedMac = arpEntry?.mac
                                ?: if (isGw && gwMacFromTelemetry.isNotBlank()) gwMacFromTelemetry else UNAVAILABLE_MAC
                            val vendor = if (resolvedMac.contains(":")) lookupVendorPrefix(resolvedMac) else ""
                            val trustKey = if (resolvedMac.contains(":")) "$candidateIp|$resolvedMac" else candidateIp
                            val isTrusted = isGw && trustedKeys.isEmpty() ||
                                trustedKeys.contains(trustKey) ||
                                trustedKeys.contains(candidateIp)
                            DiscoveredLanDevice(
                                ip = candidateIp,
                                mac = resolvedMac,
                                isGateway = isGw,
                                vendor = vendor,
                                discoverySource = when {
                                    arpEntry != null -> "ARP/Vizinhos"
                                    quickPorts.isNotEmpty() -> "TCP/${quickPorts.first()}"
                                    else -> "ICMP/LAN"
                                },
                                isTrusted = isTrusted,
                                openPorts = quickPorts,
                                rttMs = rttMs,
                                lastSeenLabel = nowLabel
                            )
                        } else null
                    }
                }
            }.awaitAll()

            probeResults.filterNotNull().forEach { dev ->
                discoveredMap[dev.ip] = dev
            }
        }

        val devices = discoveredMap.values.sortedWith(
            compareByDescending<DiscoveredLanDevice> { it.isGateway }
                .thenByDescending { it.isLocalSelf }
                .thenBy { ipv4LastOctet(it.ip) }
        )

        val gwDevice = devices.firstOrNull { it.isGateway }
        val detectedGwMac = gwDevice?.mac?.takeIf { it.contains(":") }.orEmpty()
        val alerts = mutableListOf<NetworkSecurityAlert>()

        // 3. Detect Gateway MAC hijack / unauthorized router swap (ARP Spoofing / Evil Twin)
        if (enableRouterAlerts &&
            gatewayBaselineMac.isNotBlank() &&
            detectedGwMac.isNotBlank() &&
            !gatewayBaselineMac.equals(detectedGwMac, ignoreCase = true)
        ) {
            alerts.add(
                NetworkSecurityAlert(
                    id = "gw_mac_${gatewayIp}_${detectedGwMac}",
                    category = NetworkAlertCategory.ARP_SPOOFING,
                    severity = SecuritySeverity.CRITICAL,
                    title = "MAC do Roteador Alterado!",
                    summary = "O roteador $gatewayIp mudou de $gatewayBaselineMac para $detectedGwMac (possível ataque MITM ou roteador falso).",
                    detectedAtLabel = nowLabel,
                    attackerIp = gatewayIp,
                    attackerMac = detectedGwMac,
                    attackPath = buildAttackPath(
                        attackerIp = gatewayIp,
                        attackerMac = detectedGwMac,
                        gatewayIp = gatewayIp,
                        gatewayMac = gatewayBaselineMac,
                        localIp = localIp,
                        localIface = telemetry.networkInterface
                    ),
                    evidence = "Baseline salvo: $gatewayBaselineMac • Atual observado: $detectedGwMac",
                    recommendation = "Desconecte imediatamente se não trocou o roteador. Valide o MAC na etiqueta do equipamento e troque a senha do Wi-Fi."
                )
            )
        }

        // 4. Detect duplicate MAC across different IPs (classic ARP spoofing)
        val duplicateMacs = detectDuplicateMacGroups(arpByIp.values.toList())
        if (enableAttackAlerts && duplicateMacs.isNotEmpty()) {
            duplicateMacs.forEach { (mac, ips) ->
                val suspectIp = ips.firstOrNull { it != gatewayIp } ?: ips.first()
                alerts.add(
                    NetworkSecurityAlert(
                        id = "dup_mac_$mac",
                        category = NetworkAlertCategory.ARP_SPOOFING,
                        severity = SecuritySeverity.CRITICAL,
                        title = "ARP Spoofing Detectado",
                        summary = "O mesmo endereço MAC ($mac) responde por múltiplos IPs: ${ips.joinToString(", ")}.",
                        detectedAtLabel = nowLabel,
                        attackerIp = suspectIp,
                        attackerMac = mac,
                        attackPath = buildAttackPath(
                            attackerIp = suspectIp,
                            attackerMac = mac,
                            gatewayIp = gatewayIp,
                            gatewayMac = detectedGwMac,
                            localIp = localIp,
                            localIface = telemetry.networkInterface
                        ),
                        evidence = "Tabela ARP/vizinhos reportou MAC duplicado entre ${ips.size} IPs.",
                        recommendation = "Alguém na rede pode estar interceptando tráfego (MITM). Reinicie o roteador, use HTTPS/VPN e ative proteção ARP/isolamento de clientes."
                    )
                )
            }
        }

        // 5. Detect unauthorized / insecure router exposure
        if (enableRouterAlerts && gwDevice != null) {
            val riskyOpen = gwDevice.openPorts.filter { it in setOf(21, 23, 445, 7547) }
            if (riskyOpen.isNotEmpty()) {
                val portDesc = riskyOpen.joinToString(", ") { p ->
                    ROUTER_RISKY_PORTS.firstOrNull { it.first == p }?.let { "${it.first}/${it.second}" } ?: "$p"
                }
                alerts.add(
                    NetworkSecurityAlert(
                        id = "rtr_ports_${gwDevice.ip}_${riskyOpen.joinToString("_")}",
                        category = NetworkAlertCategory.UNAUTHORIZED_ROUTER,
                        severity = SecuritySeverity.HIGH,
                        title = "Porta Sensível Aberta no Roteador",
                        summary = "O roteador ${gwDevice.ip} expõe serviço(s) de risco: $portDesc.",
                        detectedAtLabel = nowLabel,
                        attackerIp = gwDevice.ip,
                        attackerMac = gwDevice.mac,
                        attackPath = buildAttackPath(
                            attackerIp = gwDevice.ip,
                            attackerMac = gwDevice.mac,
                            gatewayIp = gatewayIp,
                            gatewayMac = detectedGwMac,
                            localIp = localIp,
                            localIface = telemetry.networkInterface
                        ),
                        evidence = "Conexão TCP confirmada nas portas: ${riskyOpen.joinToString(", ")}",
                        recommendation = "Acesse o painel do roteador, desative Telnet/FTP/TR-069 remoto, altere a senha padrão de administrador e atualize o firmware."
                    )
                )
            }
        }

        // 6. Detect new / untrusted devices on LAN (only flag non-self, non-gateway unknown devices)
        if (enableNewDeviceAlerts) {
            devices.filter { !it.isLocalSelf && !it.isGateway && !it.isTrusted }.forEach { dev ->
                alerts.add(
                    NetworkSecurityAlert(
                        id = "new_dev_${dev.ip}_${dev.mac}",
                        category = NetworkAlertCategory.NEW_DEVICE,
                        severity = SecuritySeverity.MEDIUM,
                        title = "Novo Dispositivo Não Autorizado",
                        summary = "Dispositivo desconhecido (${dev.ip}) detectado na rede local${if (dev.vendor.isNotBlank()) " • ${dev.vendor}" else ""}.",
                        detectedAtLabel = nowLabel,
                        attackerIp = dev.ip,
                        attackerMac = dev.mac,
                        attackPath = buildAttackPath(
                            attackerIp = dev.ip,
                            attackerMac = dev.mac,
                            gatewayIp = gatewayIp,
                            gatewayMac = detectedGwMac,
                            localIp = localIp,
                            localIface = telemetry.networkInterface
                        ),
                        evidence = "Origem: ${dev.discoverySource}${if (dev.openPorts.isNotEmpty()) " • Portas: ${dev.openPorts.joinToString(",")}" else ""}",
                        recommendation = "Se reconhecer este aparelho, marque como Confiável. Caso contrário, troque a senha do Wi-Fi e bloqueie o acesso no roteador."
                    )
                )
            }
        }

        // 7. Check /proc/net/tcp for real active SYN_RECV / connection flood spikes
        if (enableAttackAlerts) {
            val tcpSnap = readProcNetTcp()
            if (tcpSnap.readable && (tcpSnap.synRecvCount >= 5 || tcpSnap.establishedCount >= 65)) {
                val topPeer = tcpSnap.foreignIps.maxByOrNull { it.value }
                val peerIp = topPeer?.key ?: gatewayIp.ifBlank { "Remoto" }
                alerts.add(
                    NetworkSecurityAlert(
                        id = "tcp_spike_${peerIp}_${tcpSnap.synRecvCount}",
                        category = NetworkAlertCategory.CYBER_ATTACK,
                        severity = if (tcpSnap.synRecvCount >= 12) SecuritySeverity.CRITICAL else SecuritySeverity.HIGH,
                        title = "Anomalia de Conexões TCP",
                        summary = "Pico real detectado: ${tcpSnap.synRecvCount} conexões SYN_RECV e ${tcpSnap.establishedCount} ativas.",
                        detectedAtLabel = nowLabel,
                        attackerIp = peerIp,
                        attackerMac = arpByIp[peerIp]?.mac ?: UNAVAILABLE_MAC,
                        attackPath = buildAttackPath(
                            attackerIp = peerIp,
                            attackerMac = arpByIp[peerIp]?.mac ?: "TCP/IP Remoto",
                            gatewayIp = gatewayIp,
                            gatewayMac = detectedGwMac,
                            localIp = localIp,
                            localIface = telemetry.networkInterface,
                            isExternalAttack = topPeer != null && !peerIp.startsWith("192.168.") && !peerIp.startsWith("10.")
                        ),
                        evidence = "Leitura /proc/net/tcp: SYN_RECV=${tcpSnap.synRecvCount}, ESTABLISHED=${tcpSnap.establishedCount}${topPeer?.let { ", maior origem=${it.key} (${it.value} conexões)" } ?: ""}",
                        recommendation = "Verifique apps em segundo plano, encerre conexões suspeitas e ative firewall/DNS seguro."
                    )
                )
            }
        }

        val status = when {
            alerts.any { it.severity == SecuritySeverity.CRITICAL } ->
                "ALERTA CRÍTICO: ${alerts.size} ocorrência(s) detectada(s) às $nowLabel"
            alerts.isNotEmpty() ->
                "${alerts.size} aviso(s) ativo(s) • ${devices.size} host(s) visível(is)"
            else ->
                "Rede estável • ${devices.size} host(s) verificado(s) às $nowLabel"
        }

        DiagnosticLogger.info("IDS", status)
        IntrusionScanResult(
            devices = devices,
            alerts = alerts.sortedByDescending { it.severity.ordinal },
            arpReadable = arpReadable,
            arpRestrictionNote = arpNote,
            detectedGatewayMac = detectedGwMac,
            scannedAtLabel = nowLabel,
            statusMessage = status
        )
    }

    private fun readNeighborTable(): Triple<List<ArpEntry>, Boolean, String> {
        // Attempt 1: /proc/net/arp (works on Android <= 9 and rooted/permissive kernels)
        val arpFile = File("/proc/net/arp")
        val procResult = runCatching {
            if (arpFile.exists() && arpFile.canRead()) {
                val parsed = parseArpContent(arpFile.readText())
                if (parsed.isNotEmpty()) {
                    return Triple(parsed, true, "MACs lidos via /proc/net/arp")
                }
            }
            emptyList<ArpEntry>()
        }.getOrDefault(emptyList())

        if (procResult.isNotEmpty()) {
            return Triple(procResult, true, "MACs lidos via /proc/net/arp")
        }

        // Attempt 2: ip neigh show (bounded timeout)
        val neighResult = runCatching {
            val proc = ProcessBuilder("ip", "neigh", "show").redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText()
            proc.waitFor()
            parseIpNeighOutput(out)
        }.getOrDefault(emptyList())

        if (neighResult.isNotEmpty()) {
            return Triple(neighResult, true, "MACs lidos via ip neigh")
        }

        return Triple(
            emptyList(),
            false,
            "O Android 10+ oculta MACs de terceiros por privacidade; a varredura continua detectando IPs, portas e alterações do roteador."
        )
    }

    private fun readProcNetTcp(): TcpSocketSnapshot {
        val file = File("/proc/net/tcp")
        return runCatching {
            if (file.exists() && file.canRead()) {
                parseProcNetTcpContent(file.readText())
            } else {
                TcpSocketSnapshot(false, 0, 0, emptyMap())
            }
        }.getOrDefault(TcpSocketSnapshot(false, 0, 0, emptyMap()))
    }

    private fun buildLanProbeTargets(localIp: String, gatewayIp: String, knownIps: Set<String>): List<String> {
        val targets = linkedSetOf<String>()
        if (localIp.isNotBlank() && localIp != "127.0.0.1") targets.add(localIp)
        if (gatewayIp.isNotBlank()) targets.add(gatewayIp)
        targets.addAll(knownIps.filter { it.count { c -> c == '.' } == 3 })

        val refIp = if (localIp.count { it == '.' } == 3 && localIp != "127.0.0.1") localIp else gatewayIp
        if (refIp.count { it == '.' } == 3) {
            val prefix = refIp.substringBeforeLast(".")
            val selfOctet = localIp.substringAfterLast(".").toIntOrNull() ?: 10
            // Scan common router/infrastructure octets + window around user IP (fast & bounded)
            val priorityOctets = linkedSetOf(1, 2, 10, 50, 100, 254)
            for (d in -12..12) {
                val cand = selfOctet + d
                if (cand in 1..254) priorityOctets.add(cand)
            }
            priorityOctets.take(34).forEach { oct ->
                targets.add("$prefix.$oct")
            }
        }
        return targets.toList().take(42)
    }

    private fun probePorts(ip: String, ports: List<Int>, timeoutMs: Int): List<Int> {
        return ports.filter { port ->
            runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip, port), timeoutMs)
                    true
                }
            }.getOrDefault(false)
        }
    }

    private fun ipv4LastOctet(ip: String): Int {
        return ip.substringAfterLast(".").toIntOrNull() ?: 999
    }

    private fun lookupVendorPrefix(mac: String): String {
        val prefix = mac.uppercase(Locale.US).replace("-", ":").take(8)
        return when (prefix) {
            "50:C7:BF", "C0:25:E9", "B0:BE:76", "98:DA:C4", "EC:08:6B", "18:D6:C7", "F4:F2:6D", "70:4F:57" -> "TP-Link"
            "00:1A:3F", "64:6E:6C", "78:32:1B", "38:22:D6", "B8:EC:A3", "C4:71:54" -> "Intelbras"
            "00:E0:FC", "28:6E:D4", "48:46:FB", "54:89:98", "70:72:3C", "E4:68:A3" -> "Huawei"
            "20:89:86", "34:E0:CF", "4C:09:B4", "74:B5:7E", "9C:D2:4B", "D4:72:26" -> "ZTE"
            "4C:5E:0C", "64:D1:54", "CC:2D:E0", "D4:CA:6D", "E4:8D:8C", "B8:69:F4" -> "MikroTik"
            "04:18:D6", "18:E8:29", "24:A4:3C", "78:8A:20", "F0:9F:C2" -> "Ubiquiti"
            "00:1B:11", "1C:7E:E5", "90:94:E4", "C8:BE:19" -> "D-Link"
            else -> ""
        }
    }
}
