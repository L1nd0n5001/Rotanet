package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.example.model.NetToolSection
import com.example.model.NetToolsState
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
import java.util.Locale

@Composable
fun NetToolsDashboard(
    netTools: NetToolsState,
    defaultTarget: String,
    onSelectSection: (NetToolSection) -> Unit,
    onSubnetInputChange: (String) -> Unit,
    onIpv6InputChange: (String) -> Unit,
    onCalculateSubnet: () -> Unit,
    onWhoisQueryChange: (String) -> Unit,
    onRunWhois: () -> Unit,
    onMtuTargetChange: (String) -> Unit,
    onRunMtu: () -> Unit,
    onTcpTargetChange: (String) -> Unit,
    onTcpPortsChange: (String) -> Unit,
    onRunTcp: () -> Unit,
    onRefreshDhcp: () -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceNavy)
            .testTag("net_tools_dashboard")
    ) {
        // Header bar
        Surface(
            color = MidnightSurface,
            border = BorderStroke(1.dp, CardBorderBlue),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    IconButton(
                        onClick = onBackHome,
                        modifier = Modifier.testTag("net_tools_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Voltar ao início",
                            tint = CyberCyan
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "NetTools Pro",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite
                        )
                        Text(
                            text = "CIDR, IPv6, WHOIS/RDAP, MTU, TCP & DHCP reais",
                            fontSize = 10.sp,
                            color = MutedSteel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    NetToolSection.entries.forEach { section ->
                        val active = netTools.activeSection == section
                        Surface(
                            color = if (active) CyberCyan.copy(alpha = 0.2f) else ElevatedSlate,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(0.8.dp, if (active) CyberCyan else CardBorderBlue),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onSelectSection(section) }
                                .testTag("nettool_tab_${section.name.lowercase()}")
                        ) {
                            Text(
                                text = section.label,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) CyberCyan else MutedSteel,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            when (netTools.activeSection) {
                NetToolSection.SUBNET -> item {
                    SubnetSectionCard(
                        netTools = netTools,
                        onSubnetInputChange = onSubnetInputChange,
                        onIpv6InputChange = onIpv6InputChange,
                        onCalculate = onCalculateSubnet
                    )
                }

                NetToolSection.WHOIS -> item {
                    WhoisSectionCard(
                        netTools = netTools,
                        defaultTarget = defaultTarget,
                        onQueryChange = onWhoisQueryChange,
                        onRun = onRunWhois
                    )
                }

                NetToolSection.MTU -> item {
                    MtuSectionCard(
                        netTools = netTools,
                        onTargetChange = onMtuTargetChange,
                        onRun = onRunMtu
                    )
                }

                NetToolSection.TCP -> item {
                    TcpSectionCard(
                        netTools = netTools,
                        onTargetChange = onTcpTargetChange,
                        onPortsChange = onTcpPortsChange,
                        onRun = onRunTcp
                    )
                }

                NetToolSection.DHCP -> item {
                    DhcpSectionCard(
                        netTools = netTools,
                        onRefresh = onRefreshDhcp
                    )
                }
            }
        }
    }
}

@Composable
private fun SubnetSectionCard(
    netTools: NetToolsState,
    onSubnetInputChange: (String) -> Unit,
    onIpv6InputChange: (String) -> Unit,
    onCalculate: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ToolCard(title = "Calculadora IPv4 / CIDR & Sub-rede", icon = Icons.Rounded.Calculate, accent = CyberCyan) {
            ToolTextField(
                value = netTools.subnetInput,
                onValueChange = onSubnetInputChange,
                label = "IP/CIDR ou máscara (ex: 192.168.1.25/24)",
                tag = "subnet_input"
            )
            Spacer(modifier = Modifier.height(8.dp))
            ToolTextField(
                value = netTools.ipv6Input,
                onValueChange = onIpv6InputChange,
                label = "Endereço IPv6 (ex: 2804:14c:100::1/64)",
                tag = "ipv6_input"
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onCalculate,
                colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = DeepSpaceNavy),
                modifier = Modifier.fillMaxWidth().testTag("subnet_calculate_button")
            ) {
                Icon(Icons.Rounded.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Calcular Sub-rede & Analisar IPv6", fontWeight = FontWeight.Bold)
            }
            netTools.subnetError?.let { err ->
                Spacer(modifier = Modifier.height(8.dp))
                InlineAlertBanner(text = err, color = ElectricCoral)
            }
        }

        netTools.subnetResult?.let { res ->
            ToolCard(title = "Resultado IPv4 (${res.input})", icon = Icons.Rounded.CheckCircle, accent = EmeraldLive) {
                ToolKvRow("Endereço IP", res.ipAddress)
                ToolKvRow("Máscara", "${res.subnetMask} (/${res.prefixLength})")
                ToolKvRow("Wildcard", res.wildcardMask)
                ToolKvRow("Rede", res.networkAddress)
                ToolKvRow("Broadcast", res.broadcastAddress)
                ToolKvRow("Faixa utilizável", "${res.firstUsableHost} → ${res.lastUsableHost}")
                ToolKvRow("Total / Úteis", "${res.totalAddresses} / ${res.usableHosts} hosts")
                ToolKvRow("Classe / Escopo", "${res.ipClass} • ${res.scope}")
                ToolKvRow("IP Binário", res.ipBinary)
                ToolKvRow("Máscara Bin.", res.maskBinary)
                HorizontalDivider(color = SubtleDivider, modifier = Modifier.padding(vertical = 8.dp))
                Text(res.technicalNote, fontSize = 11.5.sp, color = IceWhite.copy(alpha = 0.9f))
                Spacer(modifier = Modifier.height(4.dp))
                Text("Recomendação: ${res.recommendation}", fontSize = 11.sp, color = CyberCyan)
            }
        }

        netTools.ipv6Result?.let { v6 ->
            ToolCard(title = "Análise IPv6 (/${v6.prefixLength})", icon = Icons.Rounded.Language, accent = IndigoNode) {
                ToolKvRow("Comprimido", v6.compressed)
                ToolKvRow("Expandido", v6.expanded)
                ToolKvRow("Tipo", v6.addressType)
                ToolKvRow("Escopo", v6.scope)
                ToolKvRow("Sub-redes /64", v6.totalSubnetsAt64)
                Spacer(modifier = Modifier.height(6.dp))
                Text(v6.technicalNote, fontSize = 11.5.sp, color = IceWhite.copy(alpha = 0.9f))
            }
        }
    }
}

@Composable
private fun WhoisSectionCard(
    netTools: NetToolsState,
    defaultTarget: String,
    onQueryChange: (String) -> Unit,
    onRun: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ToolCard(title = "WHOIS & RDAP Real", icon = Icons.Rounded.Language, accent = IndigoNode) {
            ToolTextField(
                value = netTools.whoisQuery.ifBlank { defaultTarget },
                onValueChange = onQueryChange,
                label = "Domínio ou IP público (ex: registro.br ou 8.8.8.8)",
                tag = "whois_input"
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onRun,
                enabled = !netTools.isRunningWhois,
                colors = ButtonDefaults.buttonColors(containerColor = IndigoNode, contentColor = DeepSpaceNavy),
                modifier = Modifier.fillMaxWidth().testTag("whois_run_button")
            ) {
                if (netTools.isRunningWhois) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = DeepSpaceNavy)
                } else {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (netTools.isRunningWhois) "Consultando..." else "Consultar RDAP / WHOIS", fontWeight = FontWeight.Bold)
            }
        }

        netTools.whoisResult?.let { w ->
            if (w.errorMessage != null) {
                InlineAlertBanner(text = "${w.errorMessage}\n${w.recommendation}", color = ElectricCoral)
            } else {
                ToolCard(title = "${w.entityName} (${w.source})", icon = Icons.Rounded.CheckCircle, accent = EmeraldLive) {
                    ToolKvRow("Consulta", w.query)
                    if (w.handle.isNotBlank()) ToolKvRow("Handle", w.handle)
                    if (w.asn.isNotBlank()) ToolKvRow("ASN", w.asn)
                    if (w.networkRange.isNotBlank()) ToolKvRow("Bloco IP", w.networkRange)
                    if (w.country.isNotBlank()) ToolKvRow("País", w.country)
                    if (w.registrar.isNotBlank()) ToolKvRow("Registrador", w.registrar)
                    if (w.abuseContact.isNotBlank()) ToolKvRow("Abuse", w.abuseContact)
                    if (w.registrationDate.isNotBlank()) ToolKvRow("Registro", w.registrationDate)
                    if (w.expirationDate.isNotBlank()) ToolKvRow("Expiração", w.expirationDate)
                    if (w.statusList.isNotEmpty()) ToolKvRow("Status", w.statusList.joinToString(", "))
                    if (w.nameservers.isNotEmpty()) ToolKvRow("Nameservers", w.nameservers.joinToString(", "))
                    ToolKvRow("Consultado às", w.fetchedAtLabel)
                    if (w.recommendation.isNotBlank()) {
                        HorizontalDivider(color = SubtleDivider, modifier = Modifier.padding(vertical = 8.dp))
                        Text("Recomendação: ${w.recommendation}", fontSize = 11.sp, color = CyberCyan)
                    }
                }
            }
        }
    }
}

