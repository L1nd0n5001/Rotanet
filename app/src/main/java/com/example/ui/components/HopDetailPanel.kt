package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NetworkPing
import androidx.compose.material.icons.filled.Router
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DnsInspection
import com.example.model.TraceHop
import com.example.model.TransportInspection
import com.example.ui.theme.AmberPacket
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.IceWhite
import com.example.ui.theme.IndigoNode
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.SubtleDivider

@Composable
fun HopDetailPanel(
    hop: TraceHop,
    hopIndex: Int,
    totalHops: Int,
    dns: DnsInspection?,
    transport: TransportInspection?,
    trackCameraOnSelection: Boolean,
    onToggleCameraTracking: () -> Unit,
    onPingHop: () -> Unit,
    onPrevHop: () -> Unit,
    onNextHop: () -> Unit,
    onOpenGoogleMaps: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    showCameraTracking: Boolean = true,
    onInspectPdu: (() -> Unit)? = null,
    gatewayIp: String = "",
    wifiSsid: String = "",
    deviceDisplayName: String = "",
    destinationServiceName: String = ""
) {
    val accent = when {
        hop.isOrigin -> EmeraldLive
        hop.isDestination -> ElectricCoral
        !hop.isRealIcmp -> AmberPacket
        else -> CyberCyan
    }

    val displayedPingMs = hop.livePingMs ?: hop.rttMs
    val pingText = displayedPingMs?.let { "${"%.1f".format(it)} ms" } ?: "Filtrado"

    Surface(
        color = MidnightSurface.copy(alpha = 0.97f),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 16.dp, bottomEnd = 16.dp),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.85f)),
        shadowElevation = 12.dp,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
            .testTag("hop_detail_panel")
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            // Header: Node badge, role, hop steppers, and close button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.22f))
                    ) {
                        Text(
                            text = when {
                                hop.isOrigin -> "O"
                                hop.isDestination -> "D"
                                else -> "#${hop.hopNumber}"
                            },
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = accent
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    val componentTitle = com.example.model.formatPacketTracerComponentName(
                        hop = hop,
                        index = hopIndex,
                        lastIndex = (totalHops - 1).coerceAtLeast(0),
                        deviceName = deviceDisplayName.ifBlank { hop.realDeviceName.ifBlank { "Celular J6 • Aluno" } },
                        destinationServiceName = destinationServiceName,
                        gatewayIp = gatewayIp
                    )
                    val componentSubtitle = com.example.model.formatComponentRoleSubtitle(
                        hop = hop,
                        wifiSsid = wifiSsid,
                        gatewayIp = gatewayIp,
                        destinationServiceName = destinationServiceName
                    )
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = componentTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = IceWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "$componentSubtitle • Salto ${hopIndex + 1}/$totalHops",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Hop stepper & close
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onPrevHop,
                        enabled = hopIndex > 0,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("hop_detail_prev")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Salto anterior",
                            tint = if (hopIndex > 0) IceWhite else MutedSteel.copy(alpha = 0.35f)
                        )
                    }
                    IconButton(
                        onClick = onNextHop,
                        enabled = hopIndex < totalHops - 1,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("hop_detail_next")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Próximo salto",
                            tint = if (hopIndex < totalHops - 1) IceWhite else MutedSteel.copy(alpha = 0.35f)
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("hop_detail_close")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Fechar painel de detalhes",
                            tint = MutedSteel
                        )
                    }
                }
            }

            HorizontalDivider(color = SubtleDivider, modifier = Modifier.padding(vertical = 8.dp))

            // Primary Telemetry Row: IP Address + Ping RTT
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = ElevatedSlate,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CardBorderBlue),
                    modifier = Modifier.weight(1.25f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "DISPOSITIVO & IDENTIFICADOR REAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSteel,
                            fontSize = 9.5.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = hop.realDeviceName.ifBlank { hop.hostname },
                            style = MaterialTheme.typography.labelLarge,
                            color = IceWhite,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = hop.deviceIdentifier.ifBlank { hop.ip },
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = accent,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("hop_detail_ip")
                        )
                        if (hop.deviceIdentifier.isNotBlank() && !hop.deviceIdentifier.contains(hop.ip)) {
                            Text(
                                text = "IP: ${hop.ip}",
                                fontFamily = JetBrainsMonoFamily,
                                color = MutedSteel,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Surface(
                    color = ElevatedSlate,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CardBorderBlue),
                    modifier = Modifier.weight(0.75f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "PING (RTT)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSteel,
                            fontSize = 10.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = pingText,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = EmeraldLive,
                            modifier = Modifier.testTag("hop_detail_ping")
                        )
                        Text(
                            text = if (hop.isRealIcmp) "Medição real" else "Estimado NAT",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hop.isRealIcmp) CyberCyan else AmberPacket,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Simplified meaning of this IP / router / service for students
            Surface(
                color = accent.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hop_detail_meaning")
            ) {
                Text(
                    text = com.example.model.friendlyHopMeaning(hop, dns, transport),
                    style = MaterialTheme.typography.bodyMedium,
                    color = IceWhite,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(10.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Protocol Chips Section (TCP, UDP, ICMP, TLS, etc.)
            Text(
                text = "PROTOCOLOS ATIVOS NESTE SALTO",
                style = MaterialTheme.typography.labelSmall,
                color = MutedSteel,
                fontSize = 10.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                hop.protocols.forEach { proto ->
                    val chipColor = protocolColor(proto)
                    Surface(
                        color = chipColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, chipColor.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = proto,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = chipColor,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Educational packet behavior summary at this hop
            Surface(
                color = ElevatedSlate.copy(alpha = 0.7f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, CardBorderBlue)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Router,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = hop.protocolUsed,
                            style = MaterialTheme.typography.labelSmall,
                            color = IceWhite
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = buildHopLessonSummary(hop, dns, transport),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedSteel,
                        fontSize = 12.sp
                    )
                    if (!hop.livePingNote.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Sonda ao vivo: ${hop.livePingNote}",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberCyan
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Location & ISP details
            hop.geo?.let { geo ->
                TelemetryRow(
                    "Localização",
                    "${geo.displayLocation} (${"%.3f".format(geo.latitude)}, ${"%.3f".format(geo.longitude)})"
                )
                if (geo.isp.isNotBlank() || geo.asn.isNotBlank()) {
                    TelemetryRow(
                        "Operadora / AS",
                        listOfNotNull(geo.isp.takeIf { it.isNotBlank() }, geo.asn.takeIf { it.isNotBlank() }).joinToString(" • ")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Actions Row: Live Ping + Real-Time Map Camera Tracking + Open Google Maps
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onPingHop,
                    enabled = !hop.isPingingLive,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberCyan,
                        contentColor = DeepSpaceNavy
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(44.dp)
                        .testTag("hop_detail_ping_button")
                ) {
                    if (hop.isPingingLive) {
                        CircularProgressIndicator(
                            color = DeepSpaceNavy,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.NetworkPing,
                            contentDescription = "Testar ping agora",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (hop.isPingingLive) "Pingando..." else "Pingar Nó",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }

                if (showCameraTracking) {
                    FilterChip(
                        selected = trackCameraOnSelection,
                        onClick = onToggleCameraTracking,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.GpsFixed,
                                contentDescription = "Rastrear nó no mapa em tempo real",
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        label = {
                            Text(
                                text = "Rastrear",
                                fontSize = 11.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = ElevatedSlate,
                            labelColor = MutedSteel,
                            selectedContainerColor = EmeraldLive.copy(alpha = 0.2f),
                            selectedLabelColor = EmeraldLive,
                            selectedLeadingIconColor = EmeraldLive
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = trackCameraOnSelection,
                            borderColor = CardBorderBlue,
                            selectedBorderColor = EmeraldLive
                        ),
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("hop_detail_track_toggle")
                    )
                } else if (onInspectPdu != null) {
                    OutlinedButton(
                        onClick = onInspectPdu,
                        border = BorderStroke(1.dp, IndigoNode),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("hop_detail_inspect_pdu")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Layers,
                            contentDescription = "Inspecionar PDU e camadas OSI",
                            tint = IndigoNode,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PDU/OSI", color = IndigoNode, fontSize = 11.sp)
                    }
                }

                if (hop.geo != null) {
                    OutlinedButton(
                        onClick = onOpenGoogleMaps,
                        border = BorderStroke(1.dp, CardBorderBlue),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("hop_detail_maps_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Map,
                            contentDescription = "Abrir nó no Google Maps",
                            tint = CyberCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Maps", color = CyberCyan, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

private fun protocolColor(protocol: String): Color {
    val upper = protocol.uppercase()
    return when {
        upper.contains("TCP") -> CyberCyan
        upper.contains("UDP") || upper.contains("DNS") -> IndigoNode
        upper.contains("ICMP") -> AmberPacket
        upper.contains("TLS") || upper.contains("HTTPS") -> EmeraldLive
        upper.contains("HTTP") -> ElectricCoral
        else -> IceWhite
    }
}

private fun buildHopLessonSummary(
    hop: TraceHop,
    dns: DnsInspection?,
    transport: TransportInspection?
): String {
    return when {
        hop.isOrigin -> {
            val dnsInfo = if (dns != null && !dns.isRawIpInput) {
                "Primeiro consultou o DNS (UDP/53) para resolver '${dns.host}' -> ${dns.primaryIp}. "
            } else ""
            "${dnsInfo}O dispositivo encapsulou o pacote com TTL=64 e enviou pela interface local até o primeiro roteador."
        }
        hop.isDestination -> {
            val portInfo = transport?.let {
                "Porta TCP/${it.port}" + (it.tlsVersion?.let { tls -> " com $tls" } ?: "") +
                    (it.httpStatusCode?.let { code -> " (HTTP $code)" } ?: "")
            } ?: "Porta de destino"
            "O pacote chegou ao servidor final ($portInfo). O servidor respondeu ao ping/handshake mantendo o IP de destino original intacto."
        }
        !hop.isRealIcmp -> {
            "Salto estimado em backbone regional porque o firewall/NAT local ocultou respostas ICMP Time Exceeded intermediárias. Na Internet real, roteadores BGP trocam quadros MAC e decrementam TTL."
        }
        else -> {
            "Este roteador recebeu o pacote, decrementou o TTL para ${hop.ttlAtHop} (chegando a 0 na sonda) e devolveu ICMP Time Exceeded revelando seu IP."
        }
    }
}
