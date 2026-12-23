package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.TraceHop
import com.example.model.componentBadgeTag
import com.example.model.formatPacketTracerComponentName
import com.example.network.SystemHealthSnapshot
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
import com.example.ui.theme.NocGlowBlue

@Composable
fun NocKpiTile(
    label: String,
    value: String,
    suffix: String = "",
    icon: ImageVector,
    accent: Color,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    testTag: String = ""
) {
    Surface(
        color = MidnightSurface,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, CardBorderBlue),
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onClick)
                } else Modifier
            )
            .then(if (testTag.isNotBlank()) Modifier.testTag(testTag) else Modifier)
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = label,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    color = MutedSteel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent
                )
                if (suffix.isNotBlank()) {
                    Text(
                        text = suffix,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = MutedSteel,
                        modifier = Modifier.padding(start = 2.dp, bottom = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun NocRadialGauge(
    percent: Int,
    label: String,
    icon: ImageVector,
    color: Color,
    size: Dp = 84.dp,
    modifier: Modifier = Modifier
) {
    val clamped = percent.coerceIn(0, 100)
    val animatedSweep by animateFloatAsState(
        targetValue = (clamped / 100f) * 360f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "noc_gauge_sweep"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size)
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            val strokePx = 6.dp.toPx()
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(strokePx / 2f, strokePx / 2f)

            // Subtle dark ring track
            drawArc(
                color = CardBorderBlue.copy(alpha = 0.45f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            // Outer glow
            drawArc(
                color = color.copy(alpha = 0.22f),
                startAngle = -90f,
                sweepAngle = animatedSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx + 5.dp.toPx(), cap = StrokeCap.Round)
            )
            // Foreground vibrant telemetry arc
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = animatedSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = "$clamped.0%",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = IceWhite
            )
            Text(
                text = label,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 6.5.sp,
                letterSpacing = 0.4.sp,
                color = MutedSteel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun NocHealthGaugesPanel(
    health: SystemHealthSnapshot,
    isWide: Boolean,
    onOpenReports: () -> Unit,
    onOpenSecurity: () -> Unit,
    modifier: Modifier = Modifier
) {
    val netColor = when {
        health.networkHealthPercent >= 80 -> EmeraldLive
        health.networkHealthPercent >= 55 -> AmberPacket
        else -> ElectricCoral
    }
    val ramColor = when {
        health.ramUsagePercent >= 85 -> ElectricCoral
        health.ramUsagePercent >= 65 -> AmberPacket
        else -> CyberCyan
    }
    val diskColor = when {
        health.storageUsagePercent >= 88 -> ElectricCoral
        health.storageUsagePercent >= 70 -> AmberPacket
        else -> CyberCyan
    }
    val linkColor = when {
        health.linkSignalPercent >= 70 -> EmeraldLive
        health.linkSignalPercent >= 45 -> AmberPacket
        else -> ElectricCoral
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, CardBorderBlue),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("noc_gauges_panel")
    ) {
        if (isWide) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.weight(0.62f)
                ) {
                    NocRadialGauge(health.networkHealthPercent, "SAÚDE REDE", Icons.Rounded.Wifi, netColor, 96.dp)
                    NocRadialGauge(health.ramUsagePercent, "MEMÓRIA RAM", Icons.Rounded.Memory, ramColor, 96.dp)
                    NocRadialGauge(health.storageUsagePercent, "ARMAZEN.", Icons.Rounded.Storage, diskColor, 96.dp)
                    NocRadialGauge(health.linkSignalPercent, "SINAL / LINK", Icons.Rounded.Router, linkColor, 96.dp)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(92.dp)
                        .background(CardBorderBlue)
                )
                Spacer(modifier = Modifier.width(14.dp))
                NocForecastBlock(
                    health = health,
                    onOpenReports = onOpenReports,
                    onOpenSecurity = onOpenSecurity,
                    modifier = Modifier.weight(0.38f)
                )
            }
        } else {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    NocRadialGauge(health.networkHealthPercent, "REDE", Icons.Rounded.Wifi, netColor, 76.dp)
                    NocRadialGauge(health.ramUsagePercent, "RAM", Icons.Rounded.Memory, ramColor, 76.dp)
                    NocRadialGauge(health.storageUsagePercent, "DISCO", Icons.Rounded.Storage, diskColor, 76.dp)
                    NocRadialGauge(health.linkSignalPercent, "LINK", Icons.Rounded.Router, linkColor, 76.dp)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(CardBorderBlue.copy(alpha = 0.7f))
                )
                Spacer(modifier = Modifier.height(10.dp))
                NocForecastBlock(
                    health = health,
                    onOpenReports = onOpenReports,
                    onOpenSecurity = onOpenSecurity,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun NocForecastBlock(
    health: SystemHealthSnapshot,
    onOpenReports: () -> Unit,
    onOpenSecurity: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (health.isAtRisk) ElectricCoral else if (health.activeAlertCount > 0) AmberPacket else EmeraldLive
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = CyberCyan,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "DIAGNÓSTICO DO SISTEMA",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = IceWhite
                )
            }
            Surface(
                color = accent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onOpenSecurity)
            ) {
                Text(
                    text = health.forecastHeadline,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = health.forecastSummary,
            fontSize = 11.sp,
            color = MutedSteel,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "COMPONENTES",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.sp,
                    color = MutedSteel
                )
                Text(
                    text = "${health.nodesUpCount}/${health.nodesTotalCount} ativos",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = CyberCyan
                )
            }
            Button(
                onClick = onOpenReports,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NocGlowBlue,
                    contentColor = IceWhite
                ),
                modifier = Modifier.testTag("noc_view_reports_button")
            ) {
                Text(
                    text = "RELATÓRIOS",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }
        }
    }
}