@Composable
private fun MtuSectionCard(
    netTools: NetToolsState,
    onTargetChange: (String) -> Unit,
    onRun: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ToolCard(title = "Teste Path MTU (Fragmentação)", icon = Icons.Rounded.Straighten, accent = AmberPacket) {
            ToolTextField(
                value = netTools.mtuTarget,
                onValueChange = onTargetChange,
                label = "Host ou IP alvo (ex: 1.1.1.1)",
                tag = "mtu_input"
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onRun,
                enabled = !netTools.isRunningMtu,
                colors = ButtonDefaults.buttonColors(containerColor = AmberPacket, contentColor = DeepSpaceNavy),
                modifier = Modifier.fillMaxWidth().testTag("mtu_run_button")
            ) {
                if (netTools.isRunningMtu) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = DeepSpaceNavy)
                } else {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (netTools.isRunningMtu) "Testando MTU..." else "Executar Teste MTU", fontWeight = FontWeight.Bold)
            }
        }

        netTools.mtuResult?.let { m ->
            ToolCard(title = "Path MTU: ${m.estimatedPathMtu} bytes", icon = Icons.Rounded.CheckCircle, accent = EmeraldLive) {
                ToolKvRow("Método", m.methodUsed)
                ToolKvRow("MTU Interface", m.interfaceMtu?.let { "$it bytes" } ?: "—")
                ToolKvRow("Payload Máx.", "${m.maxWorkingPayloadBytes} bytes")
                ToolKvRow("TCP MSS Rec.", "${m.recommendedTcpMss} bytes")
                ToolKvRow("Risco Frag.", m.fragmentationRisk)
                ToolKvRow("Horário", m.testedAtLabel)
                HorizontalDivider(color = SubtleDivider, modifier = Modifier.padding(vertical = 8.dp))
                m.steps.forEach { step ->
                    val statusColor = if (step.success) EmeraldLive else ElectricCoral
                    Text(
                        text = "${if (step.success) "✓" else "✕"} ${step.ipPacketBytes} B (payload ${step.payloadBytes}) • ${step.note}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.5.sp,
                        color = statusColor
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(m.technicalExplanation, fontSize = 11.sp, color = IceWhite.copy(alpha = 0.88f))
                Spacer(modifier = Modifier.height(4.dp))
                Text("Recomendação: ${m.recommendation}", fontSize = 11.sp, color = CyberCyan)
            }
        }
    }
}

