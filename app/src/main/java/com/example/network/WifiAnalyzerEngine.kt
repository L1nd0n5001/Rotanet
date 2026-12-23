package com.example.network

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.ConnectedWifiSummary
import com.example.model.DeviceTelemetry
import com.example.model.LanConnectedDevice
import com.example.model.ScannedWifiNetwork
import com.example.model.WifiAnalysisReport
import com.example.model.WifiBand
import com.example.model.WifiChannelScore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class WifiAnalyzerEngine(private val context: Context) {

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    suspend fun runWifiAnalysis(telemetry: DeviceTelemetry): WifiAnalysisReport = withContext(Dispatchers.IO) {
        val hasFine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val locationGranted = hasFine || hasCoarse

        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeCaps = cm?.activeNetwork?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
        val isWifiTransport = activeCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val wifiEnabled = runCatching { wm?.isWifiEnabled ?: false }.getOrDefault(false)

        // 1. Trigger a real Wi-Fi scan when permitted (Android 9+ throttles background scans gracefully)
        if (wm != null && wifiEnabled && locationGranted) {
            runCatching { wm.startScan() }
            delay(450L)
        }

        // 2. Read current connected Wi-Fi info
        val wifiInfo = runCatching { wm?.connectionInfo }.getOrNull()
        val connectedBssidRaw = wifiInfo?.bssid?.trim()?.uppercase().orEmpty()
        val connectedBssid = connectedBssidRaw.takeIf {
            it.isNotBlank() && it != "02:00:00:00:00:00" && it != "00:00:00:00:00:00"
        }.orEmpty()
        val connectedFreq = wifiInfo?.frequency?.takeIf { it > 0 } ?: 0
        val connectedRssi = wifiInfo?.rssi?.takeIf { it in -120..-1 } ?: -65
        val linkSpeed = wifiInfo?.linkSpeed?.takeIf { it > 0 } ?: 0

        val connectedSsid = if (locationGranted && wifiInfo != null) {
            val raw = wifiInfo.ssid?.trim()?.removeSurrounding("\"").orEmpty()
            if (raw.isNotBlank() && !raw.equals("<unknown ssid>", ignoreCase = true)) raw
            else telemetry.wifiSsid.ifBlank { "Wi-Fi Conectado" }
        } else {
            telemetry.wifiSsid.ifBlank { if (isWifiTransport) "Wi-Fi Ativo (Sem GPS/Nome)" else "Sem Wi-Fi" }
        }

        val isConnectedToWifi = isWifiTransport || (wifiEnabled && connectedFreq > 0 && telemetry.localIp != "127.0.0.1")

        val connectedSummary = if (isConnectedToWifi && connectedFreq > 0) {
            val band = frequencyToBand(connectedFreq)
            val channel = frequencyToChannel(connectedFreq)
            val subnetCidr = buildSubnetPrefix(telemetry.localIp)?.let { "$it.0/24" } ?: "Rede Local"
            val stdLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wifiInfo != null) {
                wifiStandardToLabel(wifiInfo.wifiStandard)
            } else {
                if (band == WifiBand.BAND_5_GHZ) "802.11ac / n" else "802.11n / g"
            }
            ConnectedWifiSummary(
                ssid = connectedSsid,
                bssid = connectedBssid.ifBlank { telemetry.gatewayMac },
                rssiDbm = connectedRssi,
                signalPercent = rssiToPercent(connectedRssi),
                qualityLabel = rssiToQualityLabel(connectedRssi),
                frequencyMhz = connectedFreq,
                channel = channel,
                band = band,
                linkSpeedMbps = linkSpeed,
                wifiStandardLabel = stdLabel,
                localIp = telemetry.localIp,
                gatewayIp = telemetry.gatewayIp,
                subnetCidr = subnetCidr
            )
        } else null

        // 3. Parse scanned nearby Wi-Fi networks
        val rawResults: List<ScanResult> = if (wm != null && locationGranted) {
            runCatching { wm.scanResults.orEmpty() }.getOrDefault(emptyList())
        } else emptyList()

        val parsedNetworks = rawResults.mapNotNull { sr ->
            val bssid = sr.BSSID?.trim()?.uppercase().orEmpty()
            val ssidName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                sr.wifiSsid?.toString()?.removeSurrounding("\"")?.trim().orEmpty()
            } else {
                sr.SSID?.trim().orEmpty()
            }.ifBlank { "(Rede Oculta)" }
            val freq = sr.frequency
            if (freq <= 0) return@mapNotNull null
            val channel = frequencyToChannel(freq)
            val band = frequencyToBand(freq)
            val rssi = sr.level
            val isConn = (connectedBssid.isNotBlank() && bssid.equals(connectedBssid, ignoreCase = true)) ||
                (connectedSsid.isNotBlank() && ssidName == connectedSsid && freq == connectedFreq)

            ScannedWifiNetwork(
                ssid = ssidName,
                bssid = bssid,
                vendor = lookupVendorFromMac(bssid).orEmpty(),
                rssiDbm = rssi,
                signalPercent = rssiToPercent(rssi),
                frequencyMhz = freq,
                channel = channel,
                band = band,
                channelWidthMhz = channelWidthToMhz(sr.channelWidth),
                security = parseSecurityCapabilities(sr.capabilities.orEmpty()),
                isConnected = isConn,
                qualityLabel = rssiToQualityLabel(rssi)
            )
        }.toMutableList()

        // Ensure current connected network is present even if scanResults was throttled/empty
        if (connectedSummary != null && parsedNetworks.none { it.isConnected }) {
            parsedNetworks.add(
                ScannedWifiNetwork(
                    ssid = connectedSummary.ssid,
                    bssid = connectedSummary.bssid.ifBlank { "Atual" },
                    vendor = lookupVendorFromMac(connectedSummary.bssid).orEmpty(),
                    rssiDbm = connectedSummary.rssiDbm,
                    signalPercent = connectedSummary.signalPercent,
                    frequencyMhz = connectedSummary.frequencyMhz,
                    channel = connectedSummary.channel,
                    band = connectedSummary.band,
                    channelWidthMhz = 20,
                    security = "WPA2/WPA3",
                    isConnected = true,
                    qualityLabel = connectedSummary.qualityLabel
                )
            )
        }

        val sortedNetworks = parsedNetworks.sortedWith(
            compareByDescending<ScannedWifiNetwork> { it.rssiDbm }.thenByDescending { it.isConnected }
        )
        val bestSignal = sortedNetworks.firstOrNull()

        // 4. Score 2.4 GHz & 5 GHz channels
        val currentCh24 = connectedSummary?.takeIf { it.band == WifiBand.BAND_2_4_GHZ }?.channel
        val currentCh5 = connectedSummary?.takeIf { it.band == WifiBand.BAND_5_GHZ }?.channel
        val scores24 = scoreChannels24(sortedNetworks, currentCh24)
        val scores5 = scoreChannels5(sortedNetworks, currentCh5)
        val bestCh24 = scores24.firstOrNull { it.isRecommended }
        val bestCh5 = scores5.firstOrNull { it.isRecommended }

        // 5. Real LAN discovery for connected people / devices
        val (lanDevices, arpNote) = discoverConnectedLanDevices(
            telemetry = telemetry,
            isConnectedToWifi = isConnectedToWifi
        )
        val nonGatewayClients = lanDevices.count { !it.isGateway }
        val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

        val recText = buildRecommendationSummary(
            connected = connectedSummary,
            bestSignal = bestSignal,
            bestCh24 = bestCh24,
            bestCh5 = bestCh5,
            locationGranted = locationGranted,
            nearbyCount = sortedNetworks.size
        )

        WifiAnalysisReport(
            wifiEnabled = wifiEnabled,
            isConnectedToWifi = isConnectedToWifi,
            locationPermissionGranted = locationGranted,
            connectedWifi = connectedSummary,
            nearbyNetworks = sortedNetworks,
            bestSignalNetwork = bestSignal,
            channelScores24 = scores24,
            channelScores5 = scores5,
            bestChannel24 = bestCh24,
            bestChannel5 = bestCh5,
            lanDevices = lanDevices,
            estimatedPeopleCount = nonGatewayClients,
            totalActiveDevicesCount = lanDevices.size,
            channelRecommendationText = recText,
            scanTimestampLabel = "Atualizado às $ts",
            discoveryNote = arpNote
        )
    }

    private suspend fun discoverConnectedLanDevices(
        telemetry: DeviceTelemetry,
        isConnectedToWifi: Boolean
    ): Pair<List<LanConnectedDevice>, String> = coroutineScope {
        val localIp = telemetry.localIp
        val gwIp = telemetry.gatewayIp
        val discoveredMap = linkedMapOf<String, LanConnectedDevice>()

        // Always register this device
        if (localIp.isNotBlank() && localIp != "127.0.0.1") {
            discoveredMap[localIp] = LanConnectedDevice(
                ip = localIp,
                mac = "",
                vendor = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() },
                hostname = telemetry.realDeviceName.ifBlank { Build.MODEL.orEmpty() },
                deviceRoleGuess = "Você (Este Dispositivo)",
                latencyMs = 0L,
                discoverySource = "Local",
                isThisDevice = true,
                isGateway = false
            )
        }

        // Always register router gateway if present
        if (gwIp.isNotBlank() && gwIp != "0.0.0.0") {
            val gwVendor = lookupVendorFromMac(telemetry.gatewayMac) ?: ""
            discoveredMap[gwIp] = LanConnectedDevice(
                ip = gwIp,
                mac = telemetry.gatewayMac,
                vendor = gwVendor,
                hostname = telemetry.gatewayDeviceName.ifBlank { "Roteador Gateway" },
                deviceRoleGuess = "Roteador Wi-Fi (Gateway)",
                latencyMs = null,
                discoverySource = "Gateway",
                isThisDevice = false,
                isGateway = true
            )
        }

        val prefix = buildSubnetPrefix(localIp)
        if (!isConnectedToWifi || prefix == null) {
            return@coroutineScope discoveredMap.values.toList() to
                "Conecte-se ao Wi-Fi para varrer os dispositivos na rede local."
        }

        // Phase A: Sweep /24 subnet concurrently (ICMP reachability + TCP SYN/RST probe)
        val candidateIps = (1..254).map { "$prefix.$it" }.filter { it != localIp }
        candidateIps.chunked(42).forEach { batch ->
            val batchResults = batch.map { ip ->
                async(Dispatchers.IO) {
                    probeSingleLanHost(ip)
                }
            }.awaitAll()

            batchResults.filterNotNull().forEach { (ip, rttMs, method) ->
                val existing = discoveredMap[ip]
                if (existing != null) {
                    discoveredMap[ip] = existing.copy(
                        latencyMs = existing.latencyMs ?: rttMs,
                        discoverySource = if (existing.isGateway) "Gateway • $method" else method
                    )
                } else {
                    discoveredMap[ip] = LanConnectedDevice(
                        ip = ip,
                        latencyMs = rttMs,
                        discoverySource = method,
                        deviceRoleGuess = "Dispositivo / Pessoa na Rede"
                    )
                }
            }
        }

        // Phase B: Harvest OS neighbor/ARP caches (populated by the sweep!)
        val neighborEntries = readOsNeighborEntries()
        neighborEntries.forEach { entry ->
            if (entry.ip.startsWith("$prefix.")) {
                val vendor = lookupVendorFromMac(entry.mac).orEmpty()
                val current = discoveredMap[entry.ip]
                if (current != null) {
                    val role = when {
                        current.isThisDevice -> current.deviceRoleGuess
                        current.isGateway -> current.deviceRoleGuess
                        else -> guessRoleFromVendorAndHost(vendor, current.hostname)
                    }
                    discoveredMap[entry.ip] = current.copy(
                        mac = current.mac.ifBlank { entry.mac },
                        vendor = current.vendor.ifBlank { vendor },
                        deviceRoleGuess = role
                    )
                } else {
                    discoveredMap[entry.ip] = LanConnectedDevice(
                        ip = entry.ip,
                        mac = entry.mac,
                        vendor = vendor,
                        deviceRoleGuess = guessRoleFromVendorAndHost(vendor, ""),
                        discoverySource = "Tabela ARP/Vizinhos"
                    )
                }
            }
        }

        // Phase C: Fast parallel reverse-DNS hostname enrichment for discovered hosts
        val resolvedList = discoveredMap.values.map { dev ->
            async(Dispatchers.IO) {
                if (dev.hostname.isNotBlank() || dev.isThisDevice) {
                    dev
                } else {
                    val host = runCatching {
                        val addr = InetAddress.getByName(dev.ip)
                        val canon = addr.canonicalHostName
                        if (canon != dev.ip) canon else ""
                    }.getOrDefault("")
                    if (host.isNotBlank()) {
                        dev.copy(
                            hostname = host,
                            deviceRoleGuess = if (dev.isGateway) dev.deviceRoleGuess
                            else guessRoleFromVendorAndHost(dev.vendor, host)
                        )
                    } else dev
                }
            }
        }.awaitAll()

        val sorted = resolvedList.sortedWith(
            compareByDescending<LanConnectedDevice> { it.isThisDevice }
                .thenByDescending { it.isGateway }
                .thenBy { it.ip.substringAfterLast(".").toIntOrNull() ?: 999 }
        )

        val note = if (neighborEntries.isEmpty()) {
            "Varredura ativa via TCP/ICMP na sub-rede $prefix.0/24 (cache ARP restrito pelo Android)."
        } else {
            "Varredura ativa na sub-rede $prefix.0/24 + ${neighborEntries.size} registro(s) ARP/vizinhos."
        }
        sorted to note
    }

    private fun probeSingleLanHost(ip: String): Triple<String, Long, String>? {
        val start = System.nanoTime()
        // 1. Fast ICMP / OS echo check
        val reachable = runCatching {
            InetAddress.getByName(ip).isReachable(160)
        }.getOrDefault(false)
        if (reachable) {
            val ms = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            return Triple(ip, ms, "ICMP/Echo")
        }

        // 2. TCP SYN probe on common mobile/PC/IoT ports (ECONNREFUSED = active host sending RST!)
        val ports = intArrayOf(80, 443, 62078, 8008, 445)
        for (port in ports) {
            val t0 = System.nanoTime()
            try {
                Socket().use { sock ->
                    sock.connect(InetSocketAddress(ip, port), 130)
                    val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                    return Triple(ip, ms, "TCP/$port Aberta")
                }
            } catch (ce: ConnectException) {
                // Active RST packet received from host -> device is definitely online!
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                return Triple(ip, ms, "TCP RST (Ativo)")
            } catch (_: Exception) {
                // Timeout or unreachable -> try next port
            }
        }
        return null
    }

    data class NeighborEntry(val ip: String, val mac: String)

    private fun readOsNeighborEntries(): List<NeighborEntry> {
        val list = mutableListOf<NeighborEntry>()
        // Try /proc/net/arp (works cleanly on Android 7-9 / Galaxy J6)
        runCatching {
            File("/proc/net/arp").takeIf { it.canRead() }?.useLines { lines ->
                lines.drop(1).forEach { line ->
                    parseArpProcLine(line)?.let { list.add(it) }
                }
            }
        }
        // Also try `/system/bin/ip neigh` fallback
        if (list.isEmpty()) {
            runCatching {
                val proc = ProcessBuilder("/system/bin/ip", "neigh")
                    .redirectErrorStream(true)
                    .start()
                val text = BufferedReader(InputStreamReader(proc.inputStream)).use { it.readText() }
                proc.waitFor(2, TimeUnit.SECONDS)
                text.lines().forEach { line ->
                    parseIpNeighLine(line)?.let { list.add(it) }
                }
            }
        }
        return list.distinctBy { it.ip }
    }

    companion object {
        fun frequencyToBand(freqMhz: Int): WifiBand = when {
            freqMhz in 2400..2500 -> WifiBand.BAND_2_4_GHZ
            freqMhz in 4900..5900 -> WifiBand.BAND_5_GHZ
            else -> WifiBand.BAND_6_GHZ
        }

        fun frequencyToChannel(freqMhz: Int): Int = when {
            freqMhz == 2484 -> 14
            freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
            freqMhz in 5160..5885 -> (freqMhz - 5000) / 5
            freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
            else -> 0
        }

        fun channelToFrequency(channel: Int, band: WifiBand): Int = when (band) {
            WifiBand.BAND_2_4_GHZ -> if (channel == 14) 2484 else 2407 + (channel * 5)
            WifiBand.BAND_5_GHZ -> 5000 + (channel * 5)
            WifiBand.BAND_6_GHZ -> 5950 + (channel * 5)
        }

        fun rssiToPercent(rssiDbm: Int): Int {
            return when {
                rssiDbm >= -50 -> 100
                rssiDbm <= -100 -> 0
                else -> ((rssiDbm + 100) * 2).coerceIn(0, 100)
            }
        }

        fun rssiToQualityLabel(rssiDbm: Int): String = when {
            rssiDbm >= -55 -> "Excelente"
            rssiDbm >= -67 -> "Bom"
            rssiDbm >= -78 -> "Regular"
            else -> "Fraco"
        }

        fun channelWidthToMhz(widthCode: Int): Int = when (widthCode) {
            ScanResult.CHANNEL_WIDTH_40MHZ -> 40
            ScanResult.CHANNEL_WIDTH_80MHZ -> 80
            ScanResult.CHANNEL_WIDTH_160MHZ, ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 160
            else -> 20
        }

        fun wifiStandardToLabel(standard: Int): String = when (standard) {
            ScanResult.WIFI_STANDARD_11AX -> "Wi-Fi 6 (802.11ax)"
            ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (802.11ac)"
            ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (802.11n)"
            ScanResult.WIFI_STANDARD_LEGACY -> "Wi-Fi Legacy (a/b/g)"
            else -> "Wi-Fi Padrão"
        }

        fun parseSecurityCapabilities(cap: String): String = when {
            cap.contains("SAE", true) || cap.contains("WPA3", true) -> "WPA3"
            cap.contains("WPA2", true) -> "WPA2"
            cap.contains("WPA", true) -> "WPA"
            cap.contains("WEP", true) -> "WEP (Fraco)"
            else -> "Aberta"
        }

        fun buildSubnetPrefix(ip: String): String? {
            val parts = ip.trim().split(".")
            if (parts.size != 4 || ip == "127.0.0.1" || ip == "0.0.0.0") return null
            val first = parts[0].toIntOrNull() ?: return null
            val second = parts[1].toIntOrNull() ?: return null
            val isPrivate = first == 10 || (first == 192 && second == 168) || (first == 172 && second in 16..31)
            if (!isPrivate) return null
            return "${parts[0]}.${parts[1]}.${parts[2]}"
        }

        fun parseArpProcLine(line: String): NeighborEntry? {
            val cols = line.trim().split(Regex("\\s+"))
            if (cols.size < 4) return null
            val ip = cols[0]
            val mac = cols[3].uppercase()
            if (!ip.contains(".") || mac == "00:00:00:00:00:00" || !mac.contains(":")) return null
            return NeighborEntry(ip, mac)
        }

        fun parseIpNeighLine(line: String): NeighborEntry? {
            val cols = line.trim().split(Regex("\\s+"))
            val ip = cols.firstOrNull()?.takeIf { it.contains(".") } ?: return null
            val lladdrIdx = cols.indexOf("lladdr")
            val mac = if (lladdrIdx >= 0 && lladdrIdx + 1 < cols.size) cols[lladdrIdx + 1].uppercase() else ""
            if (mac.isBlank() || !mac.contains(":") || mac == "00:00:00:00:00:00") return null
            return NeighborEntry(ip, mac)
        }

        fun scoreChannels24(
            networks: List<ScannedWifiNetwork>,
            currentChannel24: Int?
        ): List<WifiChannelScore> {
            val nets24 = networks.filter { it.band == WifiBand.BAND_2_4_GHZ && it.channel in 1..13 }
            val raw = (1..13).map { ch ->
                val direct = nets24.filter { it.channel == ch }
                var interference = 0
                nets24.forEach { n ->
                    val dist = abs(n.channel - ch)
                    val strength = (100 + n.rssiDbm).coerceIn(10, 80)
                    when (dist) {
                        0 -> interference += strength * 2
                        1 -> interference += (strength * 3) / 2
                        2 -> interference += strength
                        3 -> interference += strength / 2
                    }
                }
                WifiChannelScore(
                    channel = ch,
                    frequencyMhz = channelToFrequency(ch, WifiBand.BAND_2_4_GHZ),
                    band = WifiBand.BAND_2_4_GHZ,
                    directNetworkCount = direct.size,
                    interferenceScore = interference,
                    strongestRssiDbm = direct.maxOfOrNull { it.rssiDbm },
                    isCurrentChannel = currentChannel24 == ch
                )
            }

            // Pick best recommended 2.4 GHz channel (prefer standard non-overlapping 1, 6, 11 on low interference)
            val best = raw.minWithOrNull(
                compareBy<WifiChannelScore> { it.interferenceScore }
                    .thenByDescending { it.channel in setOf(1, 6, 11) }
                    .thenByDescending { it.isCurrentChannel }
                    .thenBy { it.channel }
            )
            return raw.map { it.copy(isRecommended = best?.channel == it.channel) }
        }

        fun scoreChannels5(
            networks: List<ScannedWifiNetwork>,
            currentChannel5: Int?
        ): List<WifiChannelScore> {
            val nets5 = networks.filter { it.band == WifiBand.BAND_5_GHZ }
            val baseChannels = linkedSetOf(36, 40, 44, 48, 149, 153, 157, 161, 165)
            nets5.forEach { if (it.channel > 0) baseChannels.add(it.channel) }
            currentChannel5?.let { if (it > 0) baseChannels.add(it) }

            val raw = baseChannels.sorted().map { ch ->
                val direct = nets5.filter { it.channel == ch }
                val interference = direct.sumOf { (100 + it.rssiDbm).coerceIn(10, 80) * 2 }
                WifiChannelScore(
                    channel = ch,
                    frequencyMhz = channelToFrequency(ch, WifiBand.BAND_5_GHZ),
                    band = WifiBand.BAND_5_GHZ,
                    directNetworkCount = direct.size,
                    interferenceScore = interference,
                    strongestRssiDbm = direct.maxOfOrNull { it.rssiDbm },
                    isCurrentChannel = currentChannel5 == ch
                )
            }

            val nonDfs = setOf(36, 40, 44, 48, 149, 153, 157, 161, 165)
            val best = raw.minWithOrNull(
                compareBy<WifiChannelScore> { it.interferenceScore }
                    .thenByDescending { it.channel in nonDfs }
                    .thenByDescending { it.isCurrentChannel }
                    .thenBy { it.channel }
            )
            return raw.map { it.copy(isRecommended = best?.channel == it.channel) }
        }

        fun buildRecommendationSummary(
            connected: ConnectedWifiSummary?,
            bestSignal: ScannedWifiNetwork?,
            bestCh24: WifiChannelScore?,
            bestCh5: WifiChannelScore?,
            locationGranted: Boolean,
            nearbyCount: Int
        ): String {
            if (!locationGranted) {
                return "Conceda permissão de localização para ler todas as redes próximas e recomendar o melhor canal."
            }
            val parts = mutableListOf<String>()
            bestSignal?.let {
                parts.add("Melhor sinal: '${it.ssid}' (${it.rssiDbm} dBm • Canal ${it.channel}).")
            }
            if (connected != null) {
                val targetBest = if (connected.band == WifiBand.BAND_5_GHZ) bestCh5 else bestCh24
                if (targetBest != null) {
                    if (targetBest.channel == connected.channel) {
                        parts.add("Seu Wi-Fi já está no melhor canal (${connected.channel} • ${connected.band.label}).")
                    } else {
                        parts.add("Recomendado mudar seu roteador do Canal ${connected.channel} para o Canal ${targetBest.channel} (${connected.band.label}) para menos interferência.")
                    }
                }
            } else if (bestCh24 != null) {
                parts.add("Canal 2.4 GHz mais livre: Canal ${bestCh24.channel} (entre $nearbyCount redes detectadas).")
            }
            return parts.joinToString(" ").ifBlank { "Varredura concluída." }
        }

        fun lookupVendorFromMac(mac: String): String? {
            val prefix = mac.uppercase().replace("-", ":").take(8)
            return when (prefix) {
                "50:C7:BF", "C0:25:E9", "B0:BE:76", "98:DA:C4", "EC:08:6B", "18:D6:C7", "F4:F2:6D", "70:4F:57" -> "TP-Link"
                "00:1A:3F", "64:6E:6C", "78:32:1B", "38:22:D6", "B8:EC:A3", "C4:71:54" -> "Intelbras"
                "00:E0:FC", "28:6E:D4", "48:46:FB", "54:89:98", "70:72:3C", "E4:68:A3", "F8:98:B9" -> "Huawei"
                "20:89:86", "34:E0:CF", "4C:09:B4", "74:B5:7E", "9C:D2:4B", "D4:72:26" -> "ZTE"
                "00:0A:C2", "30:7B:AC", "74:9D:79", "C8:50:CE" -> "FiberHome"
                "4C:5E:0C", "64:D1:54", "CC:2D:E0", "D4:CA:6D", "E4:8D:8C" -> "MikroTik"
                "04:18:D6", "18:E8:29", "24:A4:3C", "78:8A:20", "F0:9F:C2" -> "Ubiquiti"
                "00:1B:11", "1C:7E:E5", "90:94:E4", "C8:BE:19" -> "D-Link"
                "18:35:D1", "34:8A:AE", "7C:B7:33", "A0:1B:29", "E8:F1:B0" -> "Sagemcom"
                "00:1D:CE", "20:0C:C8", "58:23:8C", "C4:EA:1D" -> "Technicolor"
                "00:16:6C", "3C:A1:0D", "8C:77:12", "D0:66:7B", "F4:09:D8" -> "Samsung"
                "00:1C:B3", "28:CF:E9", "3C:07:54", "7C:D1:C3", "A4:5E:60", "F0:B4:79" -> "Apple"
                "64:B4:73", "78:11:DC", "98:FA:E3", "F8:A4:5F" -> "Xiaomi"
                "AC:37:43", "60:BE:B5", "E8:91:20" -> "Motorola"
                "00:1E:75", "10:F9:6F", "C4:9A:02" -> "LG"
                else -> null
            }
        }

        fun guessRoleFromVendorAndHost(vendor: String, host: String): String {
            val combined = "$vendor $host".lowercase()
            return when {
                combined.contains("samsung") || combined.contains("galaxy") ||
                    combined.contains("iphone") || combined.contains("apple") ||
                    combined.contains("xiaomi") || combined.contains("redmi") ||
                    combined.contains("motorola") || combined.contains("moto") -> "Celular / Dispositivo Pessoal"
                combined.contains("lg") || combined.contains("bravia") ||
                    combined.contains("chromecast") || combined.contains("tv") ||
                    combined.contains("roku") -> "Smart TV / Mídia"
                combined.contains("tp-link") || combined.contains("intelbras") ||
                    combined.contains("huawei") || combined.contains("mikrotik") ||
                    combined.contains("ubiquiti") -> "Equipamento de Rede / AP"
                combined.contains("desktop") || combined.contains("laptop") ||
                    combined.contains("pc") || combined.contains("macbook") -> "Computador / Notebook"
                else -> "Pessoa / Dispositivo na Rede"
            }
        }
    }
}
