package com.example.network

import com.example.model.AdvancedDnsDualStackReport
import com.example.model.DnsRecordEntry
import com.example.model.DnsRecordType
import com.example.model.DualStackProbeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class AdvancedDnsDualStackEngine {

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    suspend fun runAudit(rawTarget: String, probePort: Int = 443): AdvancedDnsDualStackReport = withContext(Dispatchers.IO) {
        val domain = TermuxBridge.normalizeHostOrIp(rawTarget)
            .ifBlank { "google.com" }
        val effectivePort = if (probePort in 1..65535) probePort else 443

        coroutineScope {
            val aTask = async { queryDohRecords(domain, 1, DnsRecordType.A) }
            val aaaaTask = async { queryDohRecords(domain, 28, DnsRecordType.AAAA) }
            val mxTask = async { queryDohRecords(domain, 15, DnsRecordType.MX) }
            val nsTask = async { queryDohRecords(domain, 2, DnsRecordType.NS) }
            val txtTask = async { queryDohRecords(domain, 16, DnsRecordType.TXT) }
            val dmarcTask = async { queryDohRecords("_dmarc.$domain", 16, DnsRecordType.TXT) }
            val caaTask = async { queryDohRecords(domain, 257, DnsRecordType.CAA) }

            val aRes = aTask.await()
            val aaaaRes = aaaaTask.await()
            val mxRes = mxTask.await()
            val nsRes = nsTask.await()
            val txtRes = txtTask.await()
            val dmarcRes = dmarcTask.await()
            val caaRes = caaTask.await()

            val allRecords = buildList {
                addAll(aRes.records)
                addAll(aaaaRes.records)
                addAll(mxRes.records)
                addAll(nsRes.records)
                addAll(txtRes.records)
                addAll(dmarcRes.records)
                addAll(caaRes.records)
            }

            val dnssecOk = aRes.dnssecAuthenticated || aaaaRes.dnssecAuthenticated
            val spfRecord = txtRes.records.firstOrNull { it.data.contains("v=spf1", ignoreCase = true) }
            val dmarcRecord = dmarcRes.records.firstOrNull { it.data.contains("v=DMARC1", ignoreCase = true) }
            val caaPresent = caaRes.records.isNotEmpty()

            val localCap = inspectLocalDualStackCapability()

            // Probe IPv4 vs IPv6 endpoints
            val firstIpv4 = aRes.records.firstOrNull()?.data
                ?: runCatching {
                    InetAddress.getAllByName(domain).firstOrNull { it is Inet4Address }?.hostAddress
                }.getOrNull()
            val firstIpv6 = aaaaRes.records.firstOrNull()?.data
                ?: runCatching {
                    InetAddress.getAllByName(domain).firstOrNull { it is Inet6Address }?.hostAddress
                }.getOrNull()

            val v4Deferred = async {
                firstIpv4?.let { ip -> probeDualStackSocket("IPv4 (A)", ip, effectivePort) }
            }
            val v6Deferred = async {
                firstIpv6?.let { ip -> probeDualStackSocket("IPv6 (AAAA)", ip, effectivePort) }
            }

            val v4Probe = v4Deferred.await()
            val v6Probe = v6Deferred.await()
            val winner = determineDualStackWinner(v4Probe, v6Probe, localCap.hasGlobalIpv6)

            val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            AdvancedDnsDualStackReport(
                domain = domain,
                dohProvider = aRes.providerUsed.ifBlank { "Google / Cloudflare DoH" },
                dnssecAuthenticated = dnssecOk,
                spfPresent = spfRecord != null,
                dmarcPresent = dmarcRecord != null,
                caaPresent = caaPresent,
                spfSummary = spfRecord?.data ?: "Registro SPF ausente",
                dmarcSummary = dmarcRecord?.data ?: "Registro DMARC ausente",
                records = allRecords,
                deviceHasIpv4 = localCap.hasIpv4,
                deviceHasGlobalIpv6 = localCap.hasGlobalIpv6,
                deviceIpv6Address = localCap.globalIpv6,
                ipv4Probe = v4Probe,
                ipv6Probe = v6Probe,
                dualStackWinner = winner,
                scannedAtLabel = ts
            )
        }
    }

    private fun queryDohRecords(
        name: String,
        typeCode: Int,
        recordType: DnsRecordType
    ): DohQueryResultCompat {
        val encoded = URLEncoder.encode(name, "UTF-8")
        val providers = listOf(
            "Google DoH" to "https://dns.google/resolve?name=$encoded&type=$typeCode",
            "Cloudflare DoH" to "https://cloudflare-dns.com/dns-query?name=$encoded&type=$typeCode"
        )
        for ((providerName, url) in providers) {
            val parsed = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) return@use null
                    parseDohJsonResponse(body, recordType, typeCode, providerName)
                }
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return DohQueryResultCompat(emptyList(), false, "")
    }

    private fun probeDualStackSocket(label: String, ip: String, port: Int): DualStackProbeResult {
        return try {
            val addr = InetAddress.getByName(ip)
            val start = System.nanoTime()
            Socket().use { socket ->
                socket.connect(InetSocketAddress(addr, port), 1800)
            }
            val ms = (System.nanoTime() - start) / 1_000_000.0
            DualStackProbeResult(
                protocolLabel = label,
                ipAddress = ip,
                reachable = true,
                tcpHandshakeMs = ms
            )
        } catch (e: Exception) {
            DualStackProbeResult(
                protocolLabel = label,
                ipAddress = ip,
                reachable = false,
                tcpHandshakeMs = null,
                errorNote = e.message ?: "Sem rota / timeout"
            )
        }
    }

    private data class LocalDualStackCap(
        val hasIpv4: Boolean,
        val hasGlobalIpv6: Boolean,
        val globalIpv6: String
    )

    private fun inspectLocalDualStackCapability(): LocalDualStackCap {
        var hasV4 = false
        var globalV6 = ""
        runCatching {
            val intfs = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (intf in intfs) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in intf.inetAddresses.toList()) {
                    when (addr) {
                        is Inet4Address -> if (!addr.isLoopbackAddress) hasV4 = true
                        is Inet6Address -> {
                            val host = addr.hostAddress?.substringBefore("%").orEmpty()
                            if (!addr.isLoopbackAddress && !addr.isLinkLocalAddress && !host.startsWith("fe80", ignoreCase = true)) {
                                if (globalV6.isBlank()) globalV6 = host
                            }
                        }
                    }
                }
            }
        }
        return LocalDualStackCap(
            hasIpv4 = hasV4,
            hasGlobalIpv6 = globalV6.isNotBlank(),
            globalIpv6 = globalV6
        )
    }

    companion object {
        fun parseDohJsonResponse(
            jsonText: String,
            recordType: DnsRecordType,
            expectedTypeCode: Int,
            providerName: String = "DoH"
        ): DohQueryResultCompat {
            val root = SimpleJsonReader(jsonText).parseValue() as? Map<*, *>
                ?: return DohQueryResultCompat(emptyList(), false, providerName)
            val ad = root["AD"] as? Boolean ?: false
            val answers = root["Answer"] as? List<*> ?: emptyList<Any?>()
            val entries = mutableListOf<DnsRecordEntry>()
            for (item in answers) {
                val obj = item as? Map<*, *> ?: continue
                val rType = (obj["type"] as? Number)?.toInt() ?: -1
                if (rType != expectedTypeCode) continue
                val name = (obj["name"] as? String).orEmpty().trimEnd('.')
                val ttl = (obj["TTL"] as? Number)?.toInt() ?: 0
                val data = (obj["data"] as? String).orEmpty().trim().trim('"')
                if (data.isNotBlank()) {
                    entries.add(
                        DnsRecordEntry(
                            type = recordType,
                            name = name,
                            ttlSeconds = ttl,
                            data = data
                        )
                    )
                }
            }
            return DohQueryResultCompat(entries, ad, providerName)
        }

        private class SimpleJsonReader(private val input: String) {
            private var pos = 0

            fun parseValue(): Any? {
                skipWhitespace()
                if (pos >= input.length) return null
                return when (val ch = input[pos]) {
                    '{' -> parseObject()
                    '[' -> parseArray()
                    '"' -> parseString()
                    't', 'f' -> parseBoolean()
                    'n' -> parseNull()
                    '-', in '0'..'9' -> parseNumber()
                    else -> null
                }
            }

            private fun parseObject(): Map<String, Any?> {
                pos++ // '{'
                val map = LinkedHashMap<String, Any?>()
                skipWhitespace()
                if (pos < input.length && input[pos] == '}') {
                    pos++
                    return map
                }
                while (pos < input.length) {
                    skipWhitespace()
                    if (pos >= input.length || input[pos] != '"') break
                    val key = parseString()
                    skipWhitespace()
                    if (pos < input.length && input[pos] == ':') pos++
                    val value = parseValue()
                    map[key] = value
                    skipWhitespace()
                    if (pos < input.length && input[pos] == ',') {
                        pos++
                    } else {
                        if (pos < input.length && input[pos] == '}') pos++
                        break
                    }
                }
                return map
            }

            private fun parseArray(): List<Any?> {
                pos++ // '['
                val list = ArrayList<Any?>()
                skipWhitespace()
                if (pos < input.length && input[pos] == ']') {
                    pos++
                    return list
                }
                while (pos < input.length) {
                    list.add(parseValue())
                    skipWhitespace()
                    if (pos < input.length && input[pos] == ',') {
                        pos++
                    } else {
                        if (pos < input.length && input[pos] == ']') pos++
                        break
                    }
                }
                return list
            }

            private fun parseString(): String {
                pos++ // '"'
                val sb = StringBuilder()
                while (pos < input.length) {
                    val ch = input[pos++]
                    if (ch == '"') break
                    if (ch == '\\' && pos < input.length) {
                        when (val esc = input[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 <= input.length) {
                                    val hex = input.substring(pos, pos + 4)
                                    pos += 4
                                    hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                                }
                            }
                            else -> sb.append(esc)
                        }
                    } else {
                        sb.append(ch)
                    }
                }
                return sb.toString()
            }

            private fun parseBoolean(): Boolean {
                return if (input.startsWith("true", pos)) {
                    pos += 4
                    true
                } else {
                    pos += 5
                    false
                }
            }

            private fun parseNull(): Any? {
                if (input.startsWith("null", pos)) pos += 4
                return null
            }

            private fun parseNumber(): Number {
                val start = pos
                while (pos < input.length && input[pos] in "-0123456789.eE+") pos++
                val token = input.substring(start, pos)
                return token.toLongOrNull() ?: token.toDoubleOrNull() ?: 0
            }

            private fun skipWhitespace() {
                while (pos < input.length && input[pos].isWhitespace()) pos++
            }
        }

        fun determineDualStackWinner(
            ipv4: DualStackProbeResult?,
            ipv6: DualStackProbeResult?,
            deviceHasGlobalIpv6: Boolean
        ): String {
            val v4Ms = ipv4?.takeIf { it.reachable }?.tcpHandshakeMs
            val v6Ms = ipv6?.takeIf { it.reachable }?.tcpHandshakeMs
            return when {
                v6Ms != null && v4Ms != null -> {
                    if (v6Ms <= v4Ms) {
                        val diff = v4Ms - v6Ms
                        "IPv6 venceu (${String.format(Locale.US, "%.1f", diff)} ms mais rápido — Happy Eyeballs prefere IPv6)"
                    } else {
                        val diff = v6Ms - v4Ms
                        "IPv4 venceu (${String.format(Locale.US, "%.1f", diff)} ms mais rápido que IPv6)"
                    }
                }
                v6Ms != null -> "Apenas IPv6 acessível (${String.format(Locale.US, "%.1f", v6Ms)} ms)"
                v4Ms != null && !deviceHasGlobalIpv6 -> "IPv4 ativo (${String.format(Locale.US, "%.1f", v4Ms)} ms) • Rede atual sem IPv6 global"
                v4Ms != null -> "IPv4 ativo (${String.format(Locale.US, "%.1f", v4Ms)} ms) • IPv6 do destino não respondeu"
                else -> "Sem resposta TCP direta em IPv4 ou IPv6"
            }
        }
    }
}

data class DohQueryResultCompat(
    val records: List<DnsRecordEntry>,
    val dnssecAuthenticated: Boolean,
    val providerUsed: String
)
