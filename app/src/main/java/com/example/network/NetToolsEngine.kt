package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import com.example.core.DiagnosticLogger
import com.example.model.DhcpLinkDiagnostics
import com.example.model.MtuProbeStep
import com.example.model.MtuTestResult
import com.example.model.TcpDiagnosticsResult
import com.example.model.TcpPortDiagnostic
import com.example.model.WhoisRdapResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ConnectException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.NoRouteToHostException
import java.net.Socket
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class NetToolsEngine(private val context: Context) {

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun runWhoisRdap(rawQuery: String): WhoisRdapResult = withContext(Dispatchers.IO) {
        val query = TermuxBridge.normalizeHostOrIp(rawQuery).trim()
        val nowLabel = currentTimeLabel()
        if (query.isBlank()) {
            return@withContext emptyWhoisError("", nowLabel, "Informe um domínio ou IP válido.")
        }

        val isIp = SubnetCalculatorEngine.parseIpv4ToLong(query) != null || query.contains(":")
        val rdapUrl = when {
            isIp -> "https://rdap.org/ip/$query"
            query.endsWith(".br", ignoreCase = true) -> "https://rdap.registro.br/domain/$query"
            else -> "https://rdap.org/domain/$query"
        }

        DiagnosticLogger.info("WHOIS", "Consultando RDAP: $query")
        val rdapResult = runCatching {
            val req = Request.Builder()
                .url(rdapUrl)
                .header("Accept", "application/rdap+json, application/json")
                .header("User-Agent", "RotaNet-Professional/2.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("RDAP HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                parseRdapJson(query, body, nowLabel, if (rdapUrl.contains("registro.br")) "RDAP Registro.br" else "RDAP.org")
            }
        }.getOrNull()

        if (rdapResult != null) return@withContext rdapResult

        // Fallback: TCP port 43 classic WHOIS (bounded 4s timeout)
        val whoisServer = when {
            query.endsWith(".br", ignoreCase = true) -> "whois.registro.br"
            isIp -> "whois.arin.net"
            else -> "whois.iana.org"
        }
        return@withContext runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(whoisServer, 43), 3500)
                socket.soTimeout = 3500
                socket.getOutputStream().write("$query\r\n".toByteArray(Charsets.UTF_8))
                socket.getOutputStream().flush()
                val raw = socket.getInputStream().bufferedReader().readText().take(4000)
                parseClassicWhois(query, raw, whoisServer, nowLabel)
            }
        }.getOrElse { ex ->
            DiagnosticLogger.error("WHOIS", "Falha RDAP e WHOIS para $query", ex)
            emptyWhoisError(
                query = query,
                nowLabel = nowLabel,
                error = "Sem resposta RDAP/WHOIS (${ex.message ?: "verifique internet ou porta 43"})."
            )
        }
    }

    suspend fun runMtuTest(rawTarget: String): MtuTestResult = withContext(Dispatchers.IO) {
        val target = TermuxBridge.normalizeHostOrIp(rawTarget).ifBlank { "1.1.1.1" }
        val nowLabel = currentTimeLabel()
        val interfaceMtu = readActiveInterfaceMtu()
        val candidatePayloads = listOf(1472, 1452, 1432, 1400, 1372, 1280, 1252, 1000, 548)

        DiagnosticLogger.info("MTU", "Iniciando teste Path MTU para $target (MTU iface=$interfaceMtu)")
        val steps = mutableListOf<MtuProbeStep>()
        var maxWorkingPayload = 0
        var usedIcmpDf = false

        for (payload in candidatePayloads) {
            val probe = runSingleDfPing(target, payload)
            if (probe != null) {
                usedIcmpDf = true
                steps += MtuProbeStep(
                    payloadBytes = payload,
                    ipPacketBytes = payload + 28,
                    success = probe.first,
                    rttMs = probe.second,
                    note = if (probe.first) "OK sem fragmentar" else "Fragmentou / descartado (DF)"
                )
                if (probe.first && payload > maxWorkingPayload) {
                    maxWorkingPayload = payload
                    break // largest working payload found!
                }
            }
        }

        if (!usedIcmpDf) {
            val fallbackMtu = interfaceMtu ?: 1500
            val tcpOk = runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(target, 443), 1800)
                    true
                }
            }.getOrDefault(false)
            return@withContext MtuTestResult(
                targetHost = target,
                methodUsed = "LinkProperties (ICMP DF restrito pelo kernel Android)",
                interfaceMtu = interfaceMtu,
                maxWorkingPayloadBytes = (fallbackMtu - 28).coerceAtLeast(548),
                estimatedPathMtu = fallbackMtu,
                recommendedTcpMss = (fallbackMtu - 40).coerceAtLeast(536),
                fragmentationRisk = if (fallbackMtu < 1492) "Médio (túnel/VPN ou PPPoE)" else "Baixo (Ethernet/Wi-Fi padrão)",
                steps = listOf(
                    MtuProbeStep(
                        payloadBytes = fallbackMtu - 28,
                        ipPacketBytes = fallbackMtu,
                        success = tcpOk,
                        rttMs = null,
                        note = if (tcpOk) "Conectividade TCP/443 ativa; MTU lido da interface" else "ICMP DF indisponível e TCP/443 sem resposta"
                    )
                ),
                testedAtLabel = nowLabel,
                technicalExplanation = "O Android não permite sockets raw ICMP com flag DF em todos os aparelhos. O valor exibido foi lido diretamente do LinkProperties da interface ativa.",
                recommendation = "Use MSS ${(fallbackMtu - 40).coerceAtLeast(536)} bytes. Para validação DF completa no kernel, execute 'ping -M do -s 1472 $target' no painel Termux."
            )
        }

        val pathMtu = if (maxWorkingPayload > 0) maxWorkingPayload + 28 else (interfaceMtu ?: 1280)
        val mss = (pathMtu - 40).coerceAtLeast(536)
        val risk = when {
            pathMtu >= 1500 -> "Baixo (MTU cheio Ethernet)"
            pathMtu >= 1480 -> "Baixo (PPPoE típico 1492)"
            pathMtu >= 1400 -> "Moderado (possível overhead VPN/MPLS)"
            else -> "Alto (possível fragmentação severa)"
        }

        MtuTestResult(
            targetHost = target,
            methodUsed = "ICMP DF-bit (ping -M do)",
            interfaceMtu = interfaceMtu,
            maxWorkingPayloadBytes = maxWorkingPayload,
            estimatedPathMtu = pathMtu,
            recommendedTcpMss = mss,
            fragmentationRisk = risk,
            steps = steps,
            testedAtLabel = nowLabel,
            technicalExplanation = "O teste enviou pacotes ICMP com bit Don't Fragment (DF) para detectar o maior pacote IPv4 (payload + 28 bytes de cabeçalho IP/ICMP) aceito até $target.",
            recommendation = when {
                pathMtu <= 1492 && pathMtu >= 1472 -> "Caminho compatível com PPPoE/Fibra. Mantenha MSS clamping em $mss bytes no roteador."
                pathMtu < 1400 -> "MTU reduzido detectado ($pathMtu B). Verifique túneis VPN, WireGuard ou CGNAT e ajuste TCP MSS para $mss."
                else -> "MTU ideal ($pathMtu B). Nenhuma alteração necessária na interface."
            }
        )
    }

    suspend fun runTcpDiagnostics(
        rawTarget: String,
        portsCsv: String,
        attemptsPerPort: Int = 3
    ): TcpDiagnosticsResult = withContext(Dispatchers.IO) {
        val target = TermuxBridge.normalizeHostOrIp(rawTarget).ifBlank { "google.com" }
        val nowLabel = currentTimeLabel()
        val parsedPorts = portsCsv.split(",", ";", " ")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..65535 }
            .distinct()
            .take(8)
            .ifEmpty { listOf(80, 443, 53, 22) }

        val resolvedIp = runCatching { InetAddress.getByName(target).hostAddress }.getOrNull()
        if (resolvedIp == null) {
            return@withContext TcpDiagnosticsResult(
                targetHost = target,
                resolvedIp = "",
                attemptsPerPort = attemptsPerPort,
                results = emptyList(),
                testedAtLabel = nowLabel,
                technicalExplanation = "Não foi possível resolver o host informado antes de testar portas TCP.",
                recommendation = "Verifique a grafia do domínio ou teste conectividade DNS na aba DNS/IPv6.",
                errorMessage = "Falha na resolução DNS para '$target'."
            )
        }

        DiagnosticLogger.info("TCP", "Diagnosticando portas ${parsedPorts.joinToString()} em $target ($resolvedIp)")
        val portResults = coroutineScope {
            parsedPorts.map { port ->
                async { probeTcpPortStats(resolvedIp, port, attemptsPerPort.coerceIn(1, 5)) }
            }.awaitAll()
        }

        val openCount = portResults.count { it.reachable }
        val rec = when {
            openCount == 0 -> "Nenhuma porta respondeu handshake TCP. Pode haver firewall bloqueando, serviço offline ou ausência de rota."
            portResults.any { it.lossPercent > 0 && it.reachable } -> "Há perda intermitente de handshake TCP; verifique jitter Wi-Fi ou congestionamento."
            else -> "Conectividade TCP saudável ($openCount/${portResults.size} portas acessíveis) sem perda de pacotes."
        }

        TcpDiagnosticsResult(
            targetHost = target,
            resolvedIp = resolvedIp,
            attemptsPerPort = attemptsPerPort.coerceIn(1, 5),
            results = portResults,
            testedAtLabel = nowLabel,
            technicalExplanation = "Cada porta recebeu múltiplas tentativas reais de TCP 3-Way Handshake (SYN → SYN/ACK → ACK) medindo RTT mínimo, médio, máximo, jitter e causa exata de falha.",
            recommendation = rec
        )
    }

    @Suppress("DEPRECATION")
    suspend fun readDhcpAndLinkDiagnostics(): DhcpLinkDiagnostics = withContext(Dispatchers.IO) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
        val linkProps = activeNetwork?.let { runCatching { cm.getLinkProperties(it) }.getOrNull() }

        val transportLabel = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Celular (4G/5G)"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true -> "VPN"
            else -> "Indefinida / Offline"
        }

        val dhcp = if (transportLabel == "Wi-Fi") runCatching { wm?.dhcpInfo }.getOrNull() else null
        val wifiInfo = if (transportLabel == "Wi-Fi") runCatching { wm?.connectionInfo }.getOrNull() else null

        val ipv4Link = linkProps?.linkAddresses?.firstOrNull { it.address is Inet4Address }
        val ipv6List = linkProps?.linkAddresses
            ?.mapNotNull { (it.address as? Inet6Address)?.hostAddress?.substringBefore("%") }
            .orEmpty()

        val ipAddress = ipv4Link?.address?.hostAddress
            ?: dhcp?.ipAddress?.takeIf { it != 0 }?.let(::intToIpv4LittleEndian)
            ?: "Indisponível"

        val prefixLen = ipv4Link?.prefixLength
        val subnetMask = when {
            prefixLen != null && prefixLen in 0..32 -> {
                val maskLong = if (prefixLen == 0) 0L else ((0xFFFFFFFFL shl (32 - prefixLen)) and 0xFFFFFFFFL)
                SubnetCalculatorEngine.formatIpv4(maskLong)
            }
            dhcp != null && dhcp.netmask != 0 -> intToIpv4LittleEndian(dhcp.netmask)
            else -> "—"
        }

        val gatewayIp = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress
            ?: dhcp?.gateway?.takeIf { it != 0 }?.let(::intToIpv4LittleEndian)
            ?: "—"

        val dhcpServer = dhcp?.serverAddress?.takeIf { it != 0 }?.let(::intToIpv4LittleEndian)
            ?: gatewayIp

        val dnsServers = linkProps?.dnsServers
            ?.mapNotNull { it.hostAddress }
            ?.distinct()
            ?.takeIf { it.isNotEmpty() }
            ?: listOfNotNull(
                dhcp?.dns1?.takeIf { it != 0 }?.let(::intToIpv4LittleEndian),
                dhcp?.dns2?.takeIf { it != 0 }?.let(::intToIpv4LittleEndian)
            )

        val privateDnsActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { linkProps?.isPrivateDnsActive == true }.getOrDefault(false)
        } else false

        val privateDnsServer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { linkProps?.privateDnsServerName.orEmpty() }.getOrDefault("")
        } else ""

        val mtu = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            linkProps?.mtu?.takeIf { it > 0 } ?: readActiveInterfaceMtu()
        } else readActiveInterfaceMtu()

        val routes = linkProps?.routes?.take(8)?.map { route ->
            val dst = route.destination.toString()
            val gw = route.gateway?.hostAddress ?: "on-link"
            "$dst → $gw"
        }.orEmpty()

        val alerts = buildList {
            if (dnsServers.isEmpty()) add("Nenhum servidor DNS IPv4/IPv6 reportado pela interface.")
            if (ipv6List.none { !it.startsWith("fe80", ignoreCase = true) }) add("Sem IPv6 global atribuído (apenas IPv4/Link-Local).")
            if (dhcp?.leaseDuration != null && dhcp.leaseDuration in 1..1800) {
                add("Concessão DHCP curta (${dhcp.leaseDuration}s) — pode gerar renovações frequentes.")
            }
            if (wifiInfo != null && wifiInfo.rssi in -120..-75) {
                add("Sinal Wi-Fi fraco (${wifiInfo.rssi} dBm) — afeta throughput e latência.")
            }
        }

        val recommendation = when {
            alerts.isEmpty() -> "Configuração DHCP/Link saudável com gateway, DNS e rotas consistentes."
            !privateDnsActive -> "Ative DNS Privado (DoT) nas configurações do Android para proteger consultas DNS em redes públicas."
            else -> alerts.first()
        }

        DhcpLinkDiagnostics(
            interfaceName = linkProps?.interfaceName ?: "desconhecida",
            transportLabel = transportLabel,
            ipAddress = ipAddress,
            subnetMask = subnetMask,
            prefixLength = prefixLen,
            gatewayIp = gatewayIp,
            dhcpServerIp = dhcpServer,
            dnsServers = dnsServers,
            privateDnsActive = privateDnsActive,
            privateDnsServer = privateDnsServer,
            domains = linkProps?.domains.orEmpty(),
            leaseDurationSeconds = dhcp?.leaseDuration?.takeIf { it > 0 },
            mtu = mtu,
            linkDownstreamKbps = caps?.linkDownstreamBandwidthKbps?.takeIf { it > 0 },
            linkUpstreamKbps = caps?.linkUpstreamBandwidthKbps?.takeIf { it > 0 },
            wifiLinkSpeedMbps = wifiInfo?.linkSpeed?.takeIf { it > 0 },
            wifiRssiDbm = wifiInfo?.rssi?.takeIf { it in -120..-10 },
            wifiFrequencyMhz = wifiInfo?.frequency?.takeIf { it > 0 },
            routesSummary = routes,
            ipv6Addresses = ipv6List.take(4),
            capturedAtLabel = currentTimeLabel(),
            alerts = alerts,
            recommendation = recommendation
        )
    }

    private fun probeTcpPortStats(ip: String, port: Int, attempts: Int): TcpPortDiagnostic {
        val samples = mutableListOf<Double>()
        var lastError = ""
        repeat(attempts) {
            val startNs = System.nanoTime()
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(ip, port), 1800)
                }
                val ms = (System.nanoTime() - startNs) / 1_000_000.0
                samples.add(ms)
            } catch (e: SocketTimeoutException) {
                lastError = "TIMEOUT (firewall ou descarte silencioso)"
            } catch (e: ConnectException) {
                lastError = if (e.message?.contains("refused", ignoreCase = true) == true) {
                    "REFUSED (porta fechada / RST)"
                } else {
                    e.message ?: "Conexão recusada"
                }
            } catch (e: NoRouteToHostException) {
                lastError = "NO ROUTE (sem rota até o host)"
            } catch (e: Exception) {
                lastError = e.javaClass.simpleName
            }
        }
        val lossPct = (((attempts - samples.size).toDouble() / attempts) * 100.0).toInt()
        val jitter = if (samples.size >= 2) {
            samples.zipWithNext { a, b -> abs(a - b) }.average()
        } else if (samples.size == 1) 0.0 else null

        val service = COMMON_PORT_LABELS[port] ?: "TCP/$port"
        return TcpPortDiagnostic(
            port = port,
            serviceName = service,
            reachable = samples.isNotEmpty(),
            statusLabel = if (samples.isNotEmpty()) "ABERTA" else if (lastError.startsWith("REFUSED")) "FECHADA" else "FILTRADA/OFF",
            minMs = samples.minOrNull(),
            avgMs = if (samples.isNotEmpty()) samples.average() else null,
            maxMs = samples.maxOrNull(),
            jitterMs = jitter,
            lossPercent = lossPct,
            samplesMs = samples,
            errorDetail = if (samples.isEmpty()) lastError else ""
        )
    }

    private fun runSingleDfPing(target: String, payloadSize: Int): Pair<Boolean, Double?>? {
        return runCatching {
            val proc = ProcessBuilder("ping", "-c", "1", "-W", "2", "-M", "do", "-s", payloadSize.toString(), target)
                .redirectErrorStream(true)
                .start()
            val finished = proc.waitFor(2800, TimeUnit.MILLISECONDS)
            if (!finished) {
                proc.destroyForcibly()
                return null
            }
            val output = BufferedReader(InputStreamReader(proc.inputStream)).readText()
            if (output.contains("invalid option", ignoreCase = true) ||
                output.contains("not permitted", ignoreCase = true) ||
                output.contains("unknown option", ignoreCase = true)
            ) {
                return null
            }
            val exit = proc.exitValue()
            val rtt = Regex("time=([0-9.]+)\\s*ms").find(output)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            Pair(exit == 0, rtt)
        }.getOrNull()
    }

    private fun readActiveInterfaceMtu(): Int? {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val ifaceName = cm?.activeNetwork?.let { cm.getLinkProperties(it)?.interfaceName } ?: return null
            NetworkInterface.getByName(ifaceName)?.mtu?.takeIf { it > 0 }
        }.getOrNull()
    }

    private fun parseRdapJson(query: String, body: String, nowLabel: String, source: String): WhoisRdapResult {
        val json = JSONObject(body)
        val handle = json.optString("handle", "")
        val name = json.optString("name", json.optString("ldhName", query))
        val country = json.optString("country", "")
        val startAddr = json.optString("startAddress", "")
        val endAddr = json.optString("endAddress", "")
        val netRange = if (startAddr.isNotBlank() && endAddr.isNotBlank()) "$startAddr – $endAddr" else ""

        val statusArr = json.optJSONArray("status")
        val statuses = buildList {
            if (statusArr != null) {
                for (i in 0 until minOf(statusArr.length(), 6)) {
                    add(statusArr.optString(i))
                }
            }
        }

        val nsArr = json.optJSONArray("nameservers")
        val nameservers = buildList {
            if (nsArr != null) {
                for (i in 0 until minOf(nsArr.length(), 6)) {
                    val ns = nsArr.optJSONObject(i)?.optString("ldhName").orEmpty()
                    if (ns.isNotBlank()) add(ns)
                }
            }
        }

        var regDate = ""
        var expDate = ""
        val eventsArr = json.optJSONArray("events")
        if (eventsArr != null) {
            for (i in 0 until eventsArr.length()) {
                val ev = eventsArr.optJSONObject(i) ?: continue
                when (ev.optString("eventAction")) {
                    "registration" -> regDate = ev.optString("eventDate").take(10)
                    "expiration" -> expDate = ev.optString("eventDate").take(10)
                }
            }
        }

        var registrar = ""
        var abuse = ""
        val entitiesArr = json.optJSONArray("entities")
        if (entitiesArr != null) {
            for (i in 0 until entitiesArr.length()) {
                val ent = entitiesArr.optJSONObject(i) ?: continue
                val roles = ent.optJSONArray("roles")?.toString().orEmpty()
                val vcard = ent.optJSONArray("vcardArray")?.optJSONArray(1)
                var fn = ""
                var email = ""
                if (vcard != null) {
                    for (j in 0 until vcard.length()) {
                        val row = vcard.optJSONArray(j) ?: continue
                        when (row.optString(0)) {
                            "fn" -> fn = row.optString(3)
                            "email" -> email = row.optString(3)
                        }
                    }
                }
                if (roles.contains("registrar", true) && registrar.isBlank()) registrar = fn.ifBlank { ent.optString("handle") }
                if (roles.contains("abuse", true) && abuse.isBlank()) abuse = email.ifBlank { fn }
                if (registrar.isBlank() && fn.isNotBlank() && roles.contains("registrant", true)) registrar = fn
            }
        }

        return WhoisRdapResult(
            query = query,
            source = source,
            entityName = name.ifBlank { query },
            handle = handle,
            asn = Regex("AS\\d+").find(body)?.value.orEmpty(),
            country = country,
            registrar = registrar,
            statusList = statuses,
            abuseContact = abuse,
            nameservers = nameservers,
            registrationDate = regDate,
            expirationDate = expDate,
            networkRange = netRange,
            rawExcerpt = body.take(600),
            fetchedAtLabel = nowLabel,
            recommendation = if (expDate.isNotBlank()) "Monitore a renovação antes de $expDate para evitar queda de serviço." else "Verifique se o contato de abuse e os servidores autoritativos estão atualizados."
        )
    }

    private fun parseClassicWhois(query: String, raw: String, server: String, nowLabel: String): WhoisRdapResult {
        fun field(vararg keys: String): String {
            for (line in raw.lines()) {
                for (k in keys) {
                    if (line.trim().startsWith("$k:", ignoreCase = true)) {
                        return line.substringAfter(":").trim()
                    }
                }
            }
            return ""
        }
        val ns = raw.lines()
            .filter { it.trim().startsWith("nserver:", true) || it.trim().startsWith("name server:", true) }
            .map { it.substringAfter(":").trim().substringBefore(" ") }
            .distinct()
            .take(6)

        return WhoisRdapResult(
            query = query,
            source = "WHOIS TCP/43 ($server)",
            entityName = field("owner", "OrgName", "org-name", "netname").ifBlank { query },
            handle = field("nic-hdl-br", "NetHandle", "handle"),
            asn = field("aut-num", "OriginAS"),
            country = field("country", "Country"),
            registrar = field("owner", "registrar", "organisation"),
            statusList = listOfNotNull(field("status").takeIf { it.isNotBlank() }),
            abuseContact = field("OrgAbuseEmail", "e-mail", "abuse-mailbox"),
            nameservers = ns,
            registrationDate = field("created", "RegDate"),
            expirationDate = field("expires"),
            networkRange = field("inetnum", "NetRange", "CIDR"),
            rawExcerpt = raw.take(650),
            fetchedAtLabel = nowLabel,
            recommendation = "Dados obtidos via WHOIS clássico porta 43 ($server)."
        )
    }

    private fun emptyWhoisError(query: String, nowLabel: String, error: String) = WhoisRdapResult(
        query = query,
        source = "RDAP / WHOIS",
        entityName = query,
        handle = "",
        asn = "",
        country = "",
        registrar = "",
        statusList = emptyList(),
        abuseContact = "",
        nameservers = emptyList(),
        registrationDate = "",
        expirationDate = "",
        networkRange = "",
        rawExcerpt = "",
        fetchedAtLabel = nowLabel,
        errorMessage = error,
        recommendation = "Verifique a conexão com a internet ou confirme se o domínio/IP é público."
    )

    private fun intToIpv4LittleEndian(ip: Int): String {
        return "${ip and 0xFF}.${(ip shr 8) and 0xFF}.${(ip shr 16) and 0xFF}.${(ip shr 24) and 0xFF}"
    }

    private fun currentTimeLabel(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

    companion object {
        private val COMMON_PORT_LABELS = mapOf(
            21 to "FTP",
            22 to "SSH",
            23 to "Telnet",
            25 to "SMTP",
            53 to "DNS",
            80 to "HTTP",
            110 to "POP3",
            143 to "IMAP",
            443 to "HTTPS/TLS",
            445 to "SMB",
            587 to "SMTP TLS",
            993 to "IMAPS",
            3306 to "MySQL",
            3389 to "RDP",
            5432 to "PostgreSQL",
            8080 to "HTTP Alt",
            8443 to "HTTPS Alt"
        )
    }
}
