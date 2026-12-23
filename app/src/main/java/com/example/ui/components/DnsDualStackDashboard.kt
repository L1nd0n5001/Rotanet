package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AdvancedDnsDualStackReport
import com.example.model.DnsRecordEntry
import com.example.model.DnsRecordType
import com.example.model.DualStackProbeResult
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
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DnsDualStackDashboard(
    state: TraceSessionState,
    onRunAudit: () -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf<DnsRecordType?>(null) }
    val report = state.advancedDnsReport

    val filteredRecords = remember(report, selectedFilter) {
        val list = report?.records.orEmpty()
        if (selectedFilter == null) list else list.filter { it.type == selectedFilter }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceNavy)
            .testTag("dns_dual_stack_dashboard")
    ) {
        Surface(
            color = MidnightSurface,
            border = BorderStroke(1.dp, CardBorderBlue),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(
                        onClick = onBackHome,
                        modifier = Modifier.testTag("dns_audit_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Voltar ao início",
                            tint = CyberCyan
                        )
                    }
                    Column {
                        Text(
                            text = "DNS Avançado & IPv6 Dual-Stack",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = report?.let { "${it.domain} • ${it.dohProvider} (${it.scannedAtLabel})" }
                                ?: "Registros A, AAAA, MX, NS, TXT, CAA + DNSSEC",
                            fontSize = 10.sp,
                            color = MutedSteel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = onRunAudit,
                    enabled = !state.isRunningAdvancedDns,
                    border = BorderStroke(1.dp, CyberCyan),
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("dns_audit_run_button")
                ) {
                    if (state.isRunningAdvancedDns) {
                        CircularProgressIndicator(
                            color = CyberCyan,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Auditar DNS e IPv6",
                            tint = CyberCyan,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Auditar", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CyberCyan)
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            if (report == null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                        border = BorderStroke(1.dp, CardBorderBlue),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth().padding(24.dp)
                        ) {
                            ModernIconSquircle(
                                icon = Icons.Rounded.Dns,
                                accent = CyberCyan,
                                boxSize = 52.dp,
                                iconSize = 26.dp,
                                cornerRadius = 16.dp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (state.isRunningAdvancedDns) "Consultando registros via DoH e sondando IPv4/IPv6..." else "Toque em Auditar para iniciar",
                                style = MaterialTheme.typography.titleMedium,
                                color = IceWhite
                            )
                        }
                    }
                }
            } else {
                // 1. IPv4 vs IPv6 Dual-Stack Comparison Card
                item {
                    DualStackComparisonCard(report)
                }

                // 2. DNS Security Posture Card (DNSSEC, SPF, DMARC, CAA)
                item {
                    DnsSecurityPostureCard(report)
                }

                // 3. Record Type Filter Pills
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        RecordFilterPill(
                            label = "Todos (${report.records.size})",
                            selected = selectedFilter == null,
                            onClick = { selectedFilter = null }
                        )
                        DnsRecordType.entries.forEach { t ->
                            val cnt = report.records.count { it.type == t }
                            RecordFilterPill(
                                label = "${t.name} ($cnt)",
                                selected = selectedFilter == t,
                                onClick = { selectedFilter = t }
                            )
                        }
                    }
                }

                // 4. DNS Record Entries
                if (filteredRecords.isEmpty()) {
                    item {
                        Surface(
                            color = MidnightSurface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CardBorderBlue)
                        ) {
                            Text(
                                text = "Nenhum registro encontrado para este filtro.",
                                fontSize = 12.sp,
                                color = MutedSteel,
                                modifier = Modifier.fillMaxWidth().padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(filteredRecords) { rec ->
                        DnsRecordCard(rec)
                    }
                }
            }
        }
    }
}

@Composable
private fun DualStackComparisonCard(report: AdvancedDnsDualStackReport) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.6f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.testTag("dual_stack_comparison_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.CompareArrows,
                    contentDescription = null,
                    tint = CyberCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "DUAL-STACK: IPv4 × IPv6 (HAPPY EYEBALLS)",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = report.dualStackWinner,
                style = MaterialTheme.typography.titleMedium,
                color = IceWhite
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = if (report.deviceHasGlobalIpv6) {
                    "Celular com IPv6 Global ativo: ${report.deviceIpv6Address}"
                } else {
                    "Interface local deste aparelho: somente IPv4 (sem prefixo IPv6 global na rede atual)"
                },
                fontSize = 11.sp,
                color = if (report.deviceHasGlobalIpv6) EmeraldLive else AmberPacket
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                DualStackBox(
                    title = "IPv4 (A)",
                    probe = report.ipv4Probe,
                    accent = CyberCyan,
                    modifier = Modifier.weight(1f)
                )
                DualStackBox(
                    title = "IPv6 (AAAA)",
                    probe = report.ipv6Probe,
                    accent = IndigoNode,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DualStackBox(
    title: String,
    probe: DualStackProbeResult?,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val active = probe?.reachable == true
    val boxColor = if (active) accent else MutedSteel
    Surface(
        color = ElevatedSlate,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, boxColor.copy(alpha = 0.55f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(text = title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = boxColor)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = probe?.tcpHandshakeMs?.let { "${String.format(Locale.US, "%.1f", it)} ms" }
                    ?: if (probe == null) "Sem registro" else "Inacessível",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = if (active) EmeraldLive else ElectricCoral
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = probe?.ipAddress?.ifBlank { "—" } ?: "Sem entrada DNS",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = MutedSteel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DnsSecurityPostureCard(report: AdvancedDnsDualStackReport) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, CardBorderBlue),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = EmeraldLive,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "AUTENTICAÇÃO & SEGURANÇA DNS",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldLive
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PostureChip("DNSSEC", report.dnssecAuthenticated)
                PostureChip("SPF", report.spfPresent)
                PostureChip("DMARC", report.dmarcPresent)
                PostureChip("CAA", report.caaPresent)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "SPF: ${report.spfSummary}",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = MutedSteel,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "DMARC: ${report.dmarcSummary}",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = MutedSteel,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PostureChip(label: String, ok: Boolean) {
    val c = if (ok) EmeraldLive else AmberPacket
    Surface(
        color = c.copy(alpha = 0.16f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, c.copy(alpha = 0.65f))
    ) {
        Text(
            text = "$label: ${if (ok) "OK" else "Ausente"}",
            fontFamily = JetBrainsMonoFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = c,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun RecordFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (selected) CyberCyan.copy(alpha = 0.2f) else ElevatedSlate,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (selected) CyberCyan else CardBorderBlue),
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) CyberCyan else MutedSteel
            )
        }
    }
}

@Composable
private fun DnsRecordCard(rec: DnsRecordEntry) {
    val accent = when (rec.type) {
        DnsRecordType.A -> CyberCyan
        DnsRecordType.AAAA -> IndigoNode
        DnsRecordType.MX -> AmberPacket
        DnsRecordType.NS -> EmeraldLive
        DnsRecordType.TXT -> MutedSteel
        DnsRecordType.CAA -> ElectricCoral
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, CardBorderBlue),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = rec.type.name,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = "TTL ${rec.ttlSeconds}s",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = MutedSteel
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = rec.data,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.5.sp,
                color = IceWhite
            )
        }
    }
}
