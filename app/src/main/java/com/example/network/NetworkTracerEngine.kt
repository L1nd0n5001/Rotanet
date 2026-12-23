package com.example.network

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.model.DeviceTelemetry
import com.example.model.DnsInspection
import com.example.model.GeoPoint
import com.example.model.TraceHop
import com.example.model.TracePhase
import com.example.model.TransportInspection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URI
import java.security.cert.X509Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

sealed class TraceEvent {
    data class PhaseChanged(val phase: TracePhase) : TraceEvent()
    data class TelemetryReady(val telemetry: DeviceTelemetry) : TraceEvent()
    data class DnsReady(val dns: DnsInspection) : TraceEvent()
    data class HopsUpdated(val hops: List<TraceHop>, val natFiltered: Boolean) : TraceEvent()
    data class TransportReady(val transport: TransportInspection) : TraceEvent()
    data class Failed(val message: String) : TraceEvent()
}

class NetworkTracerEngine(private val context: Context) {

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val geoCache = ConcurrentHashMap<String, GeoPoint>()
    private val ptrCache = ConcurrentHashMap<String, String>()
    private val gatewayModelCache = ConcurrentHashMap<String, String>()

    private data class IxpHub(val name: String, val ipHint: String, val geo: GeoPoint)

    // Major real-world Internet Exchange Points for educational backbone completion when NAT drops ICMP
    private val knownIxpHubs = listOf(
        IxpHub("IX.br São Paulo (PTT)", "200.219.130.1", GeoPoint(-23.5505, -46.6333, "São Paulo", "SP", "Brasil", "BR", "NIC.br / IX.br", "AS26162")),
        IxpHub("NAP of the Americas (Miami)", "198.32.124.1", GeoPoint(25.7617, -80.1918, "Miami", "FL", "EUA", "US", "Equinix / Terremark", "AS11670")),
        IxpHub("Equinix Ashburn (US-East)", "206.126.236.1", GeoPoint(39.0438, -77.4874, "Ashburn", "VA", "EUA", "US", "Equinix IX", "AS12008")),
        IxpHub("CoreSite LA (US-West)", "206.223.143.1", GeoPoint(34.0522, -118.2437, "Los Angeles", "CA", "EUA", "US", "Any2West IX", "AS33073")),
        IxpHub("LINX London (UK)", "195.66.224.1", GeoPoint(51.5074, -0.1278, "Londres", "ENG", "Reino Unido", "GB", "London IX", "AS5459")),
        IxpHub("DE-CIX Frankfurt (DE)", "80.81.192.1", GeoPoint(50.1109, 8.6821, "Frankfurt", "HE", "Alemanha", "DE", "DE-CIX", "AS6695")),
        IxpHub("Equinix Tokyo (JP)", "203.178.136.1", GeoPoint(35.6762, 139.6503, "Tóquio", "TK", "Japão", "JP", "JPIX / Equinix", "AS7527")),
        IxpHub("Equinix Singapore (SG)", "202.160.242.1", GeoPoint(1.3521, 103.8198, "Singapura", "SG", "Singapura", "SG", "SGIX", "AS45192"))
    )

    fun readDeviceTelemetry(probeGatewayHttp: Boolean = false): DeviceTelemetry {
        val hasCoarse = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasFine = ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val permGranted = hasCoarse || hasFine

        val connType = detectConnectionType()
        val (localIp, netIfFromIp) = detectLocalIpv4AndInterface()
        val netDetails = readActiveNetworkDetails(netIfFromIp, permGranted, probeGatewayHttp)
        val (realName, deviceId) = readRealAndroidDeviceIdentity(netDetails.interfaceName)
        val gpsLoc = if (permGranted) getLastKnownLocationSafe() else null

        val originGeo = if (gpsLoc != null) {
            GeoPoint(
                latitude = gpsLoc.latitude,
                longitude = gpsLoc.longitude,
                city = "Sua Localização (GPS)",
                country = "",
                isp = connType
            )
        } else null

        return DeviceTelemetry(
            connectionType = connType,
            localIp = localIp,
            locationPermissionGranted = permGranted,
            originGeo = originGeo,
            locationSourceLabel = when {
                gpsLoc != null -> "GPS / Rede do Dispositivo"
                permGranted -> "Permissão concedida (aguardando GPS / usando IP)"
                else -> "Fallback via IP Público"
            },
            realDeviceName = realName,
            deviceIdentifier = deviceId,
            networkInterface = netDetails.interfaceName,
            gatewayIp = netDetails.gatewayIp,
            gatewayMac = netDetails.gatewayMac,
            gatewayDeviceName = netDetails.gatewayDeviceName,
            wifiSsid = netDetails.wifiSsid,
            systemDnsIps = netDetails.dnsServers
        )
    }