@Composable
fun NocInventoryCard(
    hops: List<TraceHop>,
    deviceDisplayName: String,
    destinationServiceName: String,
    gatewayIp: String,
    onOpenTopology: () -> Unit,
    onOpenNetTools: () -> Unit,
    modifier: Modifier = Modifier
) {
    val maxRtt = hops.mapNotNull { it.rttMs }.maxOrNull()?.coerceAtLeast(10.0) ?: 100.0
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, CardBorderBlue),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("noc_inventory_card")
    ) {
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
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(CyberCyan.copy(alpha = 0.14f))
                    ) {
                        Icon(Icons.Rounded.Hub, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(17.dp))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "INVENTÁRIO DA INFRAESTRUTURA",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp,
                            color = IceWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (hops.isEmpty()) "Aguardando rastreamento" else "${hops.size} componentes registrados",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.sp,
                            color = MutedSteel
                        )
                    }
                }
                Surface(
                    color = ElevatedSlate,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(0.8.dp, CardBorderBlue),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onOpenNetTools)
                ) {
                    Text(
                        text = "NETTOOLS",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = CyberCyan,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (hops.isEmpty()) {
                Surface(
                    color = ElevatedSlate.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.7.dp, CardBorderBlue),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Inicie um rastreamento acima para listar seu dispositivo, roteador local, CGNAT, servidores ISP e destino com métricas reais.",
                        fontSize = 11.sp,
                        color = MutedSteel,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                hops.take(6).forEachIndexed { idx, hop ->
                    NocInventoryRow(
                        hop = hop,
                        index = idx,
                        lastIndex = hops.lastIndex,
                        maxRtt = maxRtt,
                        deviceDisplayName = deviceDisplayName,
                        destinationServiceName = destinationServiceName,
                        gatewayIp = gatewayIp,
                        onClick = onOpenTopology
                    )
                    if (idx < minOf(hops.lastIndex, 5)) Spacer(modifier = Modifier.height(6.dp))
                }
            }
        }
    }
}

