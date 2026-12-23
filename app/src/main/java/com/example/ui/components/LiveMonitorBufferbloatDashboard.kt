package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BufferbloatGrade
import com.example.model.BufferbloatReport
import com.example.model.LiveLatencySample
import com.example.model.TraceSessionState
import com.example.network.LiveLatencyMonitorEngine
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
fun LiveMonitorBufferbloatDashboard(
    state: TraceSessionState,
    onToggleLiveMonitor: (Boolean) -> Unit,
    onClearSamples: () -> Unit,
    onRunBufferbloat: () -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val samples = state.liveLatencySamples
    val validTargetRtts = remember(samples) { samples.mapNotNull { it.targetMs } }
    val validGatewayRtts = remember(samples) { samples.mapNotNull { it.gatewayMs } }
    val lossCount = remember(samples) { samples.count { it.targetLost } }
    val lossPct = if (samples.isEmpty()) 0 else (lossCount * 100) / samples.size
    val avgTargetMs = if (validTargetRtts.isEmpty()) 0.0 else validTargetRtts.average()
    val maxTargetMs = validTargetRtts.maxOrNull() ?: 0.0
    val jitterMs = remember(validTargetRtts) { LiveLatencyMonitorEngine.computeJitterMs(validTargetRtts) }
    val avgGwMs = if (validGatewayRtts.isEmpty()) 0.0 else validGatewayRtts.average()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceNavy)
            .testTag("live_monitor_dashboard")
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
                        modifier = Modifier.testTag("monitor_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Voltar ao início",
                            tint = CyberCyan
                        )
                    }
                    Column {
                        Text(
                            text = "Monitor Ao Vivo & Bufferbloat",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Alvo: ${state.dns?.primaryIp ?: state.targetInput} • GW: ${state.telemetry.gatewayIp.ifBlank { "—" }}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = CyberCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { onToggleLiveMonitor(!state.isLiveChartMonitoring) },
                        border = BorderStroke(1.dp, if (state.isLiveChartMonitoring) ElectricCoral else EmeraldLive),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("monitor_toggle_live_button")
                    ) {
                        Icon(
                            imageVector = if (state.isLiveChartMonitoring) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isLiveChartMonitoring) "Pausar monitoramento" else "Iniciar monitoramento",
                            tint = if (state.isLiveChartMonitoring) ElectricCoral else EmeraldLive,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (state.isLiveChartMonitoring) "Pausar" else "Iniciar",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (state.isLiveChartMonitoring) ElectricCoral else EmeraldLive
                        )
                    }
                    IconButton(
                        onClick = onClearSamples,
                        modifier = Modifier.testTag("monitor_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ClearAll,
                            contentDescription = "Limpar gráfico",
                            tint = MutedSteel
                        )
                    }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. Live Dual-Line Chart Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                    border = BorderStroke(1.dp, CardBorderBlue),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Timeline,
                                    contentDescription = null,
                                    tint = CyberCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "GRÁFICO RTT CONTÍNUO (ms)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyberCyan
                                )
                            }
                            Text(
                                text = "${samples.size} amostras",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = MutedSteel
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            LegendItem("Destino (${String.format(Locale.US, "%.1f", avgTargetMs)} ms)", CyberCyan)
                            LegendItem("Gateway R1 (${String.format(Locale.US, "%.1f", avgGwMs)} ms)", EmeraldLive)
                            if (lossCount > 0) LegendItem("Perda ($lossPct%)", ElectricCoral)
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        if (samples.isEmpty()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(175.dp)
                                    .background(DeepSpaceNavy, RoundedCornerShape(12.dp))
                            ) {
                                Text(
                                    text = "Toque em Iniciar para coletar amostras em tempo real.",
                                    fontSize = 12.sp,
                                    color = MutedSteel
                                )
                            }
                        } else {
                            LiveLatencyCanvasChart(
                                samples = samples,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(185.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(DeepSpaceNavy)
                                    .padding(10.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            MonitorStatPill("Média Alvo", "${String.format(Locale.US, "%.1f", avgTargetMs)} ms", CyberCyan)
                            MonitorStatPill("Pico Máx", "${String.format(Locale.US, "%.1f", maxTargetMs)} ms", AmberPacket)
                            MonitorStatPill("Jitter", "${String.format(Locale.US, "%.1f", jitterMs)} ms", IndigoNode)
                            MonitorStatPill(
                                "Perda",
                                "$lossPct%",
                                if (lossPct > 5) ElectricCoral else EmeraldLive
                            )
                        }
                    }
                }
            }

            // 2. Bufferbloat & Latency Under Load Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                    border = BorderStroke(1.dp, AmberPacket.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = null,
                                    tint = AmberPacket,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Teste de Bufferbloat & QoS",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = IceWhite
                                    )
                                    Text(
                                        text = "Mede o atraso extra na fila do roteador durante carga pesada",
                                        fontSize = 11.sp,
                                        color = MutedSteel
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onRunBufferbloat,
                            enabled = !state.isRunningBufferbloat,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmberPacket,
                                contentColor = DeepSpaceNavy
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("run_bufferbloat_button")
                        ) {
                            Text(
                                text = if (state.isRunningBufferbloat) "Testando sob carga..." else "Executar Teste de Bufferbloat",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }

                        if (state.isRunningBufferbloat) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = state.bufferbloatStatus,
                                fontSize = 11.sp,
                                color = AmberPacket
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { (state.bufferbloatProgress / 100f).coerceIn(0.05f, 1f) },
                                color = AmberPacket,
                                trackColor = ElevatedSlate,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }

                        state.bufferbloatReport?.let { rep ->
                            Spacer(modifier = Modifier.height(12.dp))
                            BufferbloatResultPanel(rep)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveLatencyCanvasChart(
    samples: List<LiveLatencySample>,
    modifier: Modifier = Modifier
) {
    val maxRtt = remember(samples) {
        val rawMax = samples.flatMap { listOfNotNull(it.targetMs, it.gatewayMs) }.maxOrNull() ?: 50.0
        (rawMax * 1.25).coerceAtLeast(30.0)
    }

    Canvas(modifier = modifier.testTag("live_latency_canvas")) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Horizontal grid lines
        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
        for (i in 1..3) {
            val y = h * (i / 4f)
            drawLine(
                color = CardBorderBlue.copy(alpha = 0.55f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dash
            )
        }

        val count = samples.size.coerceAtLeast(2)
        fun xFor(idx: Int): Float = if (samples.size <= 1) w / 2f else (idx.toFloat() / (count - 1).toFloat()) * w
        fun yFor(ms: Double): Float {
            val ratio = (ms / maxRtt).toFloat().coerceIn(0f, 1f)
            return h - (ratio * (h - 10f)) - 5f
        }

        // Gateway line (Emerald)
        val gwPath = Path()
        var gwStarted = false
        samples.forEachIndexed { idx, s ->
            val v = s.gatewayMs ?: return@forEachIndexed
            val pt = Offset(xFor(idx), yFor(v))
            if (!gwStarted) {
                gwPath.moveTo(pt.x, pt.y)
                gwStarted = true
            } else {
                gwPath.lineTo(pt.x, pt.y)
            }
        }
        if (gwStarted) {
            drawPath(
                path = gwPath,
                color = EmeraldLive,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Target line + translucent fill (Cyan)
        val targetPath = Path()
        val fillPath = Path()
        var firstPt: Offset? = null
        var lastPt: Offset? = null
        samples.forEachIndexed { idx, s ->
            val v = s.targetMs
            if (v != null) {
                val pt = Offset(xFor(idx), yFor(v))
                if (firstPt == null) {
                    firstPt = pt
                    targetPath.moveTo(pt.x, pt.y)
                    fillPath.moveTo(pt.x, h)
                    fillPath.lineTo(pt.x, pt.y)
                } else {
                    targetPath.lineTo(pt.x, pt.y)
                    fillPath.lineTo(pt.x, pt.y)
                }
                lastPt = pt
            } else {
                // Packet loss spike dot at top
                drawCircle(
                    color = ElectricCoral,
                    radius = 4.dp.toPx(),
                    center = Offset(xFor(idx), 8.dp.toPx())
                )
            }
        }
        if (firstPt != null && lastPt != null) {
            fillPath.lineTo(lastPt!!.x, h)
            fillPath.close()
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(CyberCyan.copy(alpha = 0.28f), CyberCyan.copy(alpha = 0.02f))
                )
            )
            drawPath(
                path = targetPath,
                color = CyberCyan,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
private fun BufferbloatResultPanel(rep: BufferbloatReport) {
    val gradeColor = when (rep.grade) {
        BufferbloatGrade.A_PLUS, BufferbloatGrade.A -> EmeraldLive
        BufferbloatGrade.B -> CyberCyan
        BufferbloatGrade.C -> AmberPacket
        BufferbloatGrade.D, BufferbloatGrade.F -> ElectricCoral
    }

    Surface(
        color = ElevatedSlate,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, gradeColor.copy(alpha = 0.7f)),
        modifier = Modifier.testTag("bufferbloat_result_panel")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = gradeColor.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, gradeColor)
                    ) {
                        Text(
                            text = rep.grade.code,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = gradeColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = rep.grade.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = gradeColor
                        )
                        Text(
                            text = "Medido às ${rep.measuredAtLabel} • ${String.format(Locale.US, "%.1f", rep.estimatedThroughputMbps)} Mbps",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = MutedSteel
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = rep.grade.advice,
                style = MaterialTheme.typography.bodySmall,
                color = IceWhite
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                MonitorStatPill(
                    "Repouso",
                    "${String.format(Locale.US, "%.1f", rep.idleAvgMs)} ms",
                    EmeraldLive,
                    Modifier.weight(1f)
                )
                MonitorStatPill(
                    "Sob Carga",
                    "${String.format(Locale.US, "%.1f", rep.loadedAvgMs)} ms",
                    gradeColor,
                    Modifier.weight(1f)
                )
                MonitorStatPill(
                    "Aumento",
                    "+${String.format(Locale.US, "%.1f", rep.bloatDeltaMs)} ms",
                    gradeColor,
                    Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun LegendItem(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, fontSize = 10.sp, color = MutedSteel)
    }
}

@Composable
private fun MonitorStatPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = DeepSpaceNavy,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(text = label, fontSize = 9.5.sp, color = MutedSteel)
            Text(
                text = value,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