    fun runTrace(rawInput: String): Flow<TraceEvent> = flow {
        val cleaned = rawInput.trim()
        if (cleaned.isEmpty()) {
            emit(TraceEvent.Failed("Informe um endereço IP ou URL para iniciar o rastreamento."))
            return@flow
        }

        emit(TraceEvent.PhaseChanged(TracePhase.TELEMETRY))
        var telemetry = readDeviceTelemetry(probeGatewayHttp = true)
        val publicOriginInfo = fetchIpGeolocation(null)
        val publicIp = publicOriginInfo?.first ?: telemetry.localIp
        val ipGeo = publicOriginInfo?.second
        val gpsCityFallback = if (telemetry.originGeo != null && ipGeo?.city.isNullOrBlank()) {
            reverseGeocodeCitySafe(telemetry.originGeo.latitude, telemetry.originGeo.longitude)
        } else null
        val finalOriginGeo = when {
            telemetry.originGeo != null -> telemetry.originGeo!!.copy(
                city = ipGeo?.city?.ifBlank { gpsCityFallback ?: "Seu Dispositivo" }
                    ?: gpsCityFallback
                    ?: "Seu Dispositivo",
                country = ipGeo?.country ?: "",
                countryCode = ipGeo?.countryCode ?: "",
                isp = ipGeo?.isp ?: telemetry.connectionType,
                asn = ipGeo?.asn ?: "",
                org = ipGeo?.org ?: "",
                domain = ipGeo?.domain ?: ""
            )
            ipGeo != null -> ipGeo
            else -> GeoPoint(-23.5505, -46.6333, "Origem Local", "BR", "Brasil", "BR", telemetry.connectionType)
        }
        telemetry = telemetry.copy(
            publicIp = publicIp,
            originGeo = finalOriginGeo
        )
        emit(TraceEvent.TelemetryReady(telemetry))

        // Phase 2: Parse & DNS Resolution
        emit(TraceEvent.PhaseChanged(TracePhase.DNS))
        val parsed = parseTarget(cleaned)
        val dnsResult = resolveDns(parsed.host, parsed.scheme, parsed.port, cleaned, telemetry)
        if (dnsResult == null) {
            emit(TraceEvent.Failed("Não foi possível resolver o domínio '${parsed.host}'. Verifique o IP ou URL e a conexão."))
            return@flow
        }
        emit(TraceEvent.DnsReady(dnsResult))

        val targetIp = dnsResult.primaryIp
        val hops = mutableListOf<TraceHop>()
        val originHop = TraceHop(
            hopNumber = 0,
            ip = telemetry.publicIp.ifBlank { telemetry.localIp },
            hostname = telemetry.realDeviceName.ifBlank { "Dispositivo (${telemetry.connectionType})" },
            rttMs = 0.0,
            geo = finalOriginGeo,
            isRealIcmp = true,
            isOrigin = true,
            ttlAtHop = 64,
            roleLabel = telemetry.realDeviceName.ifBlank { "Origem do Pacote" },
            protocolUsed = "Interface ${telemetry.networkInterface.ifBlank { telemetry.connectionType }} (${telemetry.localIp})",
            protocols = if (dnsResult.isRawIpInput) {
                listOf("TCP", "ICMP", "IPv4")
            } else {
                listOf("UDP", "TCP", "ICMP", "IPv4")
            },
            realDeviceName = telemetry.realDeviceName,
            deviceIdentifier = telemetry.deviceIdentifier.ifBlank { telemetry.localIp }
        )
        hops.add(originHop)
        emit(TraceEvent.HopsUpdated(hops.toList(), natFiltered = false))

        // Phase 3: Real TTL-based Traceroute via system ping
        emit(TraceEvent.PhaseChanged(TracePhase.TRACEROUTE))
        val destGeo = fetchIpGeolocation(targetIp)?.second ?: GeoPoint(
            latitude = 37.3861,
            longitude = -122.0839,
            city = "Servidor Destino",
            country = "",
            isp = dnsResult.host
        )

        var reachedDestination = false
        var intermediatePublicDiscovered = 0
        var consecutiveTimeouts = 0

        for (ttl in 1..14) {
            val probe = runPingWithTtl(targetIp, ttl)
            if (probe != null) {
                consecutiveTimeouts = 0
                val hopIp = probe.ip
                val isDest = hopIp == targetIp || probe.reachedTarget
                val isUserGateway = telemetry.gatewayIp.isNotBlank() && hopIp == telemetry.gatewayIp
                val isInternalOrCgnat = isPrivateIp(hopIp) || isCgnatIp(hopIp)

                if (isInternalOrCgnat && !isDest) {
                    val treatAsLocalRouter = isUserGateway || (telemetry.gatewayIp.isBlank() && ttl == 1 && isPrivateIp(hopIp))
                    val revName = resolveReverseDnsPtr(hopIp)
                    val hopRealName = when {
                        treatAsLocalRouter && telemetry.gatewayDeviceName.isNotBlank() -> telemetry.gatewayDeviceName
                        treatAsLocalRouter && revName != hopIp -> revName
                        treatAsLocalRouter -> "Gateway / Roteador Local ($hopIp)"
                        revName != hopIp -> revName
                        isCgnatIp(hopIp) -> "Roteador CGNAT da Operadora ($hopIp)"
                        else -> "Roteador Interno / ISP ($hopIp)"
                    }
                    val gwGeo = GeoPoint(
                        latitude = finalOriginGeo.latitude + (0.03 * ttl),
                        longitude = finalOriginGeo.longitude + (0.03 * ttl),
                        city = finalOriginGeo.city.ifBlank { "Rede Local" },
                        country = finalOriginGeo.country,
                        countryCode = finalOriginGeo.countryCode,
                        isp = when {
                            treatAsLocalRouter -> telemetry.gatewayDeviceName.ifBlank { "Roteador Local" }
                            isCgnatIp(hopIp) -> finalOriginGeo.isp.ifBlank { "CGNAT Operadora" }
                            else -> "Rede Interna / ISP"
                        }
                    )
                    val localLabel = when {
                        treatAsLocalRouter -> "R$ttl = $hopRealName"
                        isCgnatIp(hopIp) -> "R$ttl = CGNAT Operadora ($hopIp)"
                        revName != hopIp -> "R$ttl = $revName"
                        else -> "R$ttl = Roteador ISP ($hopIp)"
                    }
                    val hopId = if (treatAsLocalRouter) {
                        buildGatewayIdentifier(hopIp, telemetry)
                    } else {
                        listOfNotNull(
                            "IP $hopIp",
                            if (isCgnatIp(hopIp)) "RFC 6598 (CGNAT)" else "LAN/ISP Privado"
                        ).joinToString(" • ")
                    }
                    hops.add(
                        TraceHop(
                            hopNumber = ttl,
                            ip = hopIp,
                            hostname = if (revName != hopIp) revName else hopRealName,
                            rttMs = probe.rttMs,
                            geo = gwGeo,
                            isRealIcmp = true,
                            ttlAtHop = ttl,
                            roleLabel = localLabel,
                            protocolUsed = if (treatAsLocalRouter) {
                                "ICMP Time Exceeded • Gateway (TTL=$ttl)"
                            } else {
                                "ICMP Time Exceeded • Salto Interno (TTL=$ttl)"
                            },
                            protocols = listOf("ICMP", "IPv4"),
                            realDeviceName = hopRealName,
                            deviceIdentifier = hopId
                        )
                    )
                } else if (isDest) {
                    val destPtr = if (dnsResult.canonicalHost.isBlank() || dnsResult.canonicalHost == targetIp) {
                        resolveReverseDnsPtr(targetIp)
                    } else {
                        dnsResult.canonicalHost
                    }
                    val destRealName = when {
                        destPtr.isNotBlank() && destPtr != targetIp -> destPtr
                        destGeo.domain.isNotBlank() -> destGeo.domain
                        dnsResult.host.isNotBlank() && dnsResult.host != targetIp -> dnsResult.host
                        destGeo.org.isNotBlank() -> destGeo.org
                        else -> "Servidor ($targetIp)"
                    }
                    val destId = listOfNotNull(
                        "IP $targetIp",
                        destGeo.asn.takeIf { it.isNotBlank() },
                        "TCP/${dnsResult.port}"
                    ).joinToString(" • ")
                    hops.add(
                        TraceHop(
                            hopNumber = ttl,
                            ip = targetIp,
                            hostname = destPtr.ifBlank { destRealName },
                            rttMs = probe.rttMs,
                            geo = destGeo,
                            isRealIcmp = true,
                            isDestination = true,
                            ttlAtHop = ttl,
                            roleLabel = "Servidor $destRealName",
                            protocolUsed = "ICMP Echo Reply (Chegada)",
                            protocols = buildDestProtocols(dnsResult.port, dnsResult.isRawIpInput),
                            realDeviceName = destRealName,
                            deviceIdentifier = destId
                        )
                    )
                    reachedDestination = true
                    emit(TraceEvent.HopsUpdated(hops.toList(), natFiltered = false))
                    break
                } else {
                    intermediatePublicDiscovered++
                    val hopGeo = fetchIpGeolocation(hopIp)?.second
                    val ptrHost = resolveReverseDnsPtr(hopIp).let { candidate ->
                        when {
                            candidate.isNotBlank() && candidate != hopIp -> candidate
                            !hopGeo?.domain.isNullOrBlank() && hopGeo!!.domain.contains(".") -> hopGeo.domain
                            else -> hopIp
                        }
                    }
                    val resolvedGeo = hopGeo ?: interpolateGeo(finalOriginGeo, destGeo, (ttl / 12.0).coerceIn(0.15, 0.85))
                    val realRouterName = when {
                        ptrHost.isNotBlank() && ptrHost != hopIp -> ptrHost
                        resolvedGeo.org.isNotBlank() -> "Roteador ${resolvedGeo.org}"
                        resolvedGeo.isp.isNotBlank() -> "Roteador ${resolvedGeo.isp}"
                        else -> "Roteador ISP ($hopIp)"
                    }
                    val shortTag = when {
                        ptrHost.isNotBlank() && ptrHost != hopIp ->
                            com.example.model.compactServerHostname(ptrHost, 26)
                        resolvedGeo.isp.isNotBlank() -> resolvedGeo.isp.take(24)
                        resolvedGeo.city.isNotBlank() -> resolvedGeo.city
                        else -> "Roteador ISP"
                    }
                    val routerIdentifier = listOfNotNull(
                        "IP $hopIp",
                        resolvedGeo.asn.takeIf { it.isNotBlank() },
                        resolvedGeo.city.takeIf { it.isNotBlank() }
                    ).distinct().joinToString(" • ")

                    hops.add(
                        TraceHop(
                            hopNumber = ttl,
                            ip = hopIp,
                            hostname = ptrHost,
                            rttMs = probe.rttMs,
                            geo = resolvedGeo,
                            isRealIcmp = true,
                            ttlAtHop = ttl,
                            roleLabel = "R$ttl = $shortTag",
                            protocolUsed = "ICMP Time Exceeded (TTL=$ttl)",
                            protocols = listOf("ICMP", "IPv4"),
                            realDeviceName = realRouterName,
                            deviceIdentifier = routerIdentifier
                        )
                    )
                }
                emit(TraceEvent.HopsUpdated(hops.toList(), natFiltered = false))
            } else {
                consecutiveTimeouts++
                // If device/emulator NAT filters ICMP TTL-exceeded (very common in Android sandboxes),
                // stop wasting 14 seconds after 3 timeouts and run a direct final ping check
                if (consecutiveTimeouts >= 3 && intermediatePublicDiscovered == 0) {
                    break
                }
            }
        }

        var natFiltered = false
        if (!reachedDestination) {
            // Probe direct reachability (ICMP or TCP fallback)
            val directRtt = runDirectPing(targetIp) ?: measureTcpConnectOnly(targetIp, dnsResult.port)
            if (intermediatePublicDiscovered == 0) {
                natFiltered = true
                if (telemetry.gatewayIp.isNotBlank() && hops.none { isPrivateIp(it.ip) }) {
                    val gwIp = telemetry.gatewayIp
                    val gwPing = runDirectPing(gwIp)
                    val gwGeo = GeoPoint(
                        latitude = finalOriginGeo.latitude + 0.03,
                        longitude = finalOriginGeo.longitude + 0.03,
                        city = finalOriginGeo.city.ifBlank { "Rede Local" },
                        country = finalOriginGeo.country,
                        countryCode = finalOriginGeo.countryCode,
                        isp = telemetry.gatewayDeviceName.ifBlank { "Roteador Local" }
                    )
                    val gwRealName = telemetry.gatewayDeviceName.ifBlank { "Gateway / Roteador Local ($gwIp)" }
                    hops.add(
                        TraceHop(
                            hopNumber = hops.size,
                            ip = gwIp,
                            hostname = gwRealName,
                            rttMs = gwPing ?: 2.0,
                            geo = gwGeo,
                            isRealIcmp = gwPing != null,
                            ttlAtHop = hops.size,
                            roleLabel = if (finalOriginGeo.city.isNotBlank()) "R1 = Wi-Fi Local (${finalOriginGeo.city})" else "R1 = Roteador Wi-Fi Local",
                            protocolUsed = "Gateway Padrão (${telemetry.networkInterface.ifBlank { "LAN" }})",
                            protocols = listOf("ICMP", "IPv4"),
                            realDeviceName = gwRealName,
                            deviceIdentifier = buildGatewayIdentifier(gwIp, telemetry)
                        )
                    )
                }
                val estimatedBackbone = buildEstimatedBackboneHops(
                    origin = finalOriginGeo,
                    dest = destGeo,
                    totalRtt = directRtt ?: 48.0,
                    startHopNum = hops.size
                )
                hops.addAll(estimatedBackbone)
            }
            val destPtr = if (dnsResult.canonicalHost.isBlank() || dnsResult.canonicalHost == targetIp) {
                resolveReverseDnsPtr(targetIp)
            } else {
                dnsResult.canonicalHost
            }
            val destRealName = when {
                destPtr.isNotBlank() && destPtr != targetIp -> destPtr
                destGeo.domain.isNotBlank() -> destGeo.domain
                dnsResult.host.isNotBlank() && dnsResult.host != targetIp -> dnsResult.host
                destGeo.org.isNotBlank() -> destGeo.org
                else -> "Servidor ($targetIp)"
            }
            val destId = listOfNotNull(
                "IP $targetIp",
                destGeo.asn.takeIf { it.isNotBlank() },
                "TCP/${dnsResult.port}"
            ).joinToString(" • ")
            hops.add(
                TraceHop(
                    hopNumber = hops.size,
                    ip = targetIp,
                    hostname = destPtr.ifBlank { destRealName },
                    rttMs = directRtt,
                    geo = destGeo,
                    isRealIcmp = directRtt != null,
                    isDestination = true,
                    ttlAtHop = hops.size,
                    roleLabel = "Servidor $destRealName",
                    protocolUsed = if (dnsResult.port == 443) "TCP/TLS 443 (HTTPS)" else "TCP/${dnsResult.port}",
                    protocols = buildDestProtocols(dnsResult.port, dnsResult.isRawIpInput),
                    realDeviceName = destRealName,
                    deviceIdentifier = destId
                )
            )
            emit(TraceEvent.HopsUpdated(hops.toList(), natFiltered = natFiltered))
        } else if (intermediatePublicDiscovered == 0 && hops.size <= 2) {
            // Reached destination in 1 hop or NAT hid intermediate routers
            natFiltered = true
            val destHop = hops.removeAt(hops.lastIndex)
            val estimatedBackbone = buildEstimatedBackboneHops(
                origin = finalOriginGeo,
                dest = destGeo,
                totalRtt = destHop.rttMs ?: 42.0,
                startHopNum = hops.size
            )
            hops.addAll(estimatedBackbone)
            hops.add(destHop.copy(hopNumber = hops.size))
            emit(TraceEvent.HopsUpdated(hops.toList(), natFiltered = true))
        }

        // Phase 4: Real TCP + TLS + HTTP Inspection
        emit(TraceEvent.PhaseChanged(TracePhase.HANDSHAKE))
        val transport = inspectTransportAndHttp(dnsResult)
        emit(TraceEvent.TransportReady(transport))
        emit(TraceEvent.PhaseChanged(TracePhase.COMPLETED))
    }.flowOn(Dispatchers.IO)