@Composable
private fun NocInventoryRow(
    hop: TraceHop,
    index: Int,
    lastIndex: Int,
    maxRtt: Double,
    deviceDisplayName: String,
    destinationServiceName: String,
    gatewayIp: String,
    onClick: () -> Unit
) {
    val badge = componentBadgeTag(hop, index, lastIndex, gatewayIp)
    val accent = when {
        hop.isOrigin -> EmeraldLive
        hop.isDestination -> ElectricCoral
        !hop.isRealIcmp -> AmberPacket
        else -> CyberCyan
    }
    val icon = when {
        hop.isOrigin -> Icons.Rounded.Smartphone
        hop.isDestination -> Icons.Rounded.Dns
        else -> Icons.Rounded.Router
    }
    val title = formatPacketTracerComponentName(
        hop = hop,
        index = index,
        lastIndex = lastIndex,
        deviceName = deviceDisplayName,
        destinationServiceName = destinationServiceName,
        gatewayIp = gatewayIp
    )
    val rttRatio = ((hop.rttMs ?: 0.0) / maxRtt).toFloat().coerceIn(0.08f, 1f)
    val healthRatio = when {
        hop.isOrigin -> 1f
        !hop.isRealIcmp -> 0.52f
        (hop.rttMs ?: 0.0) > 120.0 -> 0.45f
        (hop.rttMs ?: 0.0) > 60.0 -> 0.72f
        else -> 0.94f
    }

    Surface(
        color = ElevatedSlate,
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(0.75.dp, CardBorderBlue),
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(accent.copy(alpha = 0.14f))
            ) {
                Icon(icon, contentDescription = badge, tint = accent, modifier = Modifier.size(16.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = IceWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${hop.ip} • $badge",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 9.sp,
                    color = MutedSteel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.width(82.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiniBar(progress = healthRatio, color = EmeraldLive, modifier = Modifier.width(42.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${(healthRatio * 100).toInt()}%",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.5.sp,
                        color = IceWhite
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiniBar(progress = rttRatio, color = accent, modifier = Modifier.width(42.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = hop.rttMs?.let { "${it.toInt()}ms" } ?: "—",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.5.sp,
                        color = MutedSteel
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniBar(progress: Float, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(4.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(DeepSpaceNavy)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.coerceIn(0.05f, 1f))
                .height(4.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(color)
        )
    }
}

private data class HackerTraceNode(
    val hexId: String,
    val ipCode: String,
    val metaCode: String,
    val color: Color,
    val isOrigin: Boolean = false,
    val isDestination: Boolean = false
)

@Composable
fun NocMiniTopoMapCard(
    hops: List<TraceHop>,
    isTracing: Boolean = false,
    localIp: String = "",
    gatewayIp: String = "",
    targetInput: String = "",
    onOpenFullTopology: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cleanTarget = remember(targetInput) {
        targetInput.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .ifBlank { "TARGET" }
    }

    val traceNodes = remember(hops, localIp, gatewayIp, cleanTarget) {
        if (hops.isNotEmpty()) {
            val sampled = if (hops.size <= 7) {
                hops
            } else {
                buildList {
                    add(hops.first())
                    val middle = hops.subList(1, hops.lastIndex)
                    val picks = 5
                    for (i in 0 until picks) {
                        val idx = ((i.toFloat() / (picks - 1).coerceAtLeast(1)) * middle.lastIndex)
                            .toInt()
                            .coerceIn(0, middle.lastIndex)
                        add(middle[idx])
                    }
                    add(hops.last())
                }
            }
            sampled.mapIndexed { idx, hop ->
                val hex = idx.toString(16).uppercase().padStart(2, '0')
                val meta = when {
                    hop.isOrigin -> "SRC::UP"
                    hop.isDestination -> hop.rttMs?.let { "END:${it.toInt()}ms" } ?: "END::OK"
                    !hop.isRealIcmp -> "NAT::${hop.ttlAtHop}"
                    hop.rttMs != null -> "${hop.rttMs.toInt()}ms"
                    else -> "* * *"
                }
                val color = when {
                    hop.isOrigin -> EmeraldLive
                    hop.isDestination -> ElectricCoral
                    !hop.isRealIcmp -> AmberPacket
                    else -> CyberCyan
                }
                HackerTraceNode(
                    hexId = "0x$hex",
                    ipCode = hop.ip.ifBlank { "0.0.0.0" },
                    metaCode = meta,
                    color = color,
                    isOrigin = hop.isOrigin,
                    isDestination = hop.isDestination
                )
            }
        } else {
            val src = localIp.ifBlank { "127.0.0.1" }
            val gw = gatewayIp.ifBlank { "GATEWAY" }
            listOf(
                HackerTraceNode("0x00", src, "SRC::UP", EmeraldLive, isOrigin = true),
                HackerTraceNode("0x01", gw, "GW::WAIT", AmberPacket),
                HackerTraceNode("0x02", cleanTarget, "ICMP::?", CyberCyan, isDestination = true)
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "hacker_trace_loop")
    val traceProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isTracing) 2600 else 4400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "trace_draw_progress"
    )
    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "trace_pulse"
    )
    val rainOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "code_rain_offset"
    )

    val textMeasurer = rememberTextMeasurer()
    val activeNodeIdx = ((traceProgress * traceNodes.size).toInt()).coerceIn(0, traceNodes.lastIndex)
    val activeNode = traceNodes[activeNodeIdx]

    val statusText = when {
        isTracing -> "TRACE::ACTIVE"
        hops.isNotEmpty() -> "TRACE::LOCK"
        else -> "ICMP::SCAN"
    }
    val statusColor = when {
        isTracing -> AmberPacket
        hops.isNotEmpty() -> EmeraldLive
        else -> CyberCyan
    }

    val rainTokens = remember(traceNodes, cleanTarget) {
        buildList {
            traceNodes.forEach { n ->
                add("${n.hexId} ${n.ipCode}")
            }
            add("ICMP::ECHO")
            add("TTL=64")
            add("SYN>ACK")
            add("TRACE:$cleanTarget")
            add("0x4F 0x50 0x45")
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF030A14)),
        border = BorderStroke(1.dp, EmeraldLive.copy(alpha = if (isTracing) 0.55f else 0.30f)),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenFullTopology)
            .testTag("noc_topo_map_card")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = EmeraldLive,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "TRACE // ${cleanTarget.uppercase().take(16)}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = IceWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    color = statusColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(0.75.dp, statusColor.copy(alpha = 0.55f))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(statusColor.copy(alpha = 0.45f + 0.55f * (1f - pulsePhase)))
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = statusText,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 7.8.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(198.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF02070E), Color(0xFF031018), Color(0xFF020810))
                        )
                    )
            ) {
                val w = size.width
                val h = size.height

                // Subtle CRT radar grid
                val gridColor = EmeraldLive.copy(alpha = 0.08f)
                val step = 20.dp.toPx()
                var gx = step
                while (gx < w) {
                    drawLine(gridColor, Offset(gx, 0f), Offset(gx, h), strokeWidth = 0.6f)
                    gx += step
                }
                var gy = step
                while (gy < h) {
                    drawLine(gridColor, Offset(0f, gy), Offset(w, gy), strokeWidth = 0.6f)
                    gy += step
                }

                // Faint hacker code rain derived from real telemetry
                val rainStyle = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 7.sp,
                    color = EmeraldLive.copy(alpha = 0.12f)
                )
                val columns = 4
                for (c in 0 until columns) {
                    val x = w * (0.04f + c * 0.25f)
                    for (r in 0 until 4) {
                        val rawY = ((rainOffset + c * 0.23f + r * 0.27f) % 1f) * (h + 24.dp.toPx()) - 12.dp.toPx()
                        val token = rainTokens[(c * 3 + r) % rainTokens.size]
                        val layout = textMeasurer.measure(
                            text = token,
                            style = rainStyle,
                            maxLines = 1,
                            softWrap = false
                        )
                        if (rawY + layout.size.height > 0f && rawY < h) {
                            drawText(
                                textLayoutResult = layout,
                                topLeft = Offset(x, rawY)
                            )
                        }
                    }
                }

                // Build stepped cyber-route coordinates from bottom (origin) to top (destination)
                val nodeCount = traceNodes.size
                val points = List(nodeCount) { idx ->
                    val progressY = if (nodeCount > 1) idx.toFloat() / (nodeCount - 1) else 0.5f
                    val y = h * (0.85f - progressY * 0.70f)
                    val x = when {
                        nodeCount <= 2 -> w * (if (idx == 0) 0.22f else 0.78f)
                        idx == 0 -> w * 0.14f
                        idx == nodeCount - 1 -> w * 0.86f
                        idx % 2 == 1 -> w * 0.34f
                        else -> w * 0.66f
                    }
                    Offset(x, y)
                }

                // Orthogonal circuit-board trace path
                val fullPath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 1 until points.size) {
                        val prev = points[i - 1]
                        val curr = points[i]
                        val midY = (prev.y + curr.y) * 0.5f
                        lineTo(prev.x, midY)
                        lineTo(curr.x, midY)
                        lineTo(curr.x, curr.y)
                    }
                }

                // Unreached faint guide track (dashed)
                drawPath(
                    path = fullPath,
                    color = CyberCyan.copy(alpha = 0.20f),
                    style = Stroke(
                        width = 1.3.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                )

                // Progressive glowing traced path
                val pathMeasure = PathMeasure()
                pathMeasure.setPath(fullPath, false)
                val totalLen = pathMeasure.length
                val tracedLen = (totalLen * traceProgress).coerceAtLeast(1f)
                val tracedPath = Path()
                pathMeasure.getSegment(0f, tracedLen, tracedPath, true)

                val traceBrush = Brush.linearGradient(
                    colors = listOf(EmeraldLive, CyberCyan, if (hops.isNotEmpty()) ElectricCoral else CyberCyan),
                    start = points.first(),
                    end = points.last()
                )
                drawPath(
                    path = tracedPath,
                    brush = traceBrush,
                    alpha = 0.26f,
                    style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = tracedPath,
                    brush = traceBrush,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Draw nodes + pure code-only labels
                val codeStyle = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 7.4.sp,
                    fontWeight = FontWeight.Bold
                )
                val metaStyle = TextStyle(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 6.2.sp
                )

                points.forEachIndexed { idx, pt ->
                    val node = traceNodes[idx]
                    val nodeThreshold = if (nodeCount > 1) idx.toFloat() / (nodeCount - 1) else 0f
                    val reached = traceProgress >= nodeThreshold - 0.03f
                    val isCurrent = idx == activeNodeIdx
                    val nodeRadius = when {
                        node.isOrigin || node.isDestination -> 5.8.dp.toPx()
                        else -> 4.3.dp.toPx()
                    }
                    val activeAlpha = if (reached) 1f else 0.42f

                    if (isCurrent) {
                        drawCircle(
                            color = node.color.copy(alpha = 0.45f * (1f - pulsePhase)),
                            radius = nodeRadius + pulsePhase * 12.dp.toPx(),
                            center = pt,
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                    }
                    drawCircle(node.color.copy(alpha = 0.22f * activeAlpha), radius = nodeRadius * 2f, center = pt)
                    drawCircle(Color(0xFF020810), radius = nodeRadius, center = pt)
                    drawCircle(
                        node.color.copy(alpha = activeAlpha),
                        radius = nodeRadius,
                        center = pt,
                        style = Stroke(width = 1.8.dp.toPx())
                    )

                    val labelText = "${node.hexId} ${node.ipCode}"
                    val labelLayout = textMeasurer.measure(
                        text = labelText,
                        style = codeStyle.copy(color = if (reached) IceWhite else MutedSteel.copy(alpha = 0.65f))
                    )
                    val metaLayout = textMeasurer.measure(
                        text = node.metaCode,
                        style = metaStyle.copy(color = node.color.copy(alpha = if (reached) 0.95f else 0.5f))
                    )
                    val boxW = maxOf(labelLayout.size.width, metaLayout.size.width) + 10.dp.toPx()
                    val boxH = labelLayout.size.height + metaLayout.size.height + 4.dp.toPx()
                    val placeLeft = pt.x > w * 0.55f
                    val bx = if (placeLeft) {
                        (pt.x - nodeRadius - 6.dp.toPx() - boxW).coerceAtLeast(4.dp.toPx())
                    } else {
                        (pt.x + nodeRadius + 6.dp.toPx()).coerceAtMost(w - boxW - 4.dp.toPx())
                    }
                    val by = (pt.y - boxH / 2f).coerceIn(3.dp.toPx(), h - boxH - 3.dp.toPx())

                    drawRoundRect(
                        color = Color(0xFF04101C).copy(alpha = 0.84f),
                        topLeft = Offset(bx, by),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                    drawRoundRect(
                        color = node.color.copy(alpha = if (isCurrent) 0.72f else 0.28f),
                        topLeft = Offset(bx, by),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        style = Stroke(width = 0.8.dp.toPx())
                    )
                    drawText(
                        textLayoutResult = labelLayout,
                        topLeft = Offset(bx + 5.dp.toPx(), by + 2.dp.toPx())
                    )
                    drawText(
                        textLayoutResult = metaLayout,
                        topLeft = Offset(bx + 5.dp.toPx(), by + 2.dp.toPx() + labelLayout.size.height)
                    )
                }

                // Moving glowing trace head packet dot
                val headPos = pathMeasure.getPosition(tracedLen.coerceIn(0f, totalLen))
                if (headPos != Offset.Unspecified) {
                    drawCircle(
                        color = EmeraldLive.copy(alpha = 0.35f),
                        radius = 8.dp.toPx(),
                        center = headPos
                    )
                    drawCircle(
                        color = IceWhite,
                        radius = 2.8.dp.toPx(),
                        center = headPos
                    )
                }

                // Subtle horizontal CRT scanlines
                val scanColor = Color.Black.copy(alpha = 0.20f)
                var sy = 0f
                while (sy < h) {
                    drawLine(scanColor, Offset(0f, sy), Offset(w, sy), strokeWidth = 1f)
                    sy += 4.dp.toPx()
                }
            }

            Spacer(modifier = Modifier.height(7.dp))

            // Hacker terminal live readout strip
            Surface(
                color = Color(0xFF02070E),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(0.7.dp, EmeraldLive.copy(alpha = 0.26f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "> trace ${activeNode.hexId} ${activeNode.ipCode} [${activeNode.metaCode}]",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = EmeraldLive,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }

            Spacer(modifier = Modifier.height(7.dp))
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                LegendDot("SRC:0x00", EmeraldLive)
                LegendDot("HOP:ICMP", CyberCyan)
                LegendDot("NAT:GW", AmberPacket)
                LegendDot("DST:END", ElectricCoral)
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 8.sp,
            color = MutedSteel
        )
    }
}
