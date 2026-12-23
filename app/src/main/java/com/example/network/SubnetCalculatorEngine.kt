package com.example.network

import com.example.model.Ipv6AnalysisResult
import com.example.model.SubnetCalculationResult
import kotlin.math.pow

/**
 * Pure Kotlin IPv4 CIDR & IPv6 analysis engine (RFC 4632 / RFC 4291).
 */
object SubnetCalculatorEngine {

    fun calculateIpv4Subnet(rawInput: String): Result<SubnetCalculationResult> {
        val cleaned = rawInput.trim().substringBefore(" ")
        if (cleaned.isBlank()) {
            return Result.failure(IllegalArgumentException("Informe um IP/CIDR (ex: 192.168.1.25/24)."))
        }

        val ipPart: String
        val prefix: Int
        if (cleaned.contains("/")) {
            val parts = cleaned.split("/")
            if (parts.size != 2) {
                return Result.failure(IllegalArgumentException("Formato inválido. Use IP/máscara (ex: 10.0.0.1/24)."))
            }
            ipPart = parts[0].trim()
            val maskToken = parts[1].trim()
            prefix = maskToken.toIntOrNull()
                ?: dottedMaskToPrefix(maskToken)
                ?: return Result.failure(IllegalArgumentException("Prefixo ou máscara inválida: $maskToken"))
        } else {
            ipPart = cleaned
            prefix = 24
        }

        if (prefix !in 0..32) {
            return Result.failure(IllegalArgumentException("Prefixo IPv4 deve estar entre /0 e /32."))
        }

        val ipInt = parseIpv4ToLong(ipPart)
            ?: return Result.failure(IllegalArgumentException("Endereço IPv4 inválido: $ipPart"))

        val maskLong = if (prefix == 0) 0L else ((0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL)
        val wildcardLong = maskLong.inv() and 0xFFFFFFFFL
        val networkLong = ipInt and maskLong
        val broadcastLong = networkLong or wildcardLong

        val totalAddresses = if (prefix == 0) 4294967296L else (1L shl (32 - prefix))
        val usableHosts: Long
        val firstUsable: String
        val lastUsable: String
        when (prefix) {
            32 -> {
                usableHosts = 1L
                firstUsable = formatIpv4(networkLong)
                lastUsable = formatIpv4(networkLong)
            }
            31 -> {
                usableHosts = 2L
                firstUsable = formatIpv4(networkLong)
                lastUsable = formatIpv4(broadcastLong)
            }
            else -> {
                usableHosts = (totalAddresses - 2L).coerceAtLeast(0L)
                firstUsable = formatIpv4(networkLong + 1L)
                lastUsable = formatIpv4(broadcastLong - 1L)
            }
        }

        val firstOctet = ((ipInt shr 24) and 0xFFL).toInt()
        val secondOctet = ((ipInt shr 16) and 0xFFL).toInt()

        val ipClass = when {
            firstOctet in 0..127 -> "Classe A"
            firstOctet in 128..191 -> "Classe B"
            firstOctet in 192..223 -> "Classe C"
            firstOctet in 224..239 -> "Classe D (Multicast)"
            else -> "Classe E (Reservado)"
        }

        val scope = classifyIpv4Scope(firstOctet, secondOctet)
        val ipBinary = toBinaryOctets(ipInt)
        val maskBinary = toBinaryOctets(maskLong)

        val note = when (prefix) {
            32 -> "Host route (/32): representa um único endereço IP exato (comum em rotas BGP/loopback)."
            31 -> "Link ponto-a-ponto RFC 3021 (/31): ambos os endereços são utilizáveis entre dois roteadores."
            24 -> "Sub-rede padrão residencial/corporativa (/24) com 254 hosts utilizáveis."
            in 0..15 -> "Super-rede ampla (/$prefix): recomenda-se segmentar com VLANs para conter domínio de broadcast."
            else -> "Sub-rede /$prefix comporta $usableHosts dispositivos entre $firstUsable e $lastUsable."
        }

        val recommendation = when {
            scope.startsWith("CGNAT") -> "Sua rede está sob CGNAT (RFC 6598). Port forwarding IPv4 não funciona; prefira IPv6 ou VPN/túnel."
            prefix <= 16 -> "Evite grandes redes planas sem segmentação; aplique VLANs e ACLs entre setores."
            prefix in 25..30 -> "Ótimo tamanho para links dedicados, DMZs ou VLANs de gerência com menor superfície lateral."
            else -> "Documente gateway, faixa DHCP e reservas estáticas dentro de $firstUsable–$lastUsable."
        }

        return Result.success(
            SubnetCalculationResult(
                input = "$ipPart/$prefix",
                ipAddress = formatIpv4(ipInt),
                prefixLength = prefix,
                subnetMask = formatIpv4(maskLong),
                wildcardMask = formatIpv4(wildcardLong),
                networkAddress = formatIpv4(networkLong),
                broadcastAddress = formatIpv4(broadcastLong),
                firstUsableHost = firstUsable,
                lastUsableHost = lastUsable,
                totalAddresses = totalAddresses,
                usableHosts = usableHosts,
                ipClass = ipClass,
                scope = scope,
                ipBinary = ipBinary,
                maskBinary = maskBinary,
                ipv6SuggestedPrefix = "::ffff:${formatIpv4(ipInt)}",
                technicalNote = note,
                recommendation = recommendation
            )
        )
    }

    fun analyzeIpv6(rawInput: String): Result<Ipv6AnalysisResult> {
        val cleaned = rawInput.trim().lowercase()
        if (cleaned.isBlank() || !cleaned.contains(":")) {
            return Result.failure(IllegalArgumentException("Informe um endereço IPv6 válido (ex: 2804:14c::1/64)."))
        }

        val addrPart: String
        val prefix: Int
        if (cleaned.contains("/")) {
            val parts = cleaned.split("/")
            if (parts.size != 2) {
                return Result.failure(IllegalArgumentException("Formato IPv6/prefixo inválido."))
            }
            addrPart = parts[0].substringBefore("%")
            prefix = parts[1].toIntOrNull()?.takeIf { it in 0..128 }
                ?: return Result.failure(IllegalArgumentException("Prefixo IPv6 deve estar entre /0 e /128."))
        } else {
            addrPart = cleaned.substringBefore("%")
            prefix = 64
        }

        val hextets = expandIpv6ToHextets(addrPart)
            ?: return Result.failure(IllegalArgumentException("Endereço IPv6 malformado: $addrPart"))

        val expanded = hextets.joinToString(":") { it.toString(16).padStart(4, '0') }
        val compressed = compressIpv6Hextets(hextets)

        val first = hextets[0]
        val second = hextets[1]
        val (typeLabel, scopeLabel) = when {
            hextets.all { it == 0 } -> "Não especificado (::)" to "Local / Inicialização"
            hextets.dropLast(1).all { it == 0 } && hextets.last() == 1 -> "Loopback (::1)" to "Somente Host Local"
            (first and 0xFF00) == 0xFF00 -> "Multicast (ff00::/8)" to "Grupo Multicast"
            (first and 0xFFC0) == 0xFE80 -> "Link-Local (fe80::/10)" to "Somente Segmento LAN"
            (first and 0xFE00) == 0xFC00 -> "ULA — Único Local (fc00::/7)" to "Privado Interno (RFC 4193)"
            first == 0x2001 && second == 0x0DB8 -> "Documentação (2001:db8::/32)" to "Exemplo / Laboratório"
            (first and 0xE000) == 0x2000 -> "Global Unicast (2000::/3)" to "Roteável na Internet"
            else -> "Reservado IANA" to "Especial"
        }

        val subnetsAt64 = if (prefix <= 64) {
            val exp = 64 - prefix
            if (exp >= 32) "2^$exp sub-redes /64"
            else "${2.0.pow(exp.toDouble()).toLong()} sub-redes /64"
        } else {
            "Sub-rede menor que /64 (SLAAC pode falhar)"
        }

        val note = when {
            prefix == 64 -> "Tamanho padrão SLAAC (RFC 4862) para uma rede LAN com 2^64 endereços de interface."
            prefix == 56 -> "Prefixo típico entregue por operadoras residenciais: permite 256 VLANs /64."
            prefix == 48 -> "Prefixo corporativo/site: permite 65.536 sub-redes /64 independentes."
            prefix > 64 -> "Prefixos maiores que /64 impedem autoconfiguração SLAAC padrão em clientes Android."
            else -> "Bloco agregador de rede (/$prefix) com $subnetsAt64 disponíveis."
        }

        return Result.success(
            Ipv6AnalysisResult(
                input = "$addrPart/$prefix",
                expanded = expanded,
                compressed = compressed,
                prefixLength = prefix,
                addressType = typeLabel,
                scope = scopeLabel,
                totalSubnetsAt64 = subnetsAt64,
                technicalNote = note
            )
        )
    }

    fun parseIpv4ToLong(ip: String): Long? {
        val parts = ip.trim().split(".")
        if (parts.size != 4) return null
        var result = 0L
        for (part in parts) {
            val value = part.toIntOrNull() ?: return null
            if (value !in 0..255) return null
            result = (result shl 8) or value.toLong()
        }
        return result
    }

    fun formatIpv4(value: Long): String {
        return "${(value shr 24) and 0xFF}.${(value shr 16) and 0xFF}.${(value shr 8) and 0xFF}.${value and 0xFF}"
    }

    private fun dottedMaskToPrefix(mask: String): Int? {
        val maskLong = parseIpv4ToLong(mask) ?: return null
        val bin = maskLong.toString(2).padStart(32, '0')
        if (bin.contains("01")) return null // non-contiguous mask
        return bin.count { it == '1' }
    }

    private fun toBinaryOctets(value: Long): String {
        val bits = value.toString(2).padStart(32, '0')
        return "${bits.substring(0, 8)}.${bits.substring(8, 16)}.${bits.substring(16, 24)}.${bits.substring(24, 32)}"
    }

    private fun classifyIpv4Scope(a: Int, b: Int): String = when {
        a == 10 -> "Privado LAN (RFC 1918 — 10.0.0.0/8)"
        a == 172 && b in 16..31 -> "Privado LAN (RFC 1918 — 172.16.0.0/12)"
        a == 192 && b == 168 -> "Privado LAN (RFC 1918 — 192.168.0.0/16)"
        a == 100 && b in 64..127 -> "CGNAT Operadora (RFC 6598 — 100.64.0.0/10)"
        a == 127 -> "Loopback Local (127.0.0.0/8)"
        a == 169 && b == 254 -> "Link-Local / APIPA (169.254.0.0/16)"
        a in 224..239 -> "Multicast (224.0.0.0/4)"
        a >= 240 -> "Reservado Experimental"
        else -> "Público Roteável na Internet"
    }

    private fun expandIpv6ToHextets(addr: String): IntArray? {
        val doubleColonCount = Regex("::").findAll(addr).count()
        if (doubleColonCount > 1) return null

        val result = if (addr.contains("::")) {
            val sides = addr.split("::", limit = 2)
            val left = if (sides[0].isBlank()) emptyList() else sides[0].split(":")
            val right = if (sides[1].isBlank()) emptyList() else sides[1].split(":")
            val missing = 8 - (left.size + right.size)
            if (missing < 1) return null
            left + List(missing) { "0" } + right
        } else {
            val parts = addr.split(":")
            if (parts.size != 8) return null
            parts
        }

        if (result.size != 8) return null
        val ints = IntArray(8)
        for (i in result.indices) {
            val hex = result[i]
            if (hex.isBlank() || hex.length > 4) return null
            ints[i] = hex.toIntOrNull(16) ?: return null
        }
        return ints
    }

    private fun compressIpv6Hextets(hextets: IntArray): String {
        var bestStart = -1
        var bestLen = 0
        var curStart = -1
        var curLen = 0
        for (i in hextets.indices) {
            if (hextets[i] == 0) {
                if (curStart == -1) curStart = i
                curLen++
                if (curLen > bestLen) {
                    bestStart = curStart
                    bestLen = curLen
                }
            } else {
                curStart = -1
                curLen = 0
            }
        }
        if (bestLen < 2) {
            return hextets.joinToString(":") { it.toString(16) }
        }
        val left = hextets.take(bestStart).joinToString(":") { it.toString(16) }
        val right = hextets.drop(bestStart + bestLen).joinToString(":") { it.toString(16) }
        return "$left::$right"
    }
}