    private data class ParsedTarget(val host: String, val scheme: String, val port: Int)

    private fun parseTarget(input: String): ParsedTarget {
        val normalized = if (!input.contains("://") && !isValidIpLiteral(input)) {
            "https://$input"
        } else {
            input
        }
        return try {
            if (isValidIpLiteral(input)) {
                ParsedTarget(host = input, scheme = "tcp", port = 443)
            } else {
                val uri = URI(normalized)
                val host = uri.host ?: input.substringBefore("/").substringBefore(":")
                val scheme = uri.scheme?.lowercase() ?: "https"
                val port = if (uri.port > 0) uri.port else if (scheme == "http") 80 else 443
                ParsedTarget(host = host, scheme = scheme, port = port)
            }
        } catch (_: Exception) {
            val cleanHost = input.removePrefix("https://").removePrefix("http://").substringBefore("/")
            ParsedTarget(host = cleanHost, scheme = "https", port = 443)
        }
    }

    private fun isValidIpLiteral(s: String): Boolean {
        val ipv4Regex = Regex("^((25[0-5]|2[0-4]\\d|[01]?\\d\\d?)\\.){3}(25[0-5]|2[0-4]\\d|[01]?\\d\\d?)$")
        return ipv4Regex.matches(s) || (s.contains(":") && !s.contains("://"))
    }