@Composable
private fun TcpSectionCard(
    netTools: NetToolsState,
    onTargetChange: (String) -> Unit,
    onPortsChange: (String) -> Unit,
    onRun: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ToolCard(title = "Diagnóstico TCP Multi-Porta", icon = Icons.Rounded.NetworkCheck, accent = CyberCyan) {
            ToolTextField(
                value = netTools.tcpTarget,
                onValueChange = onTargetChange,
                label = "Host ou IP (ex: google.com)",
                tag = "tcp_target_input"
            )
            Spacer(modifier = Modifier.height(8.dp))
            ToolTextField(
                value = netTools.tcpPortsInput,
                onValueChange = onPortsChange,
                label = "Portas (ex: 80,443,53,22)",
                tag = "tcp_ports_input"
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onRun,
                enabled = !netTools.isRunningTcp,
                colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = DeepSpaceNavy),
                modifier = Modifier.fillMaxWidth().testTag("tcp_run_button")
            ) {
                if (netTools.isRunningTcp) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = DeepSpaceNavy)
                } else {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (netTools.isRunningTcp) "Testando Handshakes..." else "Testar Portas TCP", fontWeight = FontWeight.Bold)
            }
        }

        netTools.tcpResult?.let { res ->
            if (res.errorMessage != null) {
                InlineAlertBanner(text = "${res.errorMessage}\n${res.recommendation}", color = ElectricCoral)
            } else {
                ToolCard(title = "${res.targetHost} (${res.resolvedIp})", icon = Icons.Rounded.NetworkCheck, accent = EmeraldLive) {
                    res.results.forEach { p ->
                        val color = if (p.reachable) EmeraldLive else ElectricCoral
                        Surface(
                            color = ElevatedSlate,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.7.dp, color.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "TCP/${p.port} (${p.serviceName})",
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = IceWhite
                                    )
                                    Text(
                                        text = p.statusLabel,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = color
                                    )
                                }
                                if (p.reachable && p.avgMs != null) {
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "Min %.1f | Méd %.1f | Máx %.1f ms • Jitter %.1f ms • Perda %d%%",
                                            p.minMs ?: 0.0, p.avgMs, p.maxMs ?: 0.0, p.jitterMs ?: 0.0, p.lossPercent
                                        ),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.sp,
                                        color = MutedSteel
                                    )
                                } else if (p.errorDetail.isNotBlank()) {
                                    Text(p.errorDetail, fontSize = 10.sp, color = AmberPacket)
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = SubtleDivider, modifier = Modifier.padding(vertical = 8.dp))
                    Text(res.technicalExplanation, fontSize = 11.sp, color = IceWhite.copy(alpha = 0.88f))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Recomendação: ${res.recommendation}", fontSize = 11.sp, color = CyberCyan)
                }
            }
        }
    }
}

