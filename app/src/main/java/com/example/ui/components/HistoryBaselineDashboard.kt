package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.TraceHistoryEntity
import com.example.model.BaselineComparison
import com.example.model.BaselineDeltaStatus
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryBaselineDashboard(
    state: TraceSessionState,
    onPinBaseline: (TraceHistoryEntity) -> Unit,
    onRerunHistory: (TraceHistoryEntity) -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onClearAll: () -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateFmt = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceNavy)
            .testTag("history_baseline_dashboard")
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
                        modifier = Modifier.testTag("history_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Voltar ao início",
                            tint = CyberCyan
                        )
                    }
                    Column {
                        Text(
                            text = "Histórico & Linha de Base",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${state.traceHistory.size} registros salvos localmente (Room SQLite)",
                            fontSize = 10.sp,
                            color = MutedSteel
                        )
                    }
                }
                if (state.traceHistory.isNotEmpty()) {
                    IconButton(
                        onClick = onClearAll,
                        modifier = Modifier.testTag("history_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Limpar histórico",
                            tint = ElectricCoral
                        )
                    }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            state.baselineComparison?.let { comp ->
                item {
                    BaselineComparisonCard(comp = comp, dateFmt = dateFmt)
                }
            }

            if (state.traceHistory.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                        border = BorderStroke(1.dp, CardBorderBlue),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp)
                        ) {
                            ModernIconSquircle(
                                icon = Icons.Rounded.History,
                                accent = CyberCyan,
                                boxSize = 52.dp,
                                iconSize = 26.dp,
                                cornerRadius = 16.dp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Nenhum rastreamento salvo ainda",
                                style = MaterialTheme.typography.titleMedium,
                                color = IceWhite
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Rode qualquer rastreamento na tela inicial para gravar automaticamente a rota, latência e IP no banco local e comparar com futuras medições.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSteel
                            )
                        }
                    }
                }
            } else {
                items(state.traceHistory, key = { it.id }) { item ->
                    HistorySnapshotCard(
                        item = item,
                        dateFmt = dateFmt,
                        onPinBaseline = { onPinBaseline(item) },
                        onRerun = { onRerunHistory(item) },
                        onDelete = { onDeleteHistory(item.id) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BaselineComparisonCard(
    comp: BaselineComparison,
    dateFmt: SimpleDateFormat
) {
    val accent = when (comp.status) {
        BaselineDeltaStatus.IMPROVED -> EmeraldLive
        BaselineDeltaStatus.STABLE -> CyberCyan
        BaselineDeltaStatus.DEGRADED -> ElectricCoral
        BaselineDeltaStatus.CHANGED -> AmberPacket
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = ElevatedSlate),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.75f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.testTag("baseline_comparison_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.CompareArrows,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "COMPARAÇÃO COM LINHA DE BASE",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                }
                Surface(
                    color = accent.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = comp.status.label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = comp.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = IceWhite
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DeltaChip(
                    label = "Latência: ${String.format(Locale.US, "%.1f", comp.baselineLatencyMs)} → ${String.format(Locale.US, "%.1f", comp.currentLatencyMs)} ms",
                    color = accent
                )
                DeltaChip(
                    label = "Saltos: ${comp.baselineHopCount} → ${comp.currentHopCount}",
                    color = if (comp.hopsChanged) AmberPacket else CyberCyan
                )
                DeltaChip(
                    label = if (comp.ipChanged) "IP: ${comp.baselineIp} → ${comp.currentIp}" else "IP: ${comp.currentIp}",
                    color = if (comp.ipChanged) AmberPacket else EmeraldLive
                )
                DeltaChip(
                    label = "Base de ${dateFmt.format(Date(comp.baselineTimestampMs))}",
                    color = MutedSteel
                )
            }
        }
    }
}

@Composable
private fun HistorySnapshotCard(
    item: TraceHistoryEntity,
    dateFmt: SimpleDateFormat,
    onPinBaseline: () -> Unit,
    onRerun: () -> Unit,
    onDelete: () -> Unit
) {
    val borderColor = if (item.isPinnedBaseline) AmberPacket else CardBorderBlue
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("history_item_${item.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.targetInput,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = IceWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.resolvedIp} • ${dateFmt.format(Date(item.timestampMs))}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.5.sp,
                        color = CyberCyan
                    )
                }
                if (item.isPinnedBaseline) {
                    Surface(
                        color = AmberPacket.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "BASELINE",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = AmberPacket,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "RTT: ${String.format(Locale.US, "%.1f", item.avgLatencyMs)} ms • ${item.hopCount} saltos • ASN: ${item.asnPathSummary} • Risco: ${item.riskScore}",
                fontSize = 11.sp,
                color = MutedSteel
            )
            if (item.wifiSsid.isNotBlank()) {
                Text(
                    text = "Rede: ${item.wifiSsid} (GW ${item.gatewayIp})",
                    fontSize = 10.5.sp,
                    color = IndigoNode
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onPinBaseline,
                    border = BorderStroke(1.dp, if (item.isPinnedBaseline) AmberPacket else CardBorderBlue),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("pin_baseline_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Fixar como linha de base",
                        tint = if (item.isPinnedBaseline) AmberPacket else MutedSteel,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (item.isPinnedBaseline) "Base Fixada" else "Fixar Base",
                        fontSize = 11.sp,
                        color = if (item.isPinnedBaseline) AmberPacket else IceWhite
                    )
                }

                OutlinedButton(
                    onClick = onRerun,
                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.65f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("rerun_history_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Re-rastrear alvo",
                        tint = CyberCyan,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Rastrear", fontSize = 11.sp, color = CyberCyan)
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_history_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Remover registro",
                        tint = ElectricCoral
                    )
                }
            }
        }
    }
}

@Composable
private fun DeltaChip(label: String, color: androidx.compose.ui.graphics.Color) {
    Surface(
        color = DeepSpaceNavy,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 10.5.sp,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