    private fun resolveDns(
        host: String,
        scheme: String,
        port: Int,
        rawInput: String,
        telemetry: DeviceTelemetry
    ): DnsInspection? {
        return try {
            val start = System.nanoTime()
            val isIp = isValidIpLiteral(host)
            val addresses = InetAddress.getAllByName(host)
            val elapsedMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)

            val ipv4First = addresses.sortedBy { it !is Inet4Address }
            val ips = ipv4First.mapNotNull { it.hostAddress }.distinct()
            val primary = ips.firstOrNull() ?: return null
            val canonical = runCatching { ipv4First.first().canonicalHostName }.getOrDefault(host)

            val dnsIp = telemetry.systemDnsIps.firstOrNull() ?: ""
            val dnsName = resolveDnsServerFriendlyName(dnsIp, telemetry)

            DnsInspection(
                inputTarget = rawInput,
                host = host,
                scheme = scheme,
                port = port,
                isRawIpInput = isIp,
                resolvedIps = ips,
                primaryIp = primary,
                canonicalHost = canonical,
                durationMs = elapsedMs,
                protocolSummary = if (isIp) {
                    "IP direto informado — consulta DNS A/AAAA ignorada (Reverse DNS PTR: $canonical)"
                } else {
                    "Consulta DNS (UDP Porta 53) em $dnsName ($dnsIp) converteu '$host' para $primary em ${elapsedMs}ms"
                },
                dnsServerIp = dnsIp,
                dnsServerName = dnsName
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveDnsServerFriendlyName(dnsIp: String, telemetry: DeviceTelemetry): String {
        if (dnsIp.isBlank()) return "Resolvedor DNS do Sistema"
        return when (dnsIp) {
            "8.8.8.8", "8.8.4.4" -> "dns.google (Google DNS)"
            "1.1.1.1", "1.0.0.1" -> "one.one.one.one (Cloudflare)"
            "9.9.9.9", "149.112.112.112" -> "dns.quad9.net (Quad9)"
            "208.67.222.222", "208.67.220.220" -> "dns.opendns.com (OpenDNS)"
            "94.140.14.14", "94.140.15.15" -> "dns.adguard-dns.com (AdGuard)"
            else -> {
                val ptr = if (isPrivateIp(dnsIp)) {
                    runCatching { InetAddress.getByName(dnsIp).canonicalHostName }.getOrDefault(dnsIp)
                } else {
                    resolveReverseDnsPtr(dnsIp)
                }
                when {
                    ptr.isNotBlank() && ptr != dnsIp -> ptr
                    isPrivateIp(dnsIp) && dnsIp == telemetry.gatewayIp && telemetry.gatewayDeviceName.isNotBlank() ->
                        "DNS • ${telemetry.gatewayDeviceName}"
                    isPrivateIp(dnsIp) -> "Servidor DNS Local ($dnsIp)"
                    else -> "Servidor DNS ($dnsIp)"
                }
            }
        }
    }

    private fun resolveReverseDnsPtr(ip: String): String {
        val cleanIp = ip.removeSuffix("*").substringBefore(" ").trim()
        if (cleanIp.isBlank()) return ""
        ptrCache[cleanIp]?.let { return it }

        // Skip external DoH for private/CGNAT addresses
        if (isPrivateIp(cleanIp) || isCgnatIp(cleanIp)) {
            val localPtr = runCatching {
                val addr = InetAddress.getByName(cleanIp)
                addr.canonicalHostName.takeIf { it.isNotBlank() && it != cleanIp }.orEmpty()
            }.getOrDefault("")
            val resolved = localPtr.ifBlank { cleanIp }
            ptrCache[cleanIp] = resolved
            return resolved
        }

        // Fast DoH PTR query works even when home/mobile ISP DNS blocks PTR lookups
        val dohPtr = runCatching {
            val octets = cleanIp.split(".")
            if (octets.size == 4 && octets.all { it.toIntOrNull() in 0..255 }) {
                val reversed = "${octets.reversed().joinToString(".")}.in-addr.arpa"
                val url = "https://dns.google/resolve?name=$reversed&type=PTR"
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .header("User-Agent", "RotaNet3D/1.0")
                    .build()
                val shortClient = httpClient.newBuilder()
                    .connectTimeout(1600, TimeUnit.MILLISECONDS)
                    .readTimeout(1600, TimeUnit.MILLISECONDS)
                    .build()
                shortClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@runCatching ""
                    val body = resp.body?.string() ?: return@runCatching ""
                    val json = JSONObject(body)
                    val answers = json.optJSONArray("Answer") ?: return@runCatching ""
                    for (i in 0 until answers.length()) {
                        val ans = answers.optJSONObject(i) ?: continue
                        if (ans.optInt("type") == 12) {
                            val data = ans.optString("data", "").trim().trimEnd('.')
                            if (data.isNotBlank() && data != cleanIp) return@runCatching data
                        }
                    }
                    ""
                }
            } else {
                ""
            }
        }.getOrDefault("")

        val result = if (dohPtr.isNotBlank()) {
            dohPtr
        } else {
            runCatching {
                InetAddress.getByName(cleanIp).canonicalHostName.takeIf { it.isNotBlank() && it != cleanIp }
            }.getOrNull() ?: cleanIp
        }
        ptrCache[cleanIp] = result
        return result
    }

    private data class PingProbeResult(val ip: String, val rttMs: Double?, val reachedTarget: Boolean)

    private fun runPingWithTtl(targetIp: String, ttl: Int): PingProbeResult? {
        return try {
            val process = ProcessBuilder("ping", "-c", "1", "-t", ttl.toString(), "-W", "1", targetIp)
                .redirectErrorStream(true)
                .start()
            val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            process.waitFor(2, TimeUnit.SECONDS)

            val fromRegex = Regex("From\\s+([0-9.]+).*?(?:Time to live exceeded|ttl exceeded)", RegexOption.IGNORE_CASE)
            val replyRegex = Regex("bytes from\\s+([0-9.]+).*?time=([0-9.]+)\\s*ms", RegexOption.IGNORE_CASE)
            val rttOnlyRegex = Regex("time=([0-9.]+)\\s*ms", RegexOption.IGNORE_CASE)

            val replyMatch = replyRegex.find(output)
            if (replyMatch != null) {
                val ip = replyMatch.groupValues[1]
                val rtt = replyMatch.groupValues[2].toDoubleOrNull()
                return PingProbeResult(ip = ip, rttMs = rtt, reachedTarget = true)
            }

            val fromMatch = fromRegex.find(output)
            if (fromMatch != null) {
                val ip = fromMatch.groupValues[1]
                val rtt = rttOnlyRegex.find(output)?.groupValues?.get(1)?.toDoubleOrNull()
                return PingProbeResult(ip = ip, rttMs = rtt, reachedTarget = false)
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun runDirectPing(targetIp: String): Double? {
        return try {
            val process = ProcessBuilder("ping", "-c", "1", "-W", "2", targetIp)
                .redirectErrorStream(true)
                .start()
            val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            process.waitFor(2500, TimeUnit.MILLISECONDS)
            val match = Regex("time=([0-9.]+)\\s*ms", RegexOption.IGNORE_CASE).find(output)
            match?.groupValues?.get(1)?.toDoubleOrNull()
        } catch (_: Exception) {
            null
        }
    }

    private fun measureTcpConnectOnly(ip: String, port: Int): Double? {
        val portsToTry = listOf(port, 443, 80, 53).distinct()
        for (p in portsToTry) {
            try {
                val start = System.nanoTime()
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(ip, p), 2500)
                }
                return ((System.nanoTime() - start) / 1_000_000.0)
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun inspectTransportAndHttp(dns: DnsInspection): TransportInspection {
        val ip = dns.primaryIp
        val preferredPort = if (dns.isRawIpInput && ip == "8.8.8.8" || ip == "1.1.1.1") 443 else dns.port

        var tcpMs: Long? = null
        var activePort = preferredPort
        for (candidatePort in listOf(preferredPort, 443, 80).distinct()) {
            try {
                val start = System.nanoTime()
                Socket().use { sock ->
                    sock.connect(InetSocketAddress(ip, candidatePort), 3500)
                }
                tcpMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
                activePort = candidatePort
                break
            } catch (_: Exception) {
            }
        }

        var isTls = false
        var tlsVersion: String? = null
        var cipherSuite: String? = null
        var certIssuer: String? = null

        if (activePort == 443 || dns.scheme == "https") {
            try {
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                (factory.createSocket() as SSLSocket).use { ssl ->
                    if (!dns.isRawIpInput) {
                        val params = ssl.sslParameters
                        params.serverNames = listOf(javax.net.ssl.SNIHostName(dns.host))
                        ssl.sslParameters = params
                    }
                    ssl.connect(InetSocketAddress(ip, 443), 3500)
                    ssl.startHandshake()
                    isTls = true
                    tlsVersion = ssl.session.protocol
                    cipherSuite = ssl.session.cipherSuite
                    val certs = ssl.session.peerCertificates
                    val x509 = certs.firstOrNull() as? X509Certificate
                    certIssuer = x509?.issuerX500Principal?.name
                        ?.split(",")
                        ?.firstOrNull { it.trim().startsWith("O=") || it.trim().startsWith("CN=") }
                        ?.substringAfter("=")
                        ?.trim()
                }
            } catch (_: Exception) {
            }
        }

        // HTTP / HTTPS Application Request
        var httpProto: String? = null
        var httpCode: Int? = null
        var httpMsg: String? = null
        var serverHdr: String? = null
        var httpMs: Long? = null
        var note = ""

        if (activePort == 80 || activePort == 443) {
            val scheme = if (activePort == 443 || isTls) "https" else "http"
            val url = "$scheme://${dns.host}"
            try {
                val start = System.nanoTime()
                val req = Request.Builder()
                    .url(url)
                    .head()
                    .header("User-Agent", "RotaNet3D-Classroom/1.0")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    httpMs = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
                    httpProto = resp.protocol.toString().uppercase()
                    httpCode = resp.code
                    httpMsg = resp.message.ifBlank { "OK" }
                    serverHdr = resp.header("Server") ?: resp.header("Via")
                }
            } catch (e: Exception) {
                note = "Servidor aceitou TCP/$activePort, mas recusou HTTP HEAD (${e.javaClass.simpleName})."
            }
        } else {
            note = "Porta $activePort inspecionada via TCP (serviço não-HTTP)."
        }

        val protoLabel = when {
            isTls && httpProto != null -> "HTTPS ($httpProto + $tlsVersion)"
            isTls -> "TLS ($tlsVersion)"
            httpProto != null -> "HTTP ($httpProto)"
            tcpMs != null -> "TCP Porta $activePort"
            else -> "ICMP / IP"
        }

        return TransportInspection(
            protocolLabel = protoLabel,
            port = activePort,
            tcpHandshakeMs = tcpMs,
            isTls = isTls,
            tlsVersion = tlsVersion,
            cipherSuite = cipherSuite,
            certIssuer = certIssuer,
            httpProtocol = httpProto,
            httpStatusCode = httpCode,
            httpStatusMessage = httpMsg,
            serverHeader = serverHdr,
            httpDurationMs = httpMs,
            note = note
        )
    }

    private fun fetchIpGeolocation(ip: String?): Pair<String, GeoPoint>? {
        val cacheKey = ip ?: "__SELF__"
        geoCache[cacheKey]?.let { return (ip ?: "") to it }

        val primary = runCatching {
            val url = if (ip == null) "https://ipwho.is/" else "https://ipwho.is/$ip"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "RotaNet3D-Classroom/1.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string() ?: return@runCatching null
                val json = JSONObject(body)
                if (!json.optBoolean("success", true)) return@runCatching null

                val resolvedIp = json.optString("ip", ip ?: "")
                val lat = json.optDouble("latitude", Double.NaN)
                val lon = json.optDouble("longitude", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) return@runCatching null

                val conn = json.optJSONObject("connection")
                val geo = GeoPoint(
                    latitude = lat,
                    longitude = lon,
                    city = json.optString("city", ""),
                    region = json.optString("region_code", ""),
                    country = json.optString("country", ""),
                    countryCode = json.optString("country_code", ""),
                    isp = conn?.optString("isp", "") ?: "",
                    asn = conn?.optInt("asn", 0)?.takeIf { it > 0 }?.let { "AS$it" } ?: "",
                    org = conn?.optString("org", "") ?: "",
                    domain = conn?.optString("domain", "") ?: ""
                )
                resolvedIp to geo
            }
        }.getOrNull()

        val result = if (primary != null && (primary.second.isp.isNotBlank() || primary.second.org.isNotBlank())) {
            primary
        } else {
            fetchIpInfoFallback(ip) ?: primary
        }

        if (result != null) {
            geoCache[cacheKey] = result.second
            if (result.first.isNotBlank()) geoCache[result.first] = result.second
        }
        return result
    }

    private fun fetchIpInfoFallback(ip: String?): Pair<String, GeoPoint>? {
        return runCatching {
            val url = if (ip == null) "https://ipinfo.io/json" else "https://ipinfo.io/$ip/json"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "RotaNet3D/1.0")
                .build()
            val shortClient = httpClient.newBuilder()
                .connectTimeout(2500, TimeUnit.MILLISECONDS)
                .readTimeout(2500, TimeUnit.MILLISECONDS)
                .build()
            shortClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val body = resp.body?.string() ?: return@runCatching null
                val json = JSONObject(body)
                if (json.optBoolean("bogon", false)) return@runCatching null
                val resolvedIp = json.optString("ip", ip ?: "")
                val locParts = json.optString("loc", "").split(",")
                val lat = locParts.getOrNull(0)?.toDoubleOrNull() ?: return@runCatching null
                val lon = locParts.getOrNull(1)?.toDoubleOrNull() ?: return@runCatching null
                val rawOrg = json.optString("org", "").trim()
                val asn = rawOrg.substringBefore(" ").takeIf { it.startsWith("AS") }.orEmpty()
                val orgName = if (asn.isNotBlank()) rawOrg.removePrefix(asn).trim() else rawOrg
                val hostname = json.optString("hostname", "").trim()
                resolvedIp to GeoPoint(
                    latitude = lat,
                    longitude = lon,
                    city = json.optString("city", ""),
                    region = json.optString("region", ""),
                    country = json.optString("country", ""),
                    countryCode = json.optString("country", ""),
                    isp = orgName,
                    asn = asn,
                    org = orgName,
                    domain = hostname
                )
            }
        }.getOrNull()
    }

    private fun buildEstimatedBackboneHops(
        origin: GeoPoint,
        dest: GeoPoint,
        totalRtt: Double,
        startHopNum: Int
    ): List<TraceHop> {
        val distKm = haversineKm(origin.latitude, origin.longitude, dest.latitude, dest.longitude)
        if (distKm < 120.0) {
            val midGeo = interpolateGeo(origin, dest, 0.5).copy(
                city = origin.city.ifBlank { "IXP Regional" },
                country = origin.country,
                countryCode = origin.countryCode,
                isp = "Operadora / IXP Metropolitana"
            )
            return listOf(
                TraceHop(
                    hopNumber = startHopNum,
                    ip = "100.64.0.1 (Estimado)",
                    hostname = "ixp-metropolitano.backbone",
                    rttMs = (totalRtt * 0.45).coerceAtLeast(2.0),
                    geo = midGeo,
                    isRealIcmp = false,
                    ttlAtHop = startHopNum,
                    roleLabel = "R$startHopNum = ${midGeo.city} (Backbone)",
                    protocolUsed = "IPv4 / MPLS Backbone",
                    protocols = listOf("ICMP*", "IPv4"),
                    realDeviceName = "Backbone ${midGeo.city} (${midGeo.isp})",
                    deviceIdentifier = "IP 100.64.0.1 • MPLS"
                )
            )
        }

        // Pick 2 intermediate waypoints along great circle, snapping near real IXP hubs if close
        val fractions = listOf(0.32, 0.68)
        return fractions.mapIndexed { idx, frac ->
            val rawMid = interpolateGeo(origin, dest, frac)
            val nearestIxp = knownIxpHubs.minByOrNull {
                haversineKm(rawMid.latitude, rawMid.longitude, it.geo.latitude, it.geo.longitude)
            }
            val useIxp = nearestIxp != null &&
                haversineKm(rawMid.latitude, rawMid.longitude, nearestIxp.geo.latitude, nearestIxp.geo.longitude) < 1500.0

            val geo = if (useIxp) {
                nearestIxp!!.geo
            } else {
                rawMid.copy(
                    city = "Nó Backbone #${idx + 1}",
                    isp = "Rota Submarina / Fibra Internacional"
                )
            }
            val label = if (useIxp) nearestIxp!!.name else "Backbone Internacional #${idx + 1}"
            val hopIp = if (useIxp) "${nearestIxp!!.ipHint}*" else "198.18.${idx + 1}.1*"
            val cityOrTag = if (useIxp) "${nearestIxp!!.geo.city} (IXP)" else "Backbone #${idx + 1}"
            val ixpId = listOfNotNull(
                "IP ${hopIp.removeSuffix("*")}",
                geo.asn.takeIf { it.isNotBlank() }
            ).joinToString(" • ")

            TraceHop(
                hopNumber = startHopNum + idx,
                ip = hopIp,
                hostname = label,
                rttMs = (totalRtt * frac).coerceAtLeast(4.0),
                geo = geo,
                isRealIcmp = false,
                ttlAtHop = startHopNum + idx,
                roleLabel = "R${startHopNum + idx} = $cityOrTag",
                protocolUsed = "IPv4 / BGP Roteamento",
                protocols = listOf("ICMP*", "IPv4"),
                realDeviceName = label,
                deviceIdentifier = ixpId
            )
        }
    }

    private fun buildDestProtocols(port: Int, isRawIp: Boolean): List<String> {
        val list = mutableListOf("TCP", "ICMP", "IPv4")
        if (port == 443) list.add("TLS/HTTPS") else if (port == 80) list.add("HTTP")
        if (!isRawIp) list.add("UDP/DNS")
        return list
    }

    suspend fun probeSingleHopPing(ip: String, port: Int = 443): Pair<Double?, String> =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            val cleanIp = ip.removeSuffix("*").substringBefore(" ").trim()
            if (cleanIp.startsWith("100.64.") || cleanIp.startsWith("198.18.")) {
                return@withContext null to "Nó backbone estimado (NAT local ocultou ICMP)"
            }
            val icmpMs = runDirectPing(cleanIp)
            if (icmpMs != null) {
                return@withContext icmpMs to "ICMP Echo Reply ao vivo"
            }
            val tcpMs = measureTcpConnectOnly(cleanIp, port)
            if (tcpMs != null) {
                return@withContext tcpMs to "TCP/$port SYN-ACK (ICMP filtrado)"
            }
            null to "Timeout (Firewall/ICMP bloqueado)"
        }

