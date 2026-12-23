package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ProtocolFilter
import com.example.model.TraceHop
import com.example.model.TraceSessionState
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

@Composable
fun PacketJourneyView(
    state: TraceSessionState,
    onSelectHop: (Int) -> Unit,
    onToggleEstimatedBackbone: (Boolean) -> Unit,
    onOpenGoogleMaps: (TraceHop) -> Unit,
    modifier: Modifier = Modifier
) {
    val visibleHops = state.filteredHops

    if (state.dns == null && state.hops.isEmpty() && !state.isTracing) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.Router,
                    contentDescription = null,
                    tint = CyberCyan,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Pronto para demonstrar em aula",
                    style = MaterialTheme.typography.titleMedium,
                    color = IceWhite
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Digite um IP ou URL acima e toque em Rastrear para acompanhar DNS, saltos ICMP/TTL, handshake TCP/TLS e resposta HTTP em tempo real.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSteel
                )
            }
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("packet_journey_list")
    ) {
        // Phase 1: Origin & Permissions
        item {
            PhaseInfoCard(
                stepBadge = "FASE 1",
                title = "Origem do Dispositivo & Permissão",
                icon = Icons.Default.MyLocation,
                accent = EmeraldLive
            ) {
                if (state.telemetry.realDeviceName.isNotBlank()) {
                    TelemetryRow("Dispositivo Real", state.telemetry.realDeviceName)
                }
                if (state.telemetry.deviceIdentifier.isNotBlank()) {
                    TelemetryRow("Identificador", state.telemetry.deviceIdentifier)
                }
                TelemetryRow("Interface", state.telemetry.connectionType)
                TelemetryRow("IP Local (LAN)", state.telemetry.localIp)
                if (state.telemetry.publicIp.isNotBlank()) {
                    TelemetryRow("IP Público (NAT)", state.telemetry.publicIp)
                }
                if (state.telemetry.gatewayDeviceName.isNotBlank()) {
                    TelemetryRow("Roteador Gateway", state.telemetry.gatewayDeviceName)
                }
                if (state.telemetry.systemDnsIps.isNotEmpty()) {
                    TelemetryRow("DNS do Sistema", state.telemetry.systemDnsIps.joinToString(", "))
                }
                TelemetryRow("Localização", state.telemetry.locationSourceLabel)
                state.telemetry.originGeo?.let { geo ->
                    TelemetryRow("Coordenadas", "${"%.4f".format(geo.latitude)}, ${"%.4f".format(geo.longitude)}")
                    TelemetryRow("Cidade / Provedor", "${geo.displayLocation} • ${geo.isp.ifBlank { "Rede Local" }}")
                }
            }
        }

        // Phase 2: DNS Resolution
        state.dns?.let { dns ->
            item {
                PhaseInfoCard(
                    stepBadge = "FASE 2",
                    title = if (dns.isRawIpInput) "IP Direto (DNS Reverso)" else "Resolução DNS (UDP Porta 53)",
                    icon = Icons.Default.Dns,
                    accent = CyberCyan
                ) {
                    TelemetryRow("Alvo Informado", dns.inputTarget)
                    TelemetryRow("Host / Domínio", dns.host)
                    TelemetryRow("IP Principal", dns.primaryIp)
                    if (dns.resolvedIps.size > 1) {
                        TelemetryRow("Todos os IPs", dns.resolvedIps.take(4).joinToString(", "))
                    }
                    TelemetryRow("Tempo DNS", "${dns.durationMs} ms")
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = dns.protocolSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedSteel
                    )
                }
            }
        }

        // NAT Filter Notice + Toggle
        if (state.natFilteredWarning) {
            item {
                Surface(
                    color = AmberPacket.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, AmberPacket.copy(alpha = 0.45f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = "Aviso de NAT",
                                tint = AmberPacket,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Roteador/NAT ocultou saltos ICMP intermediários",
                                style = MaterialTheme.typography.labelLarge,
                                color = AmberPacket
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Em redes móveis, Wi-Fi corporativo ou emuladores, firewalls bloqueiam respostas 'ICMP Time Exceeded'. Ative os saltos backbone estimados para demonstrar o caminho geográfico completo aos alunos.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = IceWhite.copy(alpha = 0.85f)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Exibir saltos backbone estimados",
                                style = MaterialTheme.typography.labelLarge,
                                color = IceWhite
                            )
                            Switch(
                                checked = state.includeEstimatedBackbone,
                                onCheckedChange = onToggleEstimatedBackbone,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = DeepSpaceNavy,
                                    checkedTrackColor = AmberPacket
                                )
                            )
                        }
                    }
                }
            }
        }

        // Phase 3: Hops List
        if (visibleHops.isNotEmpty()) {
            item {
                val filterSuffix = if (state.selectedProtocolFilter != ProtocolFilter.ALL) {
                    " • FILTRO ${state.selectedProtocolFilter.label}"
                } else ""
                Text(
                    text = "FASE 3 • SALTOS DA ROTA (${visibleHops.size} NÓS$filterSuffix)",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.selectedProtocolFilter != ProtocolFilter.ALL) {
                        protocolFilterAccent(state.selectedProtocolFilter)
                    } else CyberCyan,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            itemsIndexed(visibleHops) { idx, hop ->
                val isSelected = state.selectedHopIndex == idx
                val accent = when {
                    hop.isOrigin -> EmeraldLive
                    hop.isDestination -> ElectricCoral
                    !hop.isRealIcmp -> AmberPacket
                    else -> CyberCyan
                }
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) ElevatedSlate else MidnightSurface
                    ),
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) accent else CardBorderBlue
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hop_item_$idx")
                        .clickable { onSelectHop(idx) }
                ) {
                    val componentTitle = com.example.model.formatPacketTracerComponentName(
                        hop = hop,
                        index = idx,
                        lastIndex = visibleHops.lastIndex,
                        deviceName = state.deviceDisplayName,
                        destinationServiceName = state.effectiveDestinationServiceName,
                        gatewayIp = state.telemetry.gatewayIp
                    )
                    val componentSub = com.example.model.formatComponentRoleSubtitle(
                        hop = hop,
                        wifiSsid = state.telemetry.wifiSsid,
                        gatewayIp = state.telemetry.gatewayIp,
                        destinationServiceName = state.effectiveDestinationServiceName
                    )
                    val badgeTag = com.example.model.componentBadgeTag(
                        hop = hop,
                        index = idx,
                        lastIndex = visibleHops.lastIndex,
                        gatewayIp = state.telemetry.gatewayIp
                    )
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = 0.2f))
                                ) {
                                    Text(
                                        text = if (hop.isOrigin) "O" else "${hop.hopNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accent,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = componentTitle,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = IceWhite
                                    )
                                    Text(
                                        text = componentSub,
                                        fontSize = 11.sp,
                                        color = IceWhite.copy(alpha = 0.85f)
                                    )
                                    Text(
                                        text = hop.deviceIdentifier.ifBlank { hop.ip },
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.sp,
                                        color = accent
                                    )
                                }
                            }
                            Surface(
                                color = accent.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = hop.rttMs?.let { "$badgeTag • ${"%.1f".format(it)} ms" } ?: "$badgeTag • TTL ${hop.ttlAtHop}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = com.example.model.friendlyHopMeaning(
                                hop = hop,
                                dns = state.dns,
                                transport = state.transport,
                                destinationServiceName = state.effectiveDestinationServiceName
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = IceWhite.copy(alpha = 0.9f),
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "${hop.hostname} • ${hop.geo?.displayLocation ?: "Localizando..."}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MutedSteel
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                        ) {
                            Text(
                                text = hop.protocolUsed,
                                style = MaterialTheme.typography.labelSmall,
                                color = IndigoNode
                            )
                            if (hop.geo != null) {
                                OutlinedButton(
                                    onClick = { onOpenGoogleMaps(hop) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    border = BorderStroke(1.dp, CardBorderBlue),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Map,
                                        contentDescription = "Abrir no Google Maps",
                                        tint = CyberCyan,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Google Maps",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyberCyan
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Phase 4 & 5: Transport TCP/TLS & HTTP Application Layer
        state.transport?.let { t ->
            item {
                PhaseInfoCard(
                    stepBadge = "FASES 4 & 5",
                    title = "Transporte (TCP/TLS) & Aplicação (${t.protocolLabel})",
                    icon = if (t.isTls) Icons.Default.Lock else Icons.Default.Http,
                    accent = ElectricCoral
                ) {
                    TelemetryRow("Protocolo Final", t.protocolLabel)
                    TelemetryRow("Porta TCP Destino", "${t.port}")
                    t.tcpHandshakeMs?.let {
                        TelemetryRow("TCP 3-Way Handshake", "$it ms (SYN -> SYN-ACK -> ACK)")
                    }
                    if (t.isTls) {
                        TelemetryRow("Versão TLS", t.tlsVersion ?: "TLS")
                        t.cipherSuite?.let { TelemetryRow("Cipher Suite", it) }
                        t.certIssuer?.let { TelemetryRow("Emissor Certificado", it) }
                    }
                    if (t.httpStatusCode != null) {
                        TelemetryRow("Resposta HTTP", "${t.httpStatusCode} ${t.httpStatusMessage.orEmpty()}")
                        t.httpProtocol?.let { TelemetryRow("Versão HTTP", it) }
                        t.serverHeader?.let { TelemetryRow("Servidor Web", it) }
                        t.httpDurationMs?.let { TelemetryRow("Latência HTTP", "$it ms") }
                    }
                    if (t.note.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = t.note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = AmberPacket
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhaseInfoCard(
    stepBadge: String,
    title: String,
    icon: ImageVector,
    accent: Color,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, CardBorderBlue),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stepBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = IceWhite
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun TelemetryRow(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MutedSteel,
            modifier = Modifier.weight(0.42f)
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 12.sp,
            color = IceWhite,
            modifier = Modifier.weight(0.58f)
        )
    }
}
