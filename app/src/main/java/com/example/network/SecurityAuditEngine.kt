package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.example.model.AttackDirection
import com.example.model.DeviceTelemetry
import com.example.model.DnsInspection
import com.example.model.InfraHealthStatus
import com.example.model.InfraLayerAssessment
import com.example.model.InfrastructureLayer
import com.example.model.PortExposureResult
import com.example.model.SecurityAuditReport
import com.example.model.SecurityFinding
import com.example.model.SecuritySeverity
import com.example.model.TraceHop
import com.example.model.TransportInspection
import com.example.model.isPrivateIpv4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.math.abs

class SecurityAuditEngine(private val context: Context) {

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    data class ArpCheckResult(
        val readable: Boolean,
        val entryCount: Int,
        val duplicateMacDetected: Boolean,
        val duplicateDetails: String,
        val summary: String
    )

    data class OutboundSocketCheckResult(
        val readable: Boolean,
        val totalEstablished: Int,
        val synSentCount: Int,
        val suspiciousRemotePorts: List<Pair<String, Int>>,
        val summary: String
    )

    data class TlsHeaderCheckResult(
        val tlsVersion: String?,
        val cipherSuite: String?,
        val daysUntilExpiry: Long?,
        val presentHeaders: List<String>,
        val missingHeaders: List<String>,
        val httpStatusCode: Int? = null,
        val serverBanner: String = "",
        val hostnameVerified: Boolean? = null
    )

    suspend fun runSecurityAudit(
        targetInput: String,
        telemetry: DeviceTelemetry,
        dns: DnsInspection?,
        hops: List<TraceHop>,
        transport: TransportInspection?
    ): SecurityAuditReport = withContext(Dispatchers.IO) {
        val targetHost = dns?.host?.takeIf { it.isNotBlank() }
            ?: targetInput.trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore("/")
                .substringBefore(":")
                .ifBlank { "localhost" }

        val targetIp = dns?.primaryIp?.takeIf { it.isNotBlank() }
            ?: hops.lastOrNull { it.isDestination }?.ip?.takeIf { it.isNotBlank() }
            ?: targetHost

        val activePort = transport?.port ?: dns?.port ?: 443
        val isDomainHost = dns != null && !dns.isRawIpInput && dns.host.isNotBlank()

        // Run independent network/OS probes in parallel
        val bundle = coroutineScope {
            val arpDeferred = async { inspectArpTable() }
            val sockDeferred = async { inspectLocalTcpSockets() }
            val linkDeferred = async { inspectLinkSecurity() }
            val dohDeferred = async {
                if (isDomainHost) queryMultiResolverDoH(dns!!.host) else emptyList()
            }
            val tlsDeferred = async {
                inspectTlsCertAndHttpHeaders(targetHost, targetIp, activePort, dns?.scheme ?: "https", transport)
            }
            val targetPortsDeferred = async { scanCommonServicePorts(targetIp) }
            val routerPortsDeferred = async {
                val gw = telemetry.gatewayIp
                if (gw.isNotBlank() && isPrivateIpv4(gw)) scanRouterAdminPorts(gw) else emptyList()
            }
            val burstDeferred = async { measureLiveTrafficBurst(targetIp, activePort) }
            val gwBurstDeferred = async {
                val gw = telemetry.gatewayIp
                if (gw.isNotBlank() && isPrivateIpv4(gw)) measureGatewayBurst(gw) else TrafficBurstStats(emptyList(), 0, 0.0)
            }

            AuditBundle(
                arp = arpDeferred.await(),
                sockets = sockDeferred.await(),
                link = linkDeferred.await(),
                dohIps = dohDeferred.await(),
                tlsHeaders = tlsDeferred.await(),
                ports = targetPortsDeferred.await(),
                routerPorts = routerPortsDeferred.await(),
                burst = burstDeferred.await(),
                gwBurst = gwBurstDeferred.await()
            )
        }

        val dnsMatchesDoH = evaluateDnsIntegrityWithCdnTolerance(dns, bundle.dohIps)

        evaluateAuditReport(
            targetHost = targetHost,
            targetIp = targetIp,
            telemetry = telemetry,
            dns = dns,
            hops = hops,
            transport = transport,
            arpCheck = bundle.arp,
            socketCheck = bundle.sockets,
            privateDnsActive = bundle.link.privateDnsActive,
            privateDnsServer = bundle.link.privateDnsServer,
            vpnOrProxyDetected = bundle.link.vpnOrProxyDetected,
            vpnOrProxyNote = bundle.link.vpnOrProxyNote,
            dnsMatchesDoH = dnsMatchesDoH,
            dohResolvedIps = bundle.dohIps,
            tlsHeaders = bundle.tlsHeaders,
            portExposures = bundle.ports,
            routerPortExposures = bundle.routerPorts,
            liveSamplesMs = bundle.burst.samplesMs,
            packetLossPercent = bundle.burst.packetLossPercent,
            jitterMs = bundle.burst.jitterMs,
            gatewaySamplesMs = bundle.gwBurst.samplesMs,
            gatewayLossPercent = bundle.gwBurst.packetLossPercent
        )
    }

    private data class AuditBundle(
        val arp: ArpCheckResult,
        val sockets: OutboundSocketCheckResult,
        val link: LinkSecurityStatus,
        val dohIps: List<String>,
        val tlsHeaders: TlsHeaderCheckResult,
        val ports: List<PortExposureResult>,
        val routerPorts: List<PortExposureResult>,
        val burst: TrafficBurstStats,
        val gwBurst: TrafficBurstStats
    )

    private data class LinkSecurityStatus(
        val privateDnsActive: Boolean,
        val privateDnsServer: String,
        val vpnOrProxyDetected: Boolean,
        val vpnOrProxyNote: String
    )

    private data class TrafficBurstStats(
        val samplesMs: List<Double>,
        val packetLossPercent: Int,
        val jitterMs: Double
    )

    private fun inspectLinkSecurity(): LinkSecurityStatus {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNet = cm?.activeNetwork
        val caps = activeNet?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
        val linkProps = activeNet?.let { runCatching { cm.getLinkProperties(it) }.getOrNull() }

        val privateDnsActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && linkProps != null) {
            runCatching { linkProps.isPrivateDnsActive }.getOrDefault(false)
        } else false