    private fun interpolateGeo(a: GeoPoint, b: GeoPoint, t: Double): GeoPoint {
        val points = WorldMapGeometry.interpolateGreatCircle(a.latitude, a.longitude, b.latitude, b.longitude, 10)
        val idx = (t * 10).toInt().coerceIn(0, 10)
        val (lat, lon) = points[idx]
        return GeoPoint(latitude = lat, longitude = lon)
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = (lat2 - lat1) * PI / 180.0
        val dLon = (lon2 - lon1) * PI / 180.0
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1 * PI / 180.0) * cos(lat2 * PI / 180.0) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    private fun isPrivateIp(ip: String): Boolean {
        return ip.startsWith("10.") ||
            ip.startsWith("192.168.") ||
            ip.startsWith("127.") ||
            (ip.startsWith("172.") && (ip.split(".").getOrNull(1)?.toIntOrNull() in 16..31))
    }

    private fun isCgnatIp(ip: String): Boolean {
        val parts = ip.split(".")
        val a = parts.getOrNull(0)?.toIntOrNull() ?: return false
        val b = parts.getOrNull(1)?.toIntOrNull() ?: return false
        return a == 100 && b in 64..127
    }

    private fun detectConnectionType(): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return "Rede Ativa"
        val network = cm.activeNetwork ?: return "Sem Conexão"
        val caps = cm.getNetworkCapabilities(network) ?: return "Rede Ativa"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Dados Móveis (4G/5G)"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Rede Ativa"
        }
    }

    private fun detectLocalIpv4AndInterface(): Pair<String, String> {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1" to ""
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in intf.inetAddresses) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        addr.hostAddress?.let { return it to intf.name.orEmpty() }
                    }
                }
            }
            "127.0.0.1" to ""
        } catch (_: Exception) {
            "127.0.0.1" to ""
        }
    }

    private data class ActiveNetworkDetails(
        val interfaceName: String = "",
        val gatewayIp: String = "",
        val gatewayMac: String = "",
        val gatewayDeviceName: String = "",
        val wifiSsid: String = "",
        val dnsServers: List<String> = emptyList()
    )

    @SuppressLint("HardwareIds")
    private fun readRealAndroidDeviceIdentity(interfaceName: String): Pair<String, String> {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        val model = Build.MODEL.orEmpty().trim()
        val deviceCode = Build.DEVICE.orEmpty().trim()

        val osDeviceName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
            runCatching {
                Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)
            }.getOrNull()?.trim().orEmpty()
        } else ""

        val modelLabel = when {
            model.isBlank() -> manufacturer.ifBlank { "Android" }
            manufacturer.isBlank() -> model
            model.startsWith(manufacturer, ignoreCase = true) -> model
            else -> "$manufacturer $model"
        }

        val realName = when {
            osDeviceName.isNotBlank() && !osDeviceName.equals(model, ignoreCase = true) && !osDeviceName.equals(modelLabel, ignoreCase = true) ->
                "$osDeviceName ($model)"
            else -> modelLabel
        }

        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()
        val shortId = when {
            androidId.isNotBlank() -> "ID-${androidId.take(6).uppercase()}"
            deviceCode.isNotBlank() -> "DEV-${deviceCode.uppercase()}"
            else -> ""
        }

        val identifier = listOfNotNull(
            model.takeIf { it.isNotBlank() },
            interfaceName.takeIf { it.isNotBlank() },
            shortId.takeIf { it.isNotBlank() }
        ).joinToString(" • ")

        return realName to identifier
    }

    @Suppress("DEPRECATION")
    private fun readActiveNetworkDetails(
        fallbackInterface: String,
        locationGranted: Boolean,
        probeGatewayHttp: Boolean = false
    ): ActiveNetworkDetails {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNet = cm?.activeNetwork
        val linkProps = activeNet?.let { runCatching { cm.getLinkProperties(it) }.getOrNull() }
        val caps = activeNet?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }

        val iface = linkProps?.interfaceName?.takeIf { it.isNotBlank() } ?: fallbackInterface
        val dnsList = linkProps?.dnsServers?.mapNotNull { it.hostAddress }?.distinct().orEmpty()

        var gatewayIp = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress
            ?: linkProps?.routes
                ?.firstOrNull { it.gateway is Inet4Address && it.gateway?.hostAddress != "0.0.0.0" }
                ?.gateway?.hostAddress
                .orEmpty()

        var ssid = ""
        var bssid = ""
        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        if (isWifi) {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val wifiInfo = runCatching { wm?.connectionInfo }.getOrNull()
            if (locationGranted && wifiInfo != null) {
                val rawSsid = wifiInfo.ssid?.trim()?.removeSurrounding("\"").orEmpty()
                if (rawSsid.isNotBlank() && !rawSsid.equals("<unknown ssid>", ignoreCase = true)) {
                    ssid = rawSsid
                }
                val rawBssid = wifiInfo.bssid?.trim().orEmpty()
                if (rawBssid.isNotBlank() &&
                    rawBssid != "02:00:00:00:00:00" &&
                    rawBssid != "00:00:00:00:00:00"
                ) {
                    bssid = rawBssid.uppercase()
                }
            }
            if (gatewayIp.isBlank()) {
                val dhcpGw = runCatching { wm?.dhcpInfo?.gateway ?: 0 }.getOrDefault(0)
                if (dhcpGw != 0) {
                    gatewayIp = formatLittleEndianIpv4(dhcpGw)
                }
            }
        }

        if (bssid.isBlank() && gatewayIp.isNotBlank()) {
            bssid = lookupArpMacForIp(gatewayIp).orEmpty()
        }

        val vendor = bssid.takeIf { it.isNotBlank() }?.let { lookupRouterVendorFromMac(it) }
        val probedModel = if (gatewayIp.isNotBlank()) {
            gatewayModelCache[gatewayIp] ?: if (probeGatewayHttp) {
                probeGatewayModelName(gatewayIp)?.also { gatewayModelCache[gatewayIp] = it }
            } else null
        } else null
        val gatewayName = when {
            !probedModel.isNullOrBlank() && vendor != null && !probedModel.contains(vendor, ignoreCase = true) ->
                "Roteador $vendor $probedModel"
            !probedModel.isNullOrBlank() -> "Roteador $probedModel"
            vendor != null -> "Roteador $vendor ($gatewayIp)"
            gatewayIp.isNotBlank() -> "Gateway / Roteador ($gatewayIp)"
            else -> ""
        }

        return ActiveNetworkDetails(
            interfaceName = iface,
            gatewayIp = gatewayIp,
            gatewayMac = bssid,
            gatewayDeviceName = gatewayName,
            wifiSsid = ssid,
            dnsServers = dnsList
        )
    }

    private fun buildGatewayIdentifier(gwIp: String, telemetry: DeviceTelemetry): String {
        return listOfNotNull(
            telemetry.gatewayMac.takeIf { it.isNotBlank() }?.let { "MAC $it" },
            "IP $gwIp",
            telemetry.networkInterface.takeIf { it.isNotBlank() }
        ).joinToString(" • ")
    }

    private fun formatLittleEndianIpv4(addr: Int): String {
        return "${addr and 0xff}.${(addr shr 8) and 0xff}.${(addr shr 16) and 0xff}.${(addr shr 24) and 0xff}"
    }

    private fun lookupArpMacForIp(targetIp: String): String? {
        return try {
            java.io.File("/proc/net/arp").takeIf { it.canRead() }?.useLines { lines ->
                lines.drop(1).firstNotNullOfOrNull { line ->
                    val cols = line.trim().split(Regex("\\s+"))
                    if (cols.size >= 4 && cols[0] == targetIp && cols[3] != "00:00:00:00:00:00") {
                        cols[3].uppercase()
                    } else null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun probeGatewayModelName(gatewayIp: String): String? {
        if (!isPrivateIp(gatewayIp)) return null
        return runCatching {
            val probeClient = httpClient.newBuilder()
                .connectTimeout(650, TimeUnit.MILLISECONDS)
                .readTimeout(650, TimeUnit.MILLISECONDS)
                .followRedirects(false)
                .build()
            val req = Request.Builder()
                .url("http://$gatewayIp/")
                .header("User-Agent", "RotaNet3D/1.0")
                .build()
            probeClient.newCall(req).execute().use { resp ->
                val serverHdr = resp.header("Server").orEmpty().trim()
                val rawBody = resp.body?.string().orEmpty().take(4096)
                val title = Regex("<title[^>]*>([^<]{2,64})</title>", RegexOption.IGNORE_CASE)
                    .find(rawBody)?.groupValues?.get(1)
                    ?.replace(Regex("\\s+"), " ")
                    ?.trim()
                    .orEmpty()
                val genericTitles = setOf(
                    "login", "log in", "admin", "index", "home", "router", "gateway",
                    "welcome", "error", "401 unauthorized", "403 forbidden", "404 not found",
                    "document", "page", "untitled"
                )
                val cleanTitle = title.takeIf {
                    it.isNotBlank() &&
                        it.lowercase() !in genericTitles &&
                        !it.startsWith("http", ignoreCase = true)
                }
                val cleanServer = serverHdr.takeIf {
                    it.isNotBlank() &&
                        !it.equals("httpd", ignoreCase = true) &&
                        !it.equals("webserver", ignoreCase = true) &&
                        !it.equals("lighttpd", ignoreCase = true) &&
                        !it.equals("nginx", ignoreCase = true) &&
                        !it.equals("apache", ignoreCase = true) &&
                        it.length in 3..32
                }
                cleanTitle ?: cleanServer
            }
        }.getOrNull()
    }

    private fun lookupRouterVendorFromMac(mac: String): String? {
        val prefix = mac.uppercase().replace("-", ":").take(8)
        return when (prefix) {
            "50:C7:BF", "C0:25:E9", "B0:BE:76", "98:DA:C4", "EC:08:6B", "18:D6:C7", "F4:F2:6D", "70:4F:57", "E8:DE:27", "54:AF:97", "30:B5:C2", "1C:3B:F3" -> "TP-Link"
            "00:1A:3F", "64:6E:6C", "78:32:1B", "38:22:D6", "B8:EC:A3", "C4:71:54", "E0:0C:E5" -> "Intelbras"
            "00:E0:FC", "28:6E:D4", "48:46:FB", "54:89:98", "70:72:3C", "E4:68:A3", "F8:98:B9", "88:CF:98", "D0:3E:5C", "04:FE:8D" -> "Huawei"
            "20:89:86", "34:E0:CF", "4C:09:B4", "74:B5:7E", "9C:D2:4B", "D4:72:26", "E0:19:54", "00:1E:73", "DC:02:8E" -> "ZTE"
            "00:0A:C2", "30:7B:AC", "74:9D:79", "C8:50:CE", "B0:8B:92", "F0:23:B9" -> "FiberHome"
            "4C:5E:0C", "64:D1:54", "CC:2D:E0", "D4:CA:6D", "E4:8D:8C", "B8:69:F4", "74:4D:28", "08:55:31" -> "MikroTik"
            "04:18:D6", "18:E8:29", "24:A4:3C", "78:8A:20", "F0:9F:C2", "80:2A:A8", "74:AC:B9" -> "Ubiquiti"
            "00:1B:11", "1C:7E:E5", "90:94:E4", "C8:BE:19", "B8:A3:86", "28:10:7B" -> "D-Link"
            "04:92:26", "2C:FD:A1", "50:46:5D", "AC:9E:17", "10:7B:44", "60:45:CB" -> "Asus"
            "08:10:79", "C8:3A:35", "D8:32:14", "50:2B:73", "CC:2D:21" -> "Tenda"
            "18:35:D1", "34:8A:AE", "7C:B7:33", "A0:1B:29", "E8:F1:B0", "24:7F:20", "68:15:90" -> "Sagemcom"
            "00:1D:CE", "20:0C:C8", "58:23:8C", "C4:EA:1D", "A4:B1:E9", "88:F7:C7" -> "Technicolor"
            "00:00:0C", "00:1B:54", "1C:E6:C7", "68:BC:0C", "00:1A:A1", "F4:CF:E2" -> "Cisco"
            "18:A6:F7", "50:3E:AA", "9C:A2:F4", "34:60:F9" -> "Mercusys"
            "00:19:C7", "3C:FA:43", "84:2B:2B", "B4:82:FE", "E4:4F:5F" -> "Nokia"
            "00:15:A2", "00:26:5B", "40:5D:82", "B8:B9:4E", "D4:B7:61" -> "Arris"
            "00:13:46", "00:1E:2A", "20:4E:7F", "A0:21:B7", "E0:91:F5" -> "Netgear"
            "00:18:F8", "20:AA:4B", "58:6D:8F", "C0:56:27" -> "Linksys"
            "28:6C:07", "34:CE:00", "64:09:80", "7C:49:EB", "8C:BE:BE" -> "Xiaomi"
            "00:1B:63", "70:11:24", "D4:9A:20" -> "Apple"
            "00:0C:F6", "00:1E:4A", "18:68:CB", "80:69:1A" -> "MitraStar"
            "00:24:D1", "54:65:DE", "70:85:C2", "F8:63:94" -> "Humax"
            "00:0E:50", "88:E0:F3", "DC:39:79" -> "Juniper"
            "00:09:0F", "08:5B:0E", "90:6C:AC" -> "Fortinet"
            else -> null
        }
    }

    @SuppressLint("MissingPermission")
    private fun getLastKnownLocationSafe(): Location? {
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            providers.mapNotNull { provider ->
                runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
            }.maxByOrNull { it.time }
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun reverseGeocodeCitySafe(lat: Double, lon: Double): String? {
        return try {
            val geocoder = android.location.Geocoder(context, java.util.Locale("pt", "BR"))
            val results = geocoder.getFromLocation(lat, lon, 1)
            val addr = results?.firstOrNull()
            addr?.locality?.takeIf { it.isNotBlank() }
                ?: addr?.subAdminArea?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }
}