@Composable
private fun DhcpSectionCard(
    netTools: NetToolsState,
    onRefresh: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = onRefresh,
            enabled = !netTools.isRefreshingDhcp,
            colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = DeepSpaceNavy),
            modifier = Modifier.fillMaxWidth().testTag("dhcp_refresh_button")
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (netTools.isRefreshingDhcp) "Atualizando..." else "Ler DHCP & Interface Ativa", fontWeight = FontWeight.Bold)
        }

        netTools.dhcpResult?.let { d ->
            ToolCard(title = "DHCP & Link (${d.transportLabel})", icon = Icons.Rounded.Router, accent = EmeraldLive) {
                ToolKvRow("Interface", d.interfaceName)
                ToolKvRow("IPv4 / Prefixo", "${d.ipAddress}${d.prefixLength?.let { "/$it" }.orEmpty()}")
                ToolKvRow("Máscara", d.subnetMask)
                ToolKvRow("Gateway", d.gatewayIp)
                ToolKvRow("Servidor DHCP", d.dhcpServerIp)
                ToolKvRow("DNS", d.dnsServers.joinToString(", ").ifBlank { "—" })
                ToolKvRow("DNS Privado", if (d.privateDnsActive) "Ativo (${d.privateDnsServer})" else "Inativo")
                if (d.domains.isNotBlank()) ToolKvRow("Domínio Busca", d.domains)
                d.leaseDurationSeconds?.let { ToolKvRow("Concessão (Lease)", "${it / 60} min (${it}s)") }
                d.mtu?.let { ToolKvRow("MTU", "$it bytes") }
                d.wifiLinkSpeedMbps?.let { ToolKvRow("Link Wi-Fi", "$it Mbps • ${d.wifiRssiDbm ?: 0} dBm • ${d.wifiFrequencyMhz ?: 0} MHz") }
                if (d.linkDownstreamKbps != null && d.linkUpstreamKbps != null) {
                    ToolKvRow("Banda Est.", "↓ ${d.linkDownstreamKbps / 1000} Mbps  ↑ ${d.linkUpstreamKbps / 1000} Mbps")
                }
                ToolKvRow("Capturado às", d.capturedAtLabel)

                if (d.ipv6Addresses.isNotEmpty()) {
                    HorizontalDivider(color = SubtleDivider, modifier = Modifier.padding(vertical = 8.dp))
                    Text("Endereços IPv6:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = IndigoNode)
                    d.ipv6Addresses.forEach { v6 ->
                        Text(v6, fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = IceWhite)
                    }
                }
                if (d.routesSummary.isNotEmpty()) {
                    HorizontalDivider(color = SubtleDivider, modifier = Modifier.padding(vertical = 8.dp))
                    Text("Rotas do Sistema:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CyberCyan)
                    d.routesSummary.forEach { r ->
                        Text(r, fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = MutedSteel)
                    }
                }
                if (d.alerts.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    d.alerts.forEach { alert -> InlineAlertBanner(text = alert, color = AmberPacket) }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text("Recomendação: ${d.recommendation}", fontSize = 11.sp, color = CyberCyan)
            }
        } ?: InlineAlertBanner(text = "Toque em 'Ler DHCP & Interface Ativa' para capturar dados reais do link.", color = CyberCyan)
    }
}

@Composable
private fun ToolCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
                Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = IceWhite,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ToolTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    tag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        label = { Text(label, fontSize = 11.sp) },
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily, color = IceWhite),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = CyberCyan,
            unfocusedBorderColor = CardBorderBlue,
            focusedContainerColor = DeepSpaceNavy,
            unfocusedContainerColor = DeepSpaceNavy
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().testTag(tag)
    )
}

@Composable
private fun ToolKvRow(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
    ) {
        Text(text = label, fontSize = 11.sp, color = MutedSteel, modifier = Modifier.weight(0.40f))
        Text(
            text = value,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 10.5.sp,
            color = IceWhite,
            modifier = Modifier.weight(0.60f)
        )
    }
}

@Composable
private fun InlineAlertBanner(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.75.dp, color.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.padding(10.dp)
        ) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = text, fontSize = 11.sp, color = IceWhite)
        }
    }
}