        val privateDnsServer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && linkProps != null) {
            runCatching { linkProps.privateDnsServerName.orEmpty() }.getOrDefault("")
        } else ""

        val isVpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val proxy = linkProps?.httpProxy
        val hasProxy = proxy != null && !proxy.host.isNullOrBlank()
        val vpnNote = buildList {
            if (isVpn) add("Túnel VPN ativo no dispositivo")
            if (hasProxy) add("Proxy HTTP ativo: ${proxy?.host}:${proxy?.port}")
        }.joinToString(" • ")

        return LinkSecurityStatus(
            privateDnsActive = privateDnsActive,
            privateDnsServer = privateDnsServer,
            vpnOrProxyDetected = isVpn || hasProxy,
            vpnOrProxyNote = vpnNote
        )
    }

    private fun inspectArpTable(): ArpCheckResult {
        return try {
            val macToIps = linkedMapOf<String, MutableList<String>>()
            var readable = false
            var total = 0

            val file = File("/proc/net/arp")
            if (file.canRead()) {
                readable = true
                file.useLines { lines ->
                    lines.drop(1).forEach { line ->
                        val cols = line.trim().split(Regex("\\s+"))
                        if (cols.size >= 4) {
                            val ip = cols[0]
                            val flags = cols[2]
                            val mac = cols[3].uppercase()
                            // Ignore incomplete (0x0) or zeroed ARP entries to eliminate false positives
                            if (flags != "0x0" && mac != "00:00:00:00:00:00" && mac.contains(":")) {
                                total++
                                macToIps.getOrPut(mac) { mutableListOf() }.add(ip)
                            }
                        }
                    }
                }
            } else {
                // Fallback to `ip neigh` on modern Android
                runCatching {
                    val proc = ProcessBuilder("/system/bin/ip", "neigh")
                        .redirectErrorStream(true)
                        .start()
                    val text = BufferedReader(InputStreamReader(proc.inputStream)).use { it.readText() }
                    proc.waitFor(2, TimeUnit.SECONDS)
                    val lines = text.lines().filter { it.isNotBlank() }
                    if (lines.any { it.contains("lladdr") }) {
                        readable = true
                        lines.forEach { line ->
                            if (!line.contains("FAILED", true) && !line.contains("INCOMPLETE", true)) {
                                val cols = line.trim().split(Regex("\\s+"))
                                val ip = cols.firstOrNull()?.takeIf { it.contains(".") }
                                val idx = cols.indexOf("lladdr")
                                val mac = if (idx >= 0 && idx + 1 < cols.size) cols[idx + 1].uppercase() else ""
                                if (ip != null && mac.contains(":") && mac != "00:00:00:00:00:00") {
                                    total++
                                    macToIps.getOrPut(mac) { mutableListOf() }.add(ip)
                                }
                            }
                        }
                    }
                }
            }

            if (!readable) {
                return ArpCheckResult(
                    readable = false,
                    entryCount = 0,
                    duplicateMacDetected = false,
                    duplicateDetails = "",
                    summary = "Tabela ARP protegida pela sandbox Android (API ${Build.VERSION.SDK_INT})"
                )
            }

            val duplicates = macToIps.filterValues { ips ->
                ips.distinct().filter { isPrivateIpv4(it) }.size > 1
            }
            val dupText = duplicates.entries.joinToString("; ") { (mac, ips) ->
                "MAC $mac em ${ips.distinct().joinToString(", ")}"
            }
            ArpCheckResult(
                readable = true,
                entryCount = total,
                duplicateMacDetected = duplicates.isNotEmpty(),
                duplicateDetails = dupText,
                summary = if (duplicates.isNotEmpty()) {
                    "ALERTA ARP: $dupText"
                } else {
                    "$total nós válidos na tabela ARP LAN (sem conflito de MAC)"
                }
            )
        } catch (_: Exception) {
            ArpCheckResult(
                readable = false,
                entryCount = 0,
                duplicateMacDetected = false,
                duplicateDetails = "",
                summary = "Tabela ARP indisponível neste dispositivo"
            )
        }
    }

    private fun inspectLocalTcpSockets(): OutboundSocketCheckResult {
        return try {
            val files = listOf(File("/proc/net/tcp"), File("/proc/net/tcp6"))
            var anyReadable = false
            var established = 0
            var synSent = 0
            val suspicious = mutableListOf<Pair<String, Int>>()
            val riskyOutboundPorts = setOf(21, 23, 445, 3389, 4444, 6667, 31337)

            for (file in files) {
                if (!file.canRead()) continue
                anyReadable = true
                file.useLines { lines ->
                    lines.drop(1).forEach { line ->
                        val cols = line.trim().split(Regex("\\s+"))
                        if (cols.size >= 4) {
                            val remoteHex = cols[2]
                            val stateHex = cols[3].uppercase()
                            val portHex = remoteHex.substringAfter(":", "")
                            val remotePort = portHex.toIntOrNull(16) ?: 0
                            val remoteIp = decodeProcHexIp(remoteHex.substringBefore(":"))
                            if (remotePort > 0 && !remoteIp.startsWith("127.") && remoteIp != "0.0.0.0" && remoteIp != "::") {
                                when (stateHex) {
                                    "01" -> {
                                        established++
                                        if (remotePort in riskyOutboundPorts) {
                                            suspicious.add(remoteIp to remotePort)
                                        }
                                    }
                                    "02" -> {
                                        synSent++
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!anyReadable) {
                return OutboundSocketCheckResult(
                    readable = false,
                    totalEstablished = 0,
                    synSentCount = 0,
                    suspiciousRemotePorts = emptyList(),
                    summary = "Sockets /proc/net/tcp isolados pela sandbox Android (API ${Build.VERSION.SDK_INT})"
                )
            }

            OutboundSocketCheckResult(
                readable = true,
                totalEstablished = established,
                synSentCount = synSent,
                suspiciousRemotePorts = suspicious.distinct(),
                summary = "$established conexões ativas • $synSent em SYN_SENT" +
                    if (suspicious.isNotEmpty()) " • ${suspicious.size} em porta crítica" else ""
            )
        } catch (_: Exception) {
            OutboundSocketCheckResult(
                readable = false,
                totalEstablished = 0,
                synSentCount = 0,
                suspiciousRemotePorts = emptyList(),
                summary = "Inspeção de sockets restrita pelo sistema"
            )
        }
    }

    private fun decodeProcHexIp(hex: String): String {
        return try {
            if (hex.length == 8) {
                val b1 = hex.substring(6, 8).toInt(16)
                val b2 = hex.substring(4, 6).toInt(16)
                val b3 = hex.substring(2, 4).toInt(16)
                val b4 = hex.substring(0, 2).toInt(16)
                "$b1.$b2.$b3.$b4"
            } else {
                hex
            }
        } catch (_: Exception) {
            hex
        }
    }

    private suspend fun queryMultiResolverDoH(host: String): List<String> = coroutineScope {
        val urls = listOf(
            "https://dns.google/resolve?name=$host&type=A",
            "https://cloudflare-dns.com/dns-query?name=$host&type=A"
        )
        urls.map { url ->
            async(Dispatchers.IO) { fetchDohA(url) }
        }.awaitAll().flatten().distinct()
    }

    private fun fetchDohA(url: String): List<String> {
        return try {
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/dns-json")
                .header("User-Agent", "RotaNet3D-SecurityAudit/1.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                val json = JSONObject(body)
                val answers = json.optJSONArray("Answer") ?: return emptyList()
                val ips = mutableListOf<String>()
                for (i in 0 until answers.length()) {
                    val obj = answers.optJSONObject(i) ?: continue
                    if (obj.optInt("type", 0) == 1) {
                        val ip = obj.optString("data", "").trim()
                        if (ip.isNotBlank()) ips.add(ip)
                    }
                }
                ips.distinct()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun evaluateDnsIntegrityWithCdnTolerance(
        dns: DnsInspection?,
        dohIps: List<String>
    ): Boolean? {
        if (dns == null || dns.isRawIpInput || dohIps.isEmpty() || dns.resolvedIps.isEmpty()) {
            return null
        }
        // Definite hijack: system DNS resolved public domain to a private/local IP
        val systemReturnedPrivate = dns.resolvedIps.any { isPrivateIpv4(it) } && dohIps.none { isPrivateIpv4(it) }
        if (systemReturnedPrivate) return false

        val exactOverlap = dns.resolvedIps.any { it in dohIps }
        if (exactOverlap) return true

        val slash16Overlap = dns.resolvedIps.any { sysIp ->
            val sysPrefix = sysIp.split(".").take(2).joinToString(".")
            dohIps.any { dohIp -> dohIp.split(".").take(2).joinToString(".") == sysPrefix }
        }
        if (slash16Overlap) return true

        // CDN Anycast tolerance: verify if PTR / reverse DNS shares root provider domain
        val sysPtrDomain = resolveRootPtrDomain(dns.resolvedIps.first())
        val dohPtrDomain = resolveRootPtrDomain(dohIps.first())
        if (sysPtrDomain != null && dohPtrDomain != null && sysPtrDomain == dohPtrDomain) {
            return true
        }

        // Same /8 major provider block (e.g., 142.250.x vs 142.251.x or 172.217.x)
        val sysOctet1 = dns.resolvedIps.first().substringBefore(".")
        val dohMatchesOctet1 = dohIps.any { it.substringBefore(".") == sysOctet1 }
        if (dohMatchesOctet1 && sysPtrDomain != null) return true

        return false
    }

    private fun resolveRootPtrDomain(ip: String): String? {
        return runCatching {
            val canon = InetAddress.getByName(ip).canonicalHostName.lowercase()
            if (canon == ip) return null
            val parts = canon.split(".")
            if (parts.size >= 2) parts.takeLast(2).joinToString(".") else canon
        }.getOrNull()
    }

    private fun inspectTlsCertAndHttpHeaders(
        host: String,
        ip: String,
        port: Int,
        scheme: String,
        existingTransport: TransportInspection?
    ): TlsHeaderCheckResult {
        var tlsVer = existingTransport?.tlsVersion
        var cipher = existingTransport?.cipherSuite
        var daysUntilExpiry: Long? = null
        var hostnameVerified: Boolean? = null

        val isDomain = !host.all { it.isDigit() || it == '.' || it == ':' }
        if (port == 443 || scheme == "https") {
            runCatching {
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                (factory.createSocket() as SSLSocket).use { ssl ->
                    val params = ssl.sslParameters
                    if (isDomain) {
                        params.serverNames = listOf(SNIHostName(host))
                    }
                    ssl.sslParameters = params
                    ssl.connect(InetSocketAddress(ip, 443), 2500)
                    ssl.startHandshake()
                    tlsVer = ssl.session.protocol
                    cipher = ssl.session.cipherSuite
                    if (isDomain) {
                        hostnameVerified = HttpsURLConnection.getDefaultHostnameVerifier().verify(host, ssl.session)
                    }
                    val x509 = ssl.session.peerCertificates.firstOrNull() as? X509Certificate
                    if (x509 != null) {
                        val diffMs = x509.notAfter.time - System.currentTimeMillis()
                        daysUntilExpiry = diffMs / (1000L * 60L * 60L * 24L)
                    }
                }
            }
        }

        val present = mutableListOf<String>()
        val missing = mutableListOf<String>()
        var liveHttpStatus: Int? = existingTransport?.httpStatusCode
        var serverBanner = existingTransport?.serverHeader.orEmpty()
        if (port == 80 || port == 443) {
            val proto = if (port == 443 || tlsVer != null) "https" else "http"
            runCatching {
                val req = Request.Builder()
                    .url("$proto://$host")
                    .head()
                    .header("User-Agent", "RotaNet3D-SecurityAudit/1.0")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    liveHttpStatus = resp.code
                    val srv = resp.header("Server").orEmpty().trim()
                    val powered = resp.header("X-Powered-By").orEmpty().trim()
                    serverBanner = listOfNotNull(
                        srv.takeIf { it.isNotBlank() },
                        powered.takeIf { it.isNotBlank() }?.let { "X-Powered-By: $it" }
                    ).joinToString(" • ")

                    val expected = listOf(
                        "Strict-Transport-Security" to "HSTS",
                        "Content-Security-Policy" to "CSP",
                        "X-Frame-Options" to "X-Frame-Options",
                        "X-Content-Type-Options" to "X-Content-Type",
                        "Referrer-Policy" to "Referrer-Policy"
                    )
                    expected.forEach { (hdr, label) ->
                        if (!resp.header(hdr).isNullOrBlank()) {
                            present.add(label)
                        } else {
                            missing.add(label)
                        }
                    }
                }
            }
        }

        return TlsHeaderCheckResult(
            tlsVersion = tlsVer,
            cipherSuite = cipher,
            daysUntilExpiry = daysUntilExpiry,
            presentHeaders = present,
            missingHeaders = missing,
            httpStatusCode = liveHttpStatus,
            serverBanner = serverBanner,
            hostnameVerified = hostnameVerified
        )
    }

    private suspend fun scanCommonServicePorts(ip: String): List<PortExposureResult> {
        val candidates = listOf(
            PortSpec(21, "FTP", true, "Transferência sem criptografia (risco de sniffing)"),
            PortSpec(22, "SSH", false, "Acesso remoto administrativo (proteger contra brute-force)"),
            PortSpec(23, "Telnet", true, "Terminal em texto claro (crítico para captura de senhas)"),
            PortSpec(80, "HTTP", false, "Web sem TLS (requer redirecionamento HTTPS)"),
            PortSpec(443, "HTTPS", false, "Web criptografada TLS"),
            PortSpec(445, "SMB", true, "Compartilhamento Windows exposto (vetor de ransomware)"),
            PortSpec(3389, "RDP", true, "Área de Trabalho Remota exposta (alvo de invasão)"),
            PortSpec(8080, "HTTP-Alt", false, "Painel/API alternativa sem TLS padrão")
        )
        return scanPortSpecs(ip, candidates, timeoutMs = 600)
    }

    private suspend fun scanRouterAdminPorts(gatewayIp: String): List<PortExposureResult> {
        val routerCandidates = listOf(
            PortSpec(21, "FTP-LAN", true, "FTP aberto no roteador Wi-Fi"),
            PortSpec(23, "Telnet-LAN", true, "Administração Telnet sem senha criptografada no roteador"),
            PortSpec(53, "DNS-LAN", false, "Resolvedor DNS local ativo"),
            PortSpec(80, "Painel HTTP", false, "Interface web do roteador"),
            PortSpec(443, "Painel HTTPS", false, "Interface web segura do roteador"),
            PortSpec(8080, "Admin-Alt", false, "Porta administrativa alternativa")
        )
        return scanPortSpecs(gatewayIp, routerCandidates, timeoutMs = 350)
    }

    private suspend fun scanPortSpecs(
        ip: String,
        specs: List<PortSpec>,
        timeoutMs: Int
    ): List<PortExposureResult> = coroutineScope {
        specs.map { spec ->
            async(Dispatchers.IO) {
                var open = false
                var latency: Long? = null
                runCatching {
                    val start = System.nanoTime()
                    Socket().use { sock ->
                        sock.connect(InetSocketAddress(ip, spec.port), timeoutMs)
                    }
                    open = true
                    latency = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
                }
                PortExposureResult(
                    port = spec.port,
                    serviceName = spec.name,
                    isOpen = open,
                    latencyMs = latency,
                    isHighRisk = open && spec.highRisk,
                    riskNote = if (open) spec.note else "Porta fechada / filtrada"
                )
            }
        }.awaitAll()
    }

    private data class PortSpec(val port: Int, val name: String, val highRisk: Boolean, val note: String)

    private suspend fun measureGatewayBurst(gatewayIp: String): TrafficBurstStats {
        val samples = mutableListOf<Double>()
        var lost = 0
        repeat(3) { idx ->
            val rtt = probeSinglePingOrTcp(gatewayIp, preferTcpFirst = false, port = 80, timeoutMs = 600)
            if (rtt != null) samples.add(rtt) else lost++
            if (idx < 2) delay(110L)
        }
        val lossPct = (lost * 100) / 3
        val jitter = if (samples.size >= 2) samples.zipWithNext { a, b -> abs(b - a) }.average() else 0.0
        return TrafficBurstStats(samples, lossPct, jitter)
    }

    private suspend fun measureLiveTrafficBurst(ip: String, port: Int): TrafficBurstStats {
        val preferTcp = port in setOf(80, 443, 8080, 8443)
        val samples = mutableListOf<Double>()
        var lost = 0
        repeat(6) { idx ->
            val rtt = probeSinglePingOrTcp(ip, preferTcpFirst = preferTcp, port = port, timeoutMs = 1100)
            if (rtt != null) {
                samples.add(rtt)
            } else {
                lost++
            }
            if (idx < 5) delay(120L)
        }
        val lossPct = (lost * 100) / 6
        val jitter = if (samples.size >= 2) {
            samples.zipWithNext { a, b -> abs(b - a) }.average()
        } else 0.0

        return TrafficBurstStats(
            samplesMs = samples,
            packetLossPercent = lossPct,
            jitterMs = jitter
        )
    }

    private fun probeSinglePingOrTcp(
        ip: String,
        preferTcpFirst: Boolean,
        port: Int,
        timeoutMs: Int
    ): Double? {
        if (preferTcpFirst) {
            measureTcpMs(ip, if (port > 0) port else 443, timeoutMs)?.let { return it }
            measureIcmpMs(ip)?.let { return it }
            return null
        }
        measureIcmpMs(ip)?.let { return it }
        return measureTcpMs(ip, if (port > 0) port else 443, timeoutMs)
    }

    private fun measureIcmpMs(ip: String): Double? {
        return try {
            val process = ProcessBuilder("ping", "-c", "1", "-W", "1", ip)
                .redirectErrorStream(true)
                .start()
            val out = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            process.waitFor(1200, TimeUnit.MILLISECONDS)
            Regex("time=([0-9.]+)\\s*ms", RegexOption.IGNORE_CASE)
                .find(out)?.groupValues?.get(1)?.toDoubleOrNull()
        } catch (_: Exception) {
            null
        }
    }

    private fun measureTcpMs(ip: String, port: Int, timeoutMs: Int): Double? {
        return try {
            val start = System.nanoTime()
            Socket().use { sock ->
                sock.connect(InetSocketAddress(ip, port), timeoutMs)
            }
            (System.nanoTime() - start) / 1_000_000.0
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        fun evaluateAuditReport(
            targetHost: String,
            targetIp: String,
            telemetry: DeviceTelemetry,
            dns: DnsInspection?,
            hops: List<TraceHop>,
            transport: TransportInspection?,
            arpCheck: ArpCheckResult,
            socketCheck: OutboundSocketCheckResult,
            privateDnsActive: Boolean,
            privateDnsServer: String,
            vpnOrProxyDetected: Boolean,
            vpnOrProxyNote: String,
            dnsMatchesDoH: Boolean?,
            dohResolvedIps: List<String>,
            tlsHeaders: TlsHeaderCheckResult,
            portExposures: List<PortExposureResult>,
            liveSamplesMs: List<Double>,
            packetLossPercent: Int,
            jitterMs: Double,
            deviceApiLevel: Int = Build.VERSION.SDK_INT,
            routerPortExposures: List<PortExposureResult> = emptyList(),
            gatewaySamplesMs: List<Double> = emptyList(),
            gatewayLossPercent: Int = 0
        ): SecurityAuditReport {
            val findings = mutableListOf<SecurityFinding>()

            val deviceLabel = telemetry.realDeviceName.ifBlank { "Dispositivo Local" }
            val routerLabel = telemetry.gatewayDeviceName.ifBlank { "Roteador Gateway Local" }
            val destLabel = "$targetHost ($targetIp)"
            val originHopIndex = hops.indexOfFirst { it.isOrigin }.takeIf { it >= 0 }
            val routerHopIndex = hops.indexOfFirst { !it.isOrigin && !it.isDestination && isPrivateIpv4(it.ip) }.takeIf { it >= 0 }
            val destHopIndex = hops.indexOfLast { it.isDestination }.takeIf { it >= 0 }

            // Track verification precision (how many real probes executed & returned conclusive telemetry)
            var checksExecuted = 4 // link, burst, target ports, tls/http
            var checksVerified = 2 // link & target ports always execute
            if (arpCheck.readable) { checksExecuted++; checksVerified++ } else { checksExecuted++ }
            if (socketCheck.readable) { checksExecuted++; checksVerified++ } else { checksExecuted++ }
            if (dnsMatchesDoH != null) { checksExecuted++; checksVerified++ }
            if (liveSamplesMs.isNotEmpty() || packetLossPercent > 0) checksVerified++
            if (tlsHeaders.tlsVersion != null || tlsHeaders.httpStatusCode != null) checksVerified++
            if (routerPortExposures.isNotEmpty()) { checksExecuted++; checksVerified++ }

            // 1. Real-time ARP Spoofing / LAN MitM
            if (arpCheck.duplicateMacDetected) {
                findings += SecurityFinding(
                    id = "arp_spoof",
                    title = "Possível ARP Spoofing / Man-in-the-Middle na LAN",
                    attackType = "ARP Cache Poisoning (Interceptação na Rede Local)",
                    direction = AttackDirection.INBOUND_SUFFERED,
                    severity = SecuritySeverity.CRITICAL,
                    affectedLayer = InfrastructureLayer.LOCAL_ROUTER,
                    targetDevice = routerLabel,
                    evidence = arpCheck.duplicateDetails,
                    canBreakInfrastructure = true,
                    breakageImpactSummary = "SIM — Um atacante na LAN pode duplicar o MAC do gateway, derrubar o roteamento Wi-Fi local e interceptar pacotes de todos os usuários.",
                    mitigation = "Ative Dynamic ARP Inspection (DAI) e isolamento de clientes AP no roteador Wi-Fi.",
                    occurrenceLocation = "Enlace LAN / Tabela ARP entre ${telemetry.localIp} e Gateway ${telemetry.gatewayIp.ifBlank { "local" }}",
                    maliciousRequestVector = "Pacotes ARP Reply gratuitos forjados anunciando o IP do roteador com o MAC de outro dispositivo.",
                    serviceStopMechanism = "Desvia ou descarta pacotes da sub-rede local, travando o acesso à internet de toda a rede Wi-Fi.",
                    relatedHopIndex = routerHopIndex,
                    confidencePercent = 96,
                    verificationMethod = "Tabela ARP / Vizinhos do Kernel"
                )
            }

            // 1b. Local Gateway Router Instability vs Remote Service Isolation
            val gwAvg = gatewaySamplesMs.takeIf { it.isNotEmpty() }?.average()
            if (gatewayLossPercent >= 34 || (gwAvg != null && gwAvg >= 90.0)) {
                findings += SecurityFinding(
                    id = "gateway_instability",
                    title = "Instabilidade / Perda no Roteador Wi-Fi Local (R1)",
                    attackType = "Saturação Wi-Fi, Interferência ou Sobrecarga no Gateway",
                    direction = AttackDirection.INBOUND_SUFFERED,
                    severity = if (gatewayLossPercent >= 60) SecuritySeverity.CRITICAL else SecuritySeverity.HIGH,
                    affectedLayer = InfrastructureLayer.LOCAL_ROUTER,
                    targetDevice = routerLabel,
                    evidence = "Gateway ${telemetry.gatewayIp}: ${gatewayLossPercent}% perda${gwAvg?.let { " • média ${"%.0f".format(it)} ms" }.orEmpty()}",
                    canBreakInfrastructure = gatewayLossPercent >= 60,
                    breakageImpactSummary = if (gatewayLossPercent >= 60) {
                        "SIM — O gargalo ocorre já no seu roteador local antes mesmo de sair para a internet."
                    } else {
                        "PARCIAL — O enlace Wi-Fi local está descartando pacotes ou com alta latência."
                    },
                    mitigation = "Verifique o melhor canal no Dashboard Wi-Fi, aproxime-se do roteador ou reinicie o AP.",
                    occurrenceLocation = "Enlace Wi-Fi entre $deviceLabel e Roteador ${telemetry.gatewayIp.ifBlank { "R1" }}",
                    maliciousRequestVector = "Rajadas de desconexão, interferência severa no canal ou saturação de fila no roteador local.",
                    serviceStopMechanism = "Pacotes nem alcançam a operadora; todas as conexões caem simultaneamente.",
                    relatedHopIndex = routerHopIndex,
                    confidencePercent = 95,
                    verificationMethod = "Rajada direta ICMP/TCP no Gateway R1"
                )
            }

            // 1c. Local Router Exposed Insecure Ports (Telnet/FTP)
            val riskyRouterPorts = routerPortExposures.filter { it.isOpen && it.isHighRisk }
            if (riskyRouterPorts.isNotEmpty()) {
                val rPortDesc = riskyRouterPorts.joinToString(", ") { "${it.port} (${it.serviceName})" }
                findings += SecurityFinding(
                    id = "router_insecure_ports",
                    title = "Roteador Wi-Fi com porta administrativa insegura ($rPortDesc)",
                    attackType = "Administração em Texto Claro / Risco de Sequestro do Roteador",
                    direction = AttackDirection.VULNERABILITY_EXPOSURE,
                    severity = SecuritySeverity.HIGH,
                    affectedLayer = InfrastructureLayer.LOCAL_ROUTER,
                    targetDevice = routerLabel,
                    evidence = "Porta aberta no IP local ${telemetry.gatewayIp}: $rPortDesc",
                    canBreakInfrastructure = true,
                    breakageImpactSummary = "SIM — Qualquer dispositivo conectado ao Wi-Fi pode tentar acesso Telnet/FTP ao roteador e alterar DNS ou derrubar a rede.",
                    mitigation = "Desative Telnet e FTP nas configurações administrativas do roteador e troque a senha padrão.",
                    occurrenceLocation = "Roteador Local ${telemetry.gatewayIp} ($rPortDesc)",
                    maliciousRequestVector = "Tentativas de login padrão ou força bruta na porta $rPortDesc dentro da LAN.",
                    serviceStopMechanism = "Permite alterar o DNS do roteador para redirecionar usuários ou desligar a interface WAN.",
                    relatedHopIndex = routerHopIndex,
                    confidencePercent = 98,
                    verificationMethod = "Socket TCP direto no Gateway"
                )
            }

            // 2. Real-time Outbound Device Activity (from /proc/net/tcp)
            if (socketCheck.synSentCount >= 6) {
                findings += SecurityFinding(
                    id = "outbound_syn_flood",
                    title = "Muitas conexões pendentes (SYN_SENT) saindo do aparelho",
                    attackType = "Possível Port Scan / SYN Flood de saída ou bloqueio severo",
                    direction = AttackDirection.OUTBOUND_ORIGINATED,
                    severity = SecuritySeverity.HIGH,
                    affectedLayer = InfrastructureLayer.LOCAL_DEVICE,
                    targetDevice = "$deviceLabel (${telemetry.deviceIdentifier.ifBlank { telemetry.localIp }})",
                    evidence = "${socketCheck.synSentCount} sockets presos em SYN_SENT simultaneamente",
                    canBreakInfrastructure = true,
                    breakageImpactSummary = "PARCIAL — Excesso de conexões semi-abertas pode esgotar a tabela NAT do roteador Wi-Fi local e travar a navegação.",
                    mitigation = "Feche aplicativos em segundo plano gerando rajadas de conexão e verifique a tabela NAT do roteador.",
                    occurrenceLocation = "Pilha TCP de saída do aparelho ($deviceLabel • interface ${telemetry.networkInterface.ifBlank { telemetry.connectionType }})",
                    maliciousRequestVector = "Rajada de pacotes TCP SYN sem conclusão do 3-Way Handshake originada ou retida no dispositivo.",
                    serviceStopMechanism = "Esgota portas efêmeras e sessões NAT no roteador local, bloqueando novas conexões.",
                    relatedHopIndex = originHopIndex,
                    confidencePercent = 94,
                    verificationMethod = "Leitura direta /proc/net/tcp"
                )
            }
            if (socketCheck.suspiciousRemotePorts.isNotEmpty()) {
                val portsStr = socketCheck.suspiciousRemotePorts.joinToString(", ") { "${it.first}:${it.second}" }
                findings += SecurityFinding(
                    id = "outbound_risky_ports",
                    title = "Conexão de saída ativa em porta de risco",
                    attackType = "Tráfego não criptografado ou acesso remoto/C2 (${socketCheck.suspiciousRemotePorts.size})",
                    direction = AttackDirection.OUTBOUND_ORIGINATED,
                    severity = SecuritySeverity.HIGH,
                    affectedLayer = InfrastructureLayer.LOCAL_DEVICE,
                    targetDevice = deviceLabel,
                    evidence = "Conexões ativas para: $portsStr",
                    canBreakInfrastructure = false,
                    breakageImpactSummary = "NÃO quebra a infraestrutura física, mas expõe credenciais ou indica controle remoto suspeito no aparelho.",
                    mitigation = "Encerre sessões Telnet/FTP/SMB/RDP não autorizadas no dispositivo.",
                    occurrenceLocation = "Sockets TCP ativos do dispositivo ($deviceLabel • ${telemetry.localIp})",
                    maliciousRequestVector = "Sessões de saída abertas para portas críticas ($portsStr) sujeitas a captura ou controle remoto.",
                    serviceStopMechanism = "Permite exfiltração ou comandos remotos que comprometem o host local.",
                    relatedHopIndex = originHopIndex,
                    confidencePercent = 95,
                    verificationMethod = "Inspeção /proc/net/tcp"
                )
            }

            // 3. Real-time DNS Integrity (System DNS vs Multi-Resolver DoH + Unencrypted UDP/53)
            if (dnsMatchesDoH == false) {
                val privateHijack = dns?.resolvedIps?.any { isPrivateIpv4(it) } == true && dohResolvedIps.none { isPrivateIpv4(it) }
                findings += SecurityFinding(
                    id = "dns_hijack",
                    title = if (privateHijack) "DNS Redirecionando Domínio Público para IP Privado" else "Divergência entre DNS Local e DNS-over-HTTPS",
                    attackType = "Possível DNS Hijacking / DNS Spoofing",
                    direction = AttackDirection.INBOUND_SUFFERED,
                    severity = SecuritySeverity.CRITICAL,
                    affectedLayer = InfrastructureLayer.DNS_AND_ISP,
                    targetDevice = dns?.dnsServerName?.ifBlank { "Resolvedor DNS" } ?: "Resolvedor DNS",
                    evidence = "DNS local retornou ${dns?.resolvedIps?.joinToString()}, mas DoH (Google/Cloudflare) retornou ${dohResolvedIps.joinToString()}",
                    canBreakInfrastructure = true,
                    breakageImpactSummary = "SIM — Quebra a confiança na resolução de nomes e pode redirecionar todo o tráfego da rede para servidores falsos.",
                    mitigation = "Ative DNS Privado (DoT) nas configurações do Android ou use 1.1.1.1 / 8.8.8.8.",
                    occurrenceLocation = "Resolvedor DNS (${dns?.dnsServerIp?.ifBlank { "UDP/53" } ?: "UDP/53"}) ao traduzir '${dns?.host ?: targetHost}'",
                    maliciousRequestVector = "Respostas DNS falsificadas (DNS Spoofing / Cache Poisoning) devolvendo IP incorreto antes do servidor legítimo.",
                    serviceStopMechanism = "Redireciona requisições do serviço real para servidor falso ou inexistente, parando a operação.",
                    relatedHopIndex = routerHopIndex ?: originHopIndex,
                    confidencePercent = if (privateHijack) 99 else 88,
                    verificationMethod = "Comparação cruzada DNS vs DoH (Google + Cloudflare)"
                )
            } else if (dns != null && !dns.isRawIpInput && !privateDnsActive) {
                findings += SecurityFinding(
                    id = "dns_cleartext",
                    title = "Consultas DNS sem criptografia (UDP Porta 53)",
                    attackType = "Exposição a DNS Spoofing / Monitoramento de Domínios",
                    direction = AttackDirection.VULNERABILITY_EXPOSURE,
                    severity = SecuritySeverity.LOW,
                    affectedLayer = InfrastructureLayer.DNS_AND_ISP,
                    targetDevice = dns.dnsServerName.ifBlank { dns.dnsServerIp.ifBlank { "DNS do Sistema" } },
                    evidence = "DNS Privado (DoT) desativado; consultas trafegam em UDP/53 aberto.",
                    canBreakInfrastructure = false,
                    breakageImpactSummary = "NÃO derruba o sistema sozinho, mas facilita manipulação de rotas DNS em redes Wi-Fi públicas.",
                    mitigation = "Ative 'DNS Privado' (DNS-over-TLS) em Configurações > Rede e Internet.",
                    occurrenceLocation = "Trânsito UDP Porta 53 até ${dns.dnsServerName.ifBlank { dns.dnsServerIp.ifBlank { "DNS local" } }}",
                    maliciousRequestVector = "Pacote UDP/53 forjado com mesmo ID de transação injetado na rede local antes da resposta oficial.",
                    serviceStopMechanism = "Pode causar redirecionamento ou erro de resolução (NXDOMAIN), interrompendo o acesso ao domínio.",
                    relatedHopIndex = routerHopIndex,
                    confidencePercent = 97,
                    verificationMethod = "LinkProperties.isPrivateDnsActive (Android OS)"
                )
            }

            // 4. Live Network Flooding / Packet Loss / Service Degradation
            if (packetLossPercent >= 40 || (liveSamplesMs.isEmpty() && transport?.tcpHandshakeMs == null && hops.isNotEmpty())) {
                findings += SecurityFinding(
                    id = "ddos_loss_critical",
                    title = "Perda severa de pacotes ou indisponibilidade do serviço",
                    attackType = "Possível Saturação Volumétrica / DDoS ou Queda de Link",
                    direction = AttackDirection.INBOUND_SUFFERED,
                    severity = SecuritySeverity.CRITICAL,
                    affectedLayer = InfrastructureLayer.TARGET_SERVICE,
                    targetDevice = destLabel,
                    evidence = "Perda ao vivo de $packetLossPercent% na rajada de sondas (Jitter: ${"%.1f".format(jitterMs)} ms)",
                    canBreakInfrastructure = true,
                    breakageImpactSummary = "SIM — A perda severa indica que o serviço destino ou um enlace intermediário está congestionado ou sob negação de serviço, quebrando o acesso dos usuários.",
                    mitigation = "Verifique mitigação DDoS/Rate Limiting e valide a saúde dos roteadores de borda.",
                    occurrenceLocation = "Endpoint Destino $destLabel • Porta TCP/${transport?.port ?: dns?.port ?: 443}",
                    maliciousRequestVector = "Rajada volumétrica (UDP/SYN/HTTP Flood) saturando banda ou fila de conexões do servidor.",
                    serviceStopMechanism = "Fila de entrada transborda e descarta pacotes novos, tirando o sistema do ar para os usuários.",
                    relatedHopIndex = destHopIndex,
                    confidencePercent = if (gatewayLossPercent == 0) 93 else 82,
                    verificationMethod = "Rajada multi-amostra TCP/ICMP (6 sondas)"
                )
            } else if (packetLossPercent >= 25 || jitterMs >= 90.0) {
                findings += SecurityFinding(
                    id = "traffic_jitter_anomaly",
                    title = "Instabilidade de latência (Jitter alto / Perda parcial)",
                    attackType = "Congestionamento, Bufferbloat ou Flood Moderado",
                    direction = AttackDirection.INBOUND_SUFFERED,
                    severity = SecuritySeverity.MEDIUM,
                    affectedLayer = InfrastructureLayer.DNS_AND_ISP,
                    targetDevice = destLabel,
                    evidence = "Perda: $packetLossPercent% • Jitter médio: ${"%.1f".format(jitterMs)} ms",
                    canBreakInfrastructure = false,
                    breakageImpactSummary = "PARCIAL — Não derruba a infraestrutura, mas degrada chamadas em tempo real, aulas e handshakes TLS.",
                    mitigation = "Monitore os saltos de maior RTT na Topologia e aplique QoS no roteador.",
                    occurrenceLocation = "Caminho IP entre ${telemetry.localIp} e $destLabel",
                    maliciousRequestVector = "Tráfego concorrente elevado ou micro-rajadas de pacotes elevando o atraso em fila.",
                    serviceStopMechanism = "Provoca timeouts em requisições longas e falhas intermitentes em APIs.",
                    relatedHopIndex = destHopIndex,
                    confidencePercent = 80,
                    verificationMethod = "Variação inter-pacote (Jitter) em rajada"
                )
            }

            // 4b. Route Hop Bottleneck Detection (pinpoints exact intermediate router where latency spikes)
            val realIntermediate = hops.withIndex().filter { (_, h) ->
                !h.isOrigin && !h.isDestination && h.isRealIcmp && h.rttMs != null
            }
            val bottleneck = realIntermediate.maxByOrNull { it.value.rttMs ?: 0.0 }
            if (bottleneck != null && (bottleneck.value.rttMs ?: 0.0) >= 180.0) {
                val h = bottleneck.value
                findings += SecurityFinding(
                    id = "hop_bottleneck_${h.hopNumber}",
                    title = "Gargalo ou desvio severo no salto R${h.hopNumber}",
                    attackType = "Saturação de Roteador Intermediário ou Desvio BGP",
                    direction = AttackDirection.INBOUND_SUFFERED,
                    severity = SecuritySeverity.HIGH,
                    affectedLayer = InfrastructureLayer.DNS_AND_ISP,
                    targetDevice = "${h.realDeviceName.ifBlank { h.roleLabel }} (${h.ip})",
                    evidence = "Salto R${h.hopNumber} respondeu com RTT de ${"%.1f".format(h.rttMs)} ms",
                    canBreakInfrastructure = false,
                    breakageImpactSummary = "PARCIAL — Se este roteador de trânsito saturar totalmente, todos os fluxos que passam por ele falham.",
                    mitigation = "Compare a rota com outro DNS/operadora e acompanhe a latência do salto na Topologia.",
                    occurrenceLocation = "Salto R${h.hopNumber} • ${h.realDeviceName.ifBlank { h.ip }} (${h.geo?.displayLocation ?: "ISP"})",
                    maliciousRequestVector = "Sobrecarga de trânsito BGP/MPLS ou envenenamento de rota redirecionando pacotes por caminho longo.",
                    serviceStopMechanism = "Aumenta drasticamente a perda por timeout antes que as requisições cheguem ao destino.",
                    relatedHopIndex = bottleneck.index,
                    confidencePercent = 89,
                    verificationMethod = "Traceroute TTL/ICMP por salto"
                )
            }

            // 4c. Live HTTP Availability & Server Version Exposure
            val liveHttpCode = tlsHeaders.httpStatusCode ?: transport?.httpStatusCode
            val liveBanner = tlsHeaders.serverBanner.ifBlank { transport?.serverHeader.orEmpty() }
            if (liveHttpCode != null && (liveHttpCode == 429 || liveHttpCode >= 500)) {
                findings += SecurityFinding(
                    id = "http_service_degraded",
                    title = if (liveHttpCode == 429) {
                        "Serviço bloqueando excesso de requisições (HTTP 429)"
                    } else {
                        "Falha interna no servidor HTTP (HTTP $liveHttpCode)"
                    },
                    attackType = if (liveHttpCode == 429) {
                        "Rate Limiting / Possível Mitigação Anti-DDoS Ativa"
                    } else {
                        "Indisponibilidade / Sobrecarga na Camada de Aplicação"
                    },
                    direction = AttackDirection.INBOUND_SUFFERED,
                    severity = SecuritySeverity.CRITICAL,
                    affectedLayer = InfrastructureLayer.TARGET_SERVICE,
                    targetDevice = destLabel,
                    evidence = "Requisição HEAD para $targetHost retornou status HTTP $liveHttpCode",
                    canBreakInfrastructure = true,
                    breakageImpactSummary = "SIM — O serviço já está recusando ou falhando ao responder requisições legítimas no endpoint web.",
                    mitigation = "Inspecione logs do servidor Web/WAF e escale instâncias ou bloqueie origens abusivas.",
                    occurrenceLocation = "Aplicação Web ${dns?.scheme?.uppercase() ?: "HTTPS"}://$targetHost (Porta ${transport?.port ?: 443})",
                    maliciousRequestVector = "Requisições HTTP elaboradas ou flood GET/POST causando esgotamento de workers ou disparo de rate-limit.",
                    serviceStopMechanism = "O servidor passa a retornar erro $liveHttpCode e o sistema para de atender os clientes.",
                    relatedHopIndex = destHopIndex,
                    confidencePercent = 99,
                    verificationMethod = "Resposta HTTP HEAD ao vivo"
                )
            }
            if (liveBanner.isNotBlank()) {
                val hasVersionDigits = Regex("\\d+\\.\\d+").containsMatchIn(liveBanner)
                if (hasVersionDigits) {
                    findings += SecurityFinding(
                        id = "server_banner_leak",
                        title = "Exposição de versão do servidor Web ($liveBanner)",
                        attackType = "Banner Grabbing / Alvo para Exploits de CVE",
                        direction = AttackDirection.VULNERABILITY_EXPOSURE,
                        severity = SecuritySeverity.MEDIUM,
                        affectedLayer = InfrastructureLayer.TARGET_SERVICE,
                        targetDevice = destLabel,
                        evidence = "Cabeçalho HTTP revelou: $liveBanner",
                        canBreakInfrastructure = false,
                        breakageImpactSummary = "PARCIAL — Facilita a elaboração de requisições mal-intencionadas específicas contra falhas conhecidas dessa versão.",
                        mitigation = "Oculte versões nos cabeçalhos 'Server' e 'X-Powered-By' (ex: server_tokens off).",
                        occurrenceLocation = "Resposta HTTP na porta ${transport?.port ?: 443} de $targetHost",
                        maliciousRequestVector = "Payload HTTP malformado (ex: ReDoS, Buffer Overflow ou HTTP Request Smuggling) direcionado à versão exposta.",
                        serviceStopMechanism = "Um exploit compatível com a versão pode travar o processo do servidor Web (DoS) ou executar código.",
                        relatedHopIndex = destHopIndex,
                        confidencePercent = 99,
                        verificationMethod = "Header HTTP Server / X-Powered-By"
                    )
                }
            }

            // 5. TLS / HTTP / Certificate Security Vulnerabilities
            val effectiveTls = tlsHeaders.tlsVersion ?: transport?.tlsVersion
            val effectiveCipher = tlsHeaders.cipherSuite ?: transport?.cipherSuite
            val isWebTarget = (transport?.port == 80 || transport?.port == 443 || dns?.scheme == "http" || dns?.scheme == "https")

            if (tlsHeaders.hostnameVerified == false) {
                findings += SecurityFinding(
                    id = "tls_hostname_mismatch",
                    title = "Certificado TLS não corresponde ao domínio ($targetHost)",
                    attackType = "Possível Interceptação TLS (MitM) ou Certificado Mal Configurado",
                    direction = AttackDirection.INBOUND_SUFFERED,
                    severity = SecuritySeverity.CRITICAL,
                    affectedLayer = InfrastructureLayer.TARGET_SERVICE,
                    targetDevice = destLabel,
                    evidence = "HostnameVerifier rejeitou o certificado apresentado para $targetHost em $targetIp.",
                    canBreakInfrastructure = true,
                    breakageImpactSummary = "SIM — Apps e navegadores bloqueiam imediatamente a conexão por quebra de identidade criptográfica.",
                    mitigation = "Verifique a cadeia SAN do certificado e garanta que não há proxy SSL interceptando a rede.",
                    occurrenceLocation = "Handshake TLS em $targetHost:443 ($targetIp)",
                    maliciousRequestVector = "Proxy transparente ou atacante apresentando certificado emitido para outro domínio.",
                    serviceStopMechanism = "Falha fatal de validação TLS impede qualquer requisição HTTPS segura.",
                    relatedHopIndex = destHopIndex,
                    confidencePercent = 99,
                    verificationMethod = "SSLSocket + HostnameVerifier"
                )
            }

            if (isWebTarget && effectiveTls == null && liveHttpCode != null) {
                findings += SecurityFinding(
                    id = "http_cleartext",
                    title = "Serviço Web operando em HTTP sem TLS",
                    attackType = "Vulnerável a Sniffing e SSL Stripping (MitM)",
                    direction = AttackDirection.VULNERABILITY_EXPOSURE,
                    severity = SecuritySeverity.HIGH,
                    affectedLayer = InfrastructureLayer.TARGET_SERVICE,
                    targetDevice = destLabel,
                    evidence = "Resposta HTTP $liveHttpCode recebida em texto claro na porta ${transport?.port ?: 80}.",
                    canBreakInfrastructure = false,
                    breakageImpactSummary = "NÃO quebra cabos/roteadores, mas compromete toda confidencialidade da aplicação e senhas transmitidas.",
                    mitigation = "Migre o serviço para HTTPS (TLS 1.3) com redirecionamento forçado e HSTS.",
                    occurrenceLocation = "Canal HTTP sem criptografia até $targetHost:${transport?.port ?: 80}",
                    maliciousRequestVector = "Interceptação ativa (MitM) alterando requisições/respostas HTTP ou capturando tokens em texto claro.",
                    serviceStopMechanism = "Permite sequestro de sessão administrativa e alteração de respostas enviadas aos usuários.",
                    relatedHopIndex = destHopIndex,
                    confidencePercent = 98,
                    verificationMethod = "Requisição HTTP direta na porta 80"
                )
            } else if (effectiveTls != null && (effectiveTls.contains("1.0") || effectiveTls.contains("1.1") || effectiveTls.contains("SSL", ignoreCase = true))) {
                findings += SecurityFinding(
                    id = "tls_deprecated",
                    title = "Protocolo TLS obsoleto ($effectiveTls)",
                    attackType = "Downgrade TLS (BEAST / POODLE)",
                    direction = AttackDirection.VULNERABILITY_EXPOSURE,
                    severity = SecuritySeverity.CRITICAL,
                    affectedLayer = InfrastructureLayer.TARGET_SERVICE,
                    targetDevice = destLabel,
                    evidence = "Negociação aceitou $effectiveTls ($effectiveCipher).",
                    canBreakInfrastructure = true,
                    breakageImpactSummary = "SIM — Quebra o sigilo criptográfico e faz navegadores modernos bloquearem o acesso ao sistema.",
                    mitigation = "Desative TLS 1.0/1.1 no servidor e habilite apenas TLS 1.2 e TLS 1.3.",
                    occurrenceLocation = "Handshake TLS na Porta 443 de $targetHost ($targetIp)",
                    maliciousRequestVector = "Requisição elaborada forçando downgrade no ClientHello para explorar preenchimento CBC/SSL antigo.",
                    serviceStopMechanism = "Clientes atualizados recusam o handshake e impedem o funcionamento do sistema.",
                    relatedHopIndex = destHopIndex,
                    confidencePercent = 99,
                    verificationMethod = "Handshake SSLSocket real"
                )
            }

            if (effectiveCipher != null && listOf("RC4", "DES", "3DES", "MD5", "NULL", "EXPORT", "ANON").any {
                    effectiveCipher.contains(it, ignoreCase = true)
                }) {
                findings += SecurityFinding(
                    id = "weak_cipher",
                    title = "Cifra criptográfica fraca detectada",
                    attackType = "Quebra de Criptografia / Cifra Legada",
                    direction = AttackDirection.VULNERABILITY_EXPOSURE,
                    severity = SecuritySeverity.HIGH,
                    affectedLayer = InfrastructureLayer.TARGET_SERVICE,
                    targetDevice = destLabel,
                    evidence = "Suite negociada: $effectiveCipher",
                    canBreakInfrastructure = false,
                    breakageImpactSummary = "PARCIAL — Permite ataques de decriptação offline sobre sessões capturadas.",
                    mitigation = "Priorize suites AEAD com Forward Secrecy (AES-GCM ou ChaCha20-Poly1305).",
                    occurrenceLocation = "Negociação de Cifra TLS em $targetHost:443",
                    maliciousRequestVector = "ClientHello oferecendo apenas suites fracas para capturar e quebrar chaves de sessão.",
                    serviceStopMechanism = "Compromete chaves privadas e tokens de autenticação do sistema.",
                    relatedHopIndex = destHopIndex,
                    confidencePercent = 99,
                    verificationMethod = "Sessão SSLSocket negociada"
                )
            }

            val expiryDays = tlsHeaders.daysUntilExpiry
            if (expiryDays != null && expiryDays <= 7L) {
                val expired = expiryDays <= 0L
                findings += SecurityFinding(
                    id = "cert_expiry",
                    title = if (expired) "Certificado TLS EXPIRADO" else "Certificado TLS prestes a expirar ($expiryDays dias)",
                    attackType = "Falha de Confiança / Bloqueio de Acesso HTTPS",
                    direction = AttackDirection.VULNERABILITY_EXPOSURE,
                    severity = if (expired) SecuritySeverity.CRITICAL else SecuritySeverity.MEDIUM,
                    affectedLayer = InfrastructureLayer.TARGET_SERVICE,
                    targetDevice = destLabel,
                    evidence = if (expired) "Certificado vencido há ${abs(expiryDays)} dias" else "Validade restante: $expiryDays dias",
                    canBreakInfrastructure = expired,
                    breakageImpactSummary = if (expired) {
                        "SIM — Sistemas clientes, APIs e navegadores recusam a conexão e derrubam a integração do serviço."
                    } else {
                        "PARCIAL — Se não renovado em $expiryDays dias, causará interrupção total do serviço HTTPS."
                    },
                    mitigation = "Renove o certificado X.509 automaticamente via ACME / Let's Encrypt.",
                    occurrenceLocation = "Certificado X.509 do servidor $targetHost:443",
                    maliciousRequestVector = "Qualquer tentativa de conexão TLS falha na validação da cadeia de confiança.",
                    serviceStopMechanism = "Bloqueio imediato de todas as chamadas HTTPS por erro de certificado.",
                    relatedHopIndex = destHopIndex,
                    confidencePercent = 100,
                    verificationMethod = "Validação direta X509Certificate.notAfter"
                )
            }

            if (tlsHeaders.missingHeaders.contains("HSTS") && effectiveTls != null) {
                findings += SecurityFinding(
                    id = "missing_hsts",
                    title = "Cabeçalhos Web de proteção ausentes",
                    attackType = "Exposição a SSL Stripping / Clickjacking",
                    direction = AttackDirection.VULNERABILITY_EXPOSURE,
                    severity = SecuritySeverity.LOW,
                    affectedLayer = InfrastructureLayer.TARGET_SERVICE,
                    targetDevice = destLabel,
                    evidence = "Ausentes: ${tlsHeaders.missingHeaders.joinToString(", ")}",
                    canBreakInfrastructure = false,
                    breakageImpactSummary = "NÃO danifica a infraestrutura de rede, mas reduz a defesa do navegador do usuário.",
                    mitigation = "Configure Strict-Transport-Security, CSP e X-Frame-Options no servidor Web.",
                    occurrenceLocation = "Resposta HTTP/S do servidor $targetHost",
                    maliciousRequestVector = "Requisição inicial em HTTP interceptada para impedir upgrade automático para HTTPS (SSL Strip) ou injeção XSS.",
                    serviceStopMechanism = "Não derruba o servidor, mas facilita roubo de sessão dos usuários na rede.",
                    relatedHopIndex = destHopIndex,
                    confidencePercent = 98,
                    verificationMethod = "Inspeção de headers HTTP HEAD"
                )
            }

            // 6. Exposed High-Risk Administrative Ports on Target
            val highRiskOpenPorts = portExposures.filter { it.isOpen && it.isHighRisk }
            if (highRiskOpenPorts.isNotEmpty()) {
                val portDesc = highRiskOpenPorts.joinToString(", ") { "${it.port} (${it.serviceName})" }
                findings += SecurityFinding(
                    id = "open_high_risk_ports",
                    title = "Portas administrativas/inseguras expostas",
                    attackType = "Vetor de Invasão / Brute-Force / Ransomware",
                    direction = AttackDirection.VULNERABILITY_EXPOSURE,
                    severity = SecuritySeverity.CRITICAL,
                    affectedLayer = InfrastructureLayer.TARGET_SERVICE,
                    targetDevice = destLabel,
                    evidence = "Portas TCP abertas publicamente: $portDesc",
                    canBreakInfrastructure = true,
                    breakageImpactSummary = "SIM — Portas como Telnet (23), SMB (445) ou RDP (3389) expostas permitem invasão, comprometimento do servidor e parada total da infraestrutura.",
                    mitigation = "Feche essas portas no firewall de borda e restrinja acesso administrativo via VPN.",
                    occurrenceLocation = "Interface pública de $targetIp nas portas $portDesc",
                    maliciousRequestVector = "Pacotes SMB/RDP malformados (exploits de memória) ou força bruta automatizada buscando acesso administrativo.",
                    serviceStopMechanism = "Permite execução remota, criptografia por ransomware ou desligamento forçado do servidor.",
                    relatedHopIndex = destHopIndex,
                    confidencePercent = 99,
                    verificationMethod = "Handshake TCP direto nas portas"
                )
            }

            // 7. Local System / OS Posture & VPN/Proxy
            if (deviceApiLevel in 1..28) {
                findings += SecurityFinding(
                    id = "legacy_android_stack",
                    title = "Sistema local em Android legado (API $deviceApiLevel)",
                    attackType = "Exposição conhecida de pilha Wi-Fi / TLS do aparelho",
                    direction = AttackDirection.VULNERABILITY_EXPOSURE,
                    severity = SecuritySeverity.LOW,
                    affectedLayer = InfrastructureLayer.LOCAL_DEVICE,
                    targetDevice = deviceLabel,
                    evidence = "Dispositivo executando Android API $deviceApiLevel (sem DNS Privado nativo ou patches recentes).",
                    canBreakInfrastructure = false,
                    breakageImpactSummary = "NÃO derruba a rede, mas o aparelho local fica mais sensível a pacotes Wi-Fi/Bluetooth malformados.",
                    mitigation = "Evite redes Wi-Fi abertas sem autenticação e mantenha aplicativos críticos atualizados.",
                    occurrenceLocation = "Sistema Operacional e pilha de rede de $deviceLabel",
                    maliciousRequestVector = "Quadros Wi-Fi/TCP malformados enviados por vizinhos em rede compartilhada.",
                    serviceStopMechanism = "Pode travar o adaptador Wi-Fi local ou desconectar o dispositivo da rede.",
                    relatedHopIndex = originHopIndex,
                    confidencePercent = 100,
                    verificationMethod = "Build.VERSION.SDK_INT do sistema"
                )
            }

            if (vpnOrProxyDetected) {
                findings += SecurityFinding(
                    id = "vpn_proxy_active",
                    title = "Interceptação / Túnel de Tráfego Ativo",
                    attackType = "Proxy ou VPN redirecionando pacotes locais",
                    direction = AttackDirection.VULNERABILITY_EXPOSURE,
                    severity = SecuritySeverity.LOW,
                    affectedLayer = InfrastructureLayer.LOCAL_DEVICE,
                    targetDevice = deviceLabel,
                    evidence = vpnOrProxyNote.ifBlank { "Tráfego redirecionado via interface VPN/Proxy" },
                    canBreakInfrastructure = false,
                    breakageImpactSummary = "NÃO danifica a infraestrutura, mas altera a rota real e o IP de saída observados.",
                    mitigation = "Confirme se a VPN ou Proxy configurado é confiável.",
                    occurrenceLocation = "Interface de rede do dispositivo ($deviceLabel)",
                    maliciousRequestVector = "Proxy não autorizado pode inspecionar ou alterar requisições HTTP antes de saírem do aparelho.",
                    serviceStopMechanism = "Se o proxy/VPN cair, todas as requisições do dispositivo falham.",
                    relatedHopIndex = originHopIndex,
                    confidencePercent = 100,
                    verificationMethod = "NetworkCapabilities / Proxy OS"
                )
            }

            // Precision Weighted Score & Status Calculation (sorted first so maxWeight reflects highest finding)
            val sortedFindings = findings.sortedByDescending { it.severity.weight }
            val maxWeight = sortedFindings.firstOrNull()?.severity?.weight ?: 0
            val extraWeight = sortedFindings.drop(1).sumOf { (it.severity.weight * it.confidencePercent) / 300 }
            val riskScore = (maxWeight + extraWeight).coerceIn(0, 100)

            val hasActiveAttack = sortedFindings.any { it.direction != AttackDirection.VULNERABILITY_EXPOSURE }
            val willBreakAny = sortedFindings.any { it.canBreakInfrastructure }

            val overallStatus = when {
                willBreakAny && hasActiveAttack -> "Ataque / Risco Crítico de Quebra"
                willBreakAny -> "Risco de Quebra na Infraestrutura"
                hasActiveAttack -> "Anomalia / Ataque em Tempo Real"
                riskScore >= 30 -> "Vulnerabilidades Moderadas"
                sortedFindings.isNotEmpty() -> "Baixo Risco (Ajustes Recomendados)"
                else -> "Infraestrutura Segura"
            }

            val infraVerdict = when {
                willBreakAny -> {
                    val breaking = sortedFindings.first { it.canBreakInfrastructure }
                    "PONTO CRÍTICO (${breaking.occurrenceLocation.ifBlank { breaking.affectedLayer.label }}): '${breaking.title}' (${breaking.confidencePercent}% conf.) pode parar o serviço — ${breaking.serviceStopMechanism.ifBlank { breaking.breakageImpactSummary }}"
                }
                hasActiveAttack -> {
                    val active = sortedFindings.first { it.direction != AttackDirection.VULNERABILITY_EXPOSURE }
                    "ANOMALIA ATIVA EM '${active.occurrenceLocation.ifBlank { active.affectedLayer.label }}': ${active.attackType} (${active.confidencePercent}% conf.), sem parada total confirmada."
                }
                else -> {
                    "INFRAESTRUTURA ÍNTEGRA: $checksVerified/$checksExecuted verificações ao vivo concluídas — nenhum ataque ativo ou falha crítica capaz de parar o sistema foi detectado."
                }
            }

            val layerAssessments = listOf(
                buildLayerAssessment(
                    layer = InfrastructureLayer.LOCAL_DEVICE,
                    deviceLabel = "$deviceLabel (${telemetry.localIp})",
                    exactPoint = "Interface ${telemetry.networkInterface.ifBlank { telemetry.connectionType }} • ${telemetry.deviceIdentifier.ifBlank { telemetry.localIp }}",
                    findings = sortedFindings,
                    healthyDetail = "Sem conexões suspeitas ou rajada SYN de saída originada no aparelho."
                ),
                buildLayerAssessment(
                    layer = InfrastructureLayer.LOCAL_ROUTER,
                    deviceLabel = routerLabel,
                    exactPoint = "Gateway ${telemetry.gatewayIp.ifBlank { "LAN" }}${telemetry.gatewayMac.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()}",
                    findings = sortedFindings,
                    healthyDetail = buildString {
                        if (arpCheck.readable) {
                            append("ARP limpo (${arpCheck.entryCount} nós)")
                        } else {
                            append("Gateway ${telemetry.gatewayIp.ifBlank { "LAN" }} ativo")
                        }
                        if (gwAvg != null) append(" • ${"%.0f".format(gwAvg)} ms (${gatewayLossPercent}% perda)")
                    }
                ),
                buildLayerAssessment(
                    layer = InfrastructureLayer.DNS_AND_ISP,
                    deviceLabel = dns?.dnsServerName?.ifBlank { "DNS / Operadora" } ?: "DNS & Roteadores ISP",
                    exactPoint = "DNS ${dns?.dnsServerIp?.ifBlank { "Sistema" } ?: "Sistema"} • ${hops.count { !it.isOrigin && !it.isDestination }} saltos de trânsito",
                    findings = sortedFindings,
                    healthyDetail = when (dnsMatchesDoH) {
                        true -> "Resolução DNS confere com Google/Cloudflare DoH (${dohResolvedIps.firstOrNull().orEmpty()})."
                        else -> "Rota IP encaminhando pacotes sem desvios ou gargalos anômalos."
                    }
                ),
                buildLayerAssessment(
                    layer = InfrastructureLayer.TARGET_SERVICE,
                    deviceLabel = destLabel,
                    exactPoint = "Endpoint ${dns?.scheme?.uppercase() ?: "TCP"}://$targetHost:${transport?.port ?: dns?.port ?: 443}",
                    findings = sortedFindings,
                    healthyDetail = buildString {
                        append("Serviço respondendo normalmente")
                        if (liveSamplesMs.isNotEmpty()) {
                            append(" (${"%.0f".format(liveSamplesMs.average())} ms méd., $packetLossPercent% perda)")
                        }
                        effectiveTls?.let { append(" • $it") }
                    }
                )
            )

            return SecurityAuditReport(
                targetHost = targetHost,
                targetIp = targetIp,
                scannedAtEpochMs = System.currentTimeMillis(),
                riskScore = riskScore,
                overallStatusLabel = overallStatus,
                willBreakAnySystem = willBreakAny,
                infrastructureVerdict = infraVerdict,
                findings = sortedFindings,
                layerAssessments = layerAssessments,
                portExposures = portExposures,
                routerPortExposures = routerPortExposures,
                liveSamplesMs = liveSamplesMs,
                packetLossPercent = packetLossPercent,
                jitterMs = jitterMs,
                gatewayAvgMs = gwAvg,
                gatewayLossPercent = gatewayLossPercent,
                dnsMatchesDoH = dnsMatchesDoH,
                dohResolvedIps = dohResolvedIps,
                privateDnsActive = privateDnsActive,
                privateDnsServer = privateDnsServer,
                arpTableReadable = arpCheck.readable,
                arpDuplicateMacDetected = arpCheck.duplicateMacDetected,
                arpSummary = arpCheck.summary,
                outboundSocketSummary = socketCheck.summary,
                suspiciousOutboundCount = socketCheck.suspiciousRemotePorts.size + if (socketCheck.synSentCount >= 6) 1 else 0,
                tlsDaysUntilExpiry = tlsHeaders.daysUntilExpiry,
                tlsHostnameVerified = tlsHeaders.hostnameVerified,
                securityHeadersPresent = tlsHeaders.presentHeaders,
                securityHeadersMissing = tlsHeaders.missingHeaders,
                vpnOrProxyDetected = vpnOrProxyDetected,
                vpnOrProxyNote = vpnOrProxyNote,
                exposedServerBanner = liveBanner,
                httpAvailabilityNote = liveHttpCode?.let { "HTTP $it" } ?: "",
                checksExecutedCount = checksExecuted,
                checksVerifiedCount = checksVerified
            )
        }

        private fun buildLayerAssessment(
            layer: InfrastructureLayer,
            deviceLabel: String,
            exactPoint: String,
            findings: List<SecurityFinding>,
            healthyDetail: String
        ): InfraLayerAssessment {
            val layerFindings = findings.filter { it.affectedLayer == layer }
            val willBreak = layerFindings.any { it.canBreakInfrastructure }
            val maxSev = layerFindings.maxByOrNull { it.severity.weight }?.severity
            val status = when {
                willBreak || maxSev == SecuritySeverity.CRITICAL -> InfraHealthStatus.AT_RISK_OF_BREAKAGE
                maxSev == SecuritySeverity.HIGH || maxSev == SecuritySeverity.MEDIUM -> InfraHealthStatus.DEGRADED
                else -> InfraHealthStatus.HEALTHY
            }
            val topFinding = layerFindings.maxByOrNull { it.severity.weight }
            val detail = if (topFinding != null) {
                "${topFinding.title}: ${topFinding.serviceStopMechanism.ifBlank { topFinding.breakageImpactSummary }}"
            } else {
                healthyDetail
            }
            return InfraLayerAssessment(
                layer = layer,
                deviceLabel = deviceLabel,
                status = status,
                willBreakSystem = willBreak,
                impactDetail = detail,
                exactPoint = exactPoint,
                findingCount = layerFindings.size
            )
        }
    }
}
