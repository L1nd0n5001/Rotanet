package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Router
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DnsInspection
import com.example.model.PacketTracerBuilder
import com.example.model.PacketTracerEvent
import com.example.model.ProtocolFilter
import com.example.model.TraceHop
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
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private enum class PtDeviceKind {
    CLIENT_DEVICE,
    LOCAL_GATEWAY,
    CISCO_ROUTER,
    WAN_CLOUD,
    DNS_SERVER,
    DEST_SERVER
}

private data class PtTopologyNode(
    val id: String,
    val hopIndex: Int?,
    val title: String,
    val subtitleMeaning: String,
    val subtitleIp: String,
    val badge: String?,
    val kind: PtDeviceKind,
    val worldX: Float,
    val worldY: Float,
    val accent: Color,
    val isEstimated: Boolean = false,
    val isActiveForFilter: Boolean = true
)

@Composable
fun PacketTracerCanvas(
    visibleHops: List<TraceHop>,
    filteredHops: List<TraceHop>,
    dns: DnsInspection?,
    activeFilter: ProtocolFilter,
    selectedHopIndex: Int?,
    isSimulationMode: Boolean,
    pduEvents: List<PacketTracerEvent>,
    activePduEventIndex: Int,
    packetProgress: Float,
    onHopSelected: (Int?) -> Unit,
    onToggleSimulationMode: (Boolean) -> Unit,
    onOpenFilterSheet: () -> Unit,
    onInspectPdu: (PacketTracerEvent) -> Unit,
    onStartDemoTrace: () -> Unit,
    modifier: Modifier = Modifier,
    deviceDisplayName: String = "Celular J6 • Aluno",
    devicePresentation: String = "",
    destinationServiceName: String = "",
    gatewayIp: String = "",
    wifiSsid: String = ""
) {
    val textMeasurer = rememberTextMeasurer()

    var zoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var canvasSize by remember { mutableStateOf(Size(1f, 1f)) }

    val pulseTransition = rememberInfiniteTransition(label = "pt_pulse")
    val pulseRadius by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pt_radar"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF060C1B))
            .testTag("packet_tracer_canvas")
    ) {
        val cols = if (maxWidth < 540.dp) 2 else 3

        // Build deterministic logical topology nodes
        val topology = remember(
            visibleHops,
            filteredHops,
            dns,
            activeFilter,
            deviceDisplayName,
            destinationServiceName,
            gatewayIp,
            wifiSsid,
            cols
        ) {
            buildTopologyNodes(
                visibleHops = visibleHops,
                filteredHops = filteredHops,
                dns = dns,
                activeFilter = activeFilter,
                deviceDisplayName = deviceDisplayName,
                destinationServiceName = destinationServiceName,
                gatewayIp = gatewayIp,
                wifiSsid = wifiSsid,
                cols = cols
            )
        }
        val nodeById = remember(topology) { topology.associateBy { it.id } }

        // Reset pan/zoom when new trace starts or hop count changes significantly
        LaunchedEffect(visibleHops.size) {
            zoom = 1f
            panOffset = Offset.Zero
        }

        val activePdu = pduEvents.getOrNull(activePduEventIndex)

        // Compute world bounds to auto-fit into viewport
        val worldBounds = remember(topology) {
            if (topology.isEmpty()) {
                Triple(0f, 0f, 600f to 400f)
            } else {
                val minX = topology.minOf { it.worldX } - 105f
                val maxX = topology.maxOf { it.worldX } + 105f
                val minY = topology.minOf { it.worldY } - 85f
                val maxY = topology.maxOf { it.worldY } + 125f
                Triple(minX, minY, max(340f, maxX - minX) to max(280f, maxY - minY))
            }
        }

        fun worldToScreen(wx: Float, wy: Float): Offset {
            val (minX, minY, span) = worldBounds
            val (worldW, worldH) = span
            val baseScale = min(canvasSize.width / worldW, canvasSize.height / worldH) * 0.90f
            val effectiveScale = baseScale * zoom
            val centerX = canvasSize.width * 0.5f + panOffset.x
            val centerY = canvasSize.height * 0.5f + panOffset.y
            val worldCenterX = minX + worldW * 0.5f
            val worldCenterY = minY + worldH * 0.5f
            return Offset(
                x = centerX + (wx - worldCenterX) * effectiveScale,
                y = centerY + (wy - worldCenterY) * effectiveScale
            )
        }

        Box(modifier = Modifier.fillMaxSize()) {
        if (visibleHops.isEmpty()) {
            // Blueprint grid + Packet Tracer empty workspace onboarding
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawBlueprintGrid(Offset.Zero, 1f)
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                Surface(
                    color = MidnightSurface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.55f))
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(20.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Router,
                            contentDescription = null,
                            tint = CyberCyan,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Workspace Lógico • Estilo Packet Tracer",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Digite um IP ou URL acima para montar a topologia lógica com roteadores, servidor DNS, cabos WAN/Ethernet e simulação de PDUs.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MutedSteel
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onStartDemoTrace,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyberCyan,
                                contentColor = DeepSpaceNavy
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("pt_demo_trace_button")
                        ) {
                            Text(
                                text = "Simular Topologia (google.com)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(topology) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            zoom = (zoom * gestureZoom).coerceIn(0.65f, 2.8f)
                            panOffset += pan
                        }
                    }
                    .pointerInput(topology, filteredHops, activePdu, packetProgress) {
                        detectTapGestures { tapOffset ->
                            // 1. Check if user tapped close to an active PDU envelope
                            val pduScreenPos = computeActivePduScreenOffset(
                                activePdu = activePdu,
                                visibleHops = visibleHops,
                                nodeById = nodeById,
                                packetProgress = packetProgress,
                                isSimulationMode = isSimulationMode,
                                worldToScreen = ::worldToScreen
                            )
                            if (pduScreenPos != null && hypot(tapOffset.x - pduScreenPos.x, tapOffset.y - pduScreenPos.y) <= 44.dp.toPx()) {
                                activePdu?.let { onInspectPdu(it) }
                                return@detectTapGestures
                            }

                            // 2. Otherwise check tapped topology node
                            val hitThreshold = 44.dp.toPx()
                            var bestNode: PtTopologyNode? = null
                            var bestDist = Float.MAX_VALUE
                            topology.forEach { node ->
                                val screenPt = worldToScreen(node.worldX, node.worldY)
                                val dist = hypot(tapOffset.x - screenPt.x, tapOffset.y - screenPt.y)
                                if (dist < hitThreshold && dist < bestDist) {
                                    bestDist = dist
                                    bestNode = node
                                }
                            }

                            when {
                                bestNode == null -> onHopSelected(null)
                                bestNode!!.kind == PtDeviceKind.DNS_SERVER -> {
                                    val dnsPdu = pduEvents.firstOrNull { it.filterCategory == ProtocolFilter.DNS }
                                    if (dnsPdu != null) {
                                        onInspectPdu(dnsPdu)
                                    }
                                }
                                bestNode!!.hopIndex != null -> {
                                    val targetHop = visibleHops.getOrNull(bestNode!!.hopIndex!!)
                                    val filteredIdx = if (targetHop != null) {
                                        filteredHops.indexOfFirst {
                                            it.hopNumber == targetHop.hopNumber && it.ip == targetHop.ip
                                        }
                                    } else -1
                                    if (filteredIdx >= 0) {
                                        onHopSelected(filteredIdx)
                                    }
                                }
                            }
                        }
                    }
            ) {
                canvasSize = size
                drawBlueprintGrid(panOffset, zoom)

                // Draw DNS branch cable (PC-Aluno <-> DNS-Server)
                val originNode = nodeById[PacketTracerBuilder.nodeIdForHopIndex(0)]
                val dnsNode = nodeById[PacketTracerBuilder.DNS_NODE_ID]
                if (originNode != null && dnsNode != null) {
                    val p1 = worldToScreen(originNode.worldX, originNode.worldY)
                    val p2 = worldToScreen(dnsNode.worldX, dnsNode.worldY)
                    val dnsHighlighted = activeFilter == ProtocolFilter.ALL || activeFilter == ProtocolFilter.DNS
                    drawPacketTracerCable(
                        start = p1,
                        end = p2,
                        isWanSerial = false,
                        isEstimated = false,
                        isHighlighted = dnsHighlighted,
                        portLeft = "eth0",
                        portRight = "UDP/53",
                        textMeasurer = textMeasurer
                    )
                }

                // Draw sequential backbone cables along visibleHops
                for (i in 0 until visibleHops.lastIndex) {
                    val a = nodeById[PacketTracerBuilder.nodeIdForHopIndex(i)] ?: continue
                    val b = nodeById[PacketTracerBuilder.nodeIdForHopIndex(i + 1)] ?: continue
                    val p1 = worldToScreen(a.worldX, a.worldY)
                    val p2 = worldToScreen(b.worldX, b.worldY)
                    val isWanSerial = i > 0
                    val isEstimated = a.isEstimated || b.isEstimated
                    val highlighted = a.isActiveForFilter && b.isActiveForFilter
                    drawPacketTracerCable(
                        start = p1,
                        end = p2,
                        isWanSerial = isWanSerial,
                        isEstimated = isEstimated,
                        isHighlighted = highlighted,
                        portLeft = if (i == 0) "Fa0/0" else "Se0/$i",
                        portRight = if (i + 1 == visibleHops.lastIndex) "Gi0/1" else "Gi0/0",
                        textMeasurer = textMeasurer
                    )
                }

                // Draw nodes with Cisco Packet Tracer icons
                val selectedHopObj = selectedHopIndex?.let { filteredHops.getOrNull(it) }
                topology.forEach { node ->
                    val screenPos = worldToScreen(node.worldX, node.worldY)
                    val isSelected = node.hopIndex != null && selectedHopObj != null &&
                        visibleHops.getOrNull(node.hopIndex)?.let {
                            it.hopNumber == selectedHopObj.hopNumber && it.ip == selectedHopObj.ip
                        } == true
                    val isPduEndpoint = isSimulationMode && activePdu != null &&
                        (activePdu.fromNodeId == node.id || activePdu.toNodeId == node.id)

                    val alpha = if (node.isActiveForFilter || isPduEndpoint) 1f else 0.35f

                    if (isSelected) {
                        val ringR = 30.dp.toPx() + pulseRadius * 18.dp.toPx()
                        drawCircle(
                            color = node.accent.copy(alpha = (1f - pulseRadius) * 0.55f),
                            radius = ringR,
                            center = screenPos,
                            style = Stroke(width = 2.dp.toPx())
                        )
                        // Cisco Packet Tracer selection corner brackets
                        drawSelectionBrackets(screenPos, 30.dp.toPx(), node.accent)
                    } else if (isPduEndpoint) {
                        drawCircle(
                            color = pduProtocolColor(activePdu!!.protocol).copy(alpha = 0.25f),
                            radius = 30.dp.toPx(),
                            center = screenPos
                        )
                    }

                    drawPtDeviceIcon(
                        node = node,
                        center = screenPos,
                        alpha = alpha,
                        isSelected = isSelected
                    )
                    drawPtDeviceLabels(
                        node = node,
                        center = screenPos,
                        alpha = alpha,
                        textMeasurer = textMeasurer
                    )
                }

                // Draw animated PDU Envelope (Simulation Mode) or Realtime Pulse
                if (isSimulationMode && activePdu != null) {
                    val pduPos = computeActivePduScreenOffset(
                        activePdu = activePdu,
                        visibleHops = visibleHops,
                        nodeById = nodeById,
                        packetProgress = packetProgress,
                        isSimulationMode = true,
                        worldToScreen = ::worldToScreen
                    )
                    if (pduPos != null) {
                        drawPduEnvelope(
                            center = pduPos,
                            protocol = activePdu.protocol,
                            color = pduProtocolColor(activePdu.protocol),
                            textMeasurer = textMeasurer
                        )
                    }
                } else if (visibleHops.size >= 2) {
                    val pos = interpolateMultiHop(
                        nodeIds = visibleHops.indices.map { PacketTracerBuilder.nodeIdForHopIndex(it) },
                        nodeById = nodeById,
                        progress = packetProgress,
                        worldToScreen = ::worldToScreen
                    )
                    if (pos != null) {
                        drawPduEnvelope(
                            center = pos,
                            protocol = if (activeFilter == ProtocolFilter.ALL) "PKT" else activeFilter.label,
                            color = protocolFilterAccent(activeFilter),
                            textMeasurer = textMeasurer
                        )
                    }
                }
            }
        }

        // Top-Left Packet Tracer Workspace HUD
        Surface(
            color = MidnightSurface.copy(alpha = 0.90f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, CardBorderBlue),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text(
                    text = if (visibleHops.isEmpty()) {
                        "PACKET TRACER • LÓGICO"
                    } else {
                        "${deviceDisplayName.take(14)} → ${destinationServiceName.take(16)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan
                )
                Text(
                    text = if (visibleHops.isEmpty()) {
                        devicePresentation.ifBlank { "Aguardando destino" }.take(34)
                    } else {
                        "${topology.size} nós • ${pduEvents.size} PDUs"
                    },
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = IceWhite
                )
            }
        }

        // Top-Right Mode Switch (Realtime vs Simulation) + PDU List Toggle
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
        ) {
            // Realtime / Simulation Switcher
            Surface(
                color = MidnightSurface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, CardBorderBlue)
            ) {
                Row(modifier = Modifier.padding(3.dp)) {
                    ModePill(
                        label = "Realtime",
                        selected = !isSimulationMode,
                        accent = EmeraldLive,
                        onClick = { onToggleSimulationMode(false) },
                        testTag = "pt_mode_realtime"
                    )
                    ModePill(
                        label = "Simulação",
                        selected = isSimulationMode,
                        accent = AmberPacket,
                        onClick = { onToggleSimulationMode(true) },
                        testTag = "pt_mode_simulation"
                    )
                }
            }

            // Protocol Filter Bottom Sheet Trigger
            val filterAccent = protocolFilterAccent(activeFilter)
            Surface(
                color = if (activeFilter != ProtocolFilter.ALL) filterAccent.copy(alpha = 0.22f) else MidnightSurface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (activeFilter != ProtocolFilter.ALL) filterAccent else CardBorderBlue),
                modifier = Modifier
                    .clickable(onClick = onOpenFilterSheet)
                    .testTag("pt_open_filter_sheet")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FilterAlt,
                        contentDescription = "Filtrar protocolos",
                        tint = if (activeFilter != ProtocolFilter.ALL) filterAccent else IceWhite,
                        modifier = Modifier.size(16.dp)
                    )
                    if (activeFilter != ProtocolFilter.ALL) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = activeFilter.label,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = filterAccent
                        )
                    }
                }
            }
        }

        // Bottom-Left Quick Inspect PDU chip (when active PDU exists)
        if (visibleHops.isNotEmpty() && activePdu != null) {
            val pduColor = pduProtocolColor(activePdu.protocol)
            Surface(
                color = MidnightSurface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, pduColor.copy(alpha = 0.75f)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .clickable { onInspectPdu(activePdu) }
                    .testTag("pt_inspect_active_pdu")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MailOutline,
                        contentDescription = "Inspecionar PDU",
                        tint = pduColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${activePdu.protocol} • Inspecionar OSI",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = IceWhite
                    )
                }
            }
        }

        // Bottom-Right Compact Zoom Controls
        if (visibleHops.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
            ) {
                SmallPtIconBtn(Icons.Default.Add, "Aumentar zoom") {
                    zoom = (zoom * 1.25f).coerceAtMost(2.8f)
                }
                SmallPtIconBtn(Icons.Default.Remove, "Diminuir zoom") {
                    zoom = (zoom / 1.25f).coerceAtLeast(0.65f)
                }
                SmallPtIconBtn(Icons.Default.CenterFocusStrong, "Ajustar topologia") {
                    zoom = 1f
                    panOffset = Offset.Zero
                }
            }
        }
        }
    }
}

@Composable
private fun ModePill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.22f) else Color.Transparent,
        shape = RoundedCornerShape(7.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) accent else MutedSteel,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SmallPtIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    Surface(
        color = MidnightSurface.copy(alpha = 0.9f),
        shape = CircleShape,
        border = BorderStroke(1.dp, CardBorderBlue),
        modifier = Modifier.size(36.dp)
    ) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = IceWhite,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

private fun buildTopologyNodes(
    visibleHops: List<TraceHop>,
    filteredHops: List<TraceHop>,
    dns: DnsInspection?,
    activeFilter: ProtocolFilter,
    deviceDisplayName: String,
    destinationServiceName: String,
    gatewayIp: String = "",
    wifiSsid: String = "",
    cols: Int = 2
): List<PtTopologyNode> {
    if (visibleHops.isEmpty()) return emptyList()

    val activeSet = filteredHops.map { "${it.hopNumber}_${it.ip}" }.toSet()
    val nodes = mutableListOf<PtTopologyNode>()
    val colSpacing = if (cols == 2) 248f else 225f
    val rowSpacing = if (cols == 2) 204f else 188f
    val startX = 120f
    val hasDns = PacketTracerBuilder.shouldShowDnsNode(dns)
    val startY = if (hasDns) 200f else 120f

    if (hasDns && dns != null) {
        val dnsActive = activeFilter == ProtocolFilter.ALL || activeFilter == ProtocolFilter.DNS
        val dnsTitle = dns.dnsServerName.ifBlank { "DNS = Tradutor IP" }
        val dnsAddr = dns.dnsServerIp.ifBlank { "UDP/53" }
        nodes += PtTopologyNode(
            id = PacketTracerBuilder.DNS_NODE_ID,
            hopIndex = null,
            title = dnsTitle,
            subtitleMeaning = "Servidor DNS (UDP/53)",
            subtitleIp = "$dnsAddr • ${dns.durationMs}ms",
            badge = "DNS",
            kind = PtDeviceKind.DNS_SERVER,
            worldX = startX + colSpacing * 0.5f,
            worldY = 66f,
            accent = IndigoNode,
            isActiveForFilter = dnsActive
        )
    }

    val lastIdx = visibleHops.lastIndex
    visibleHops.forEachIndexed { idx, hop ->
        val row = idx / cols
        val colInRow = idx % cols
        val col = if (row % 2 == 0) colInRow else (cols - 1 - colInRow)
        val wx = startX + col * colSpacing
        val wy = startY + row * rowSpacing

        val cleanIp = hop.ip.removeSuffix("*").substringBefore(" ").trim()
        val isGw = !hop.isOrigin && !hop.isDestination && (
            (gatewayIp.isNotBlank() && cleanIp == gatewayIp) ||
                (gatewayIp.isBlank() && idx == 1 && com.example.model.isPrivateIpv4(cleanIp))
            )

        val kind = when {
            hop.isOrigin -> PtDeviceKind.CLIENT_DEVICE
            hop.isDestination || idx == lastIdx -> PtDeviceKind.DEST_SERVER
            !hop.isRealIcmp -> PtDeviceKind.WAN_CLOUD
            isGw -> PtDeviceKind.LOCAL_GATEWAY
            else -> PtDeviceKind.CISCO_ROUTER
        }

        val accent = when {
            hop.isOrigin -> EmeraldLive
            hop.isDestination -> ElectricCoral
            !hop.isRealIcmp -> AmberPacket
            else -> CyberCyan
        }

        val isActive = activeFilter == ProtocolFilter.ALL || activeSet.contains("${hop.hopNumber}_${hop.ip}")
        val title = com.example.model.formatPacketTracerComponentName(
            hop = hop,
            index = idx,
            lastIndex = lastIdx,
            deviceName = deviceDisplayName,
            destinationServiceName = destinationServiceName,
            gatewayIp = gatewayIp
        )
        val meaning = com.example.model.formatComponentRoleSubtitle(
            hop = hop,
            wifiSsid = wifiSsid,
            gatewayIp = gatewayIp,
            destinationServiceName = destinationServiceName
        )
        val identifier = com.example.model.shortNodeIdentifier(hop)
        val tag = com.example.model.componentBadgeTag(hop, idx, lastIdx, gatewayIp)
        val rttText = hop.livePingMs?.let { "${"%.0f".format(it)}ms" }
            ?: hop.rttMs?.takeIf { it > 0 }?.let { "${"%.0f".format(it)}ms" }
        val nodeBadge = if (rttText != null && tag != "ORIG") "$tag • $rttText" else tag

        nodes += PtTopologyNode(
            id = PacketTracerBuilder.nodeIdForHopIndex(idx),
            hopIndex = idx,
            title = title,
            subtitleMeaning = meaning,
            subtitleIp = identifier,
            badge = nodeBadge,
            kind = kind,
            worldX = wx,
            worldY = wy,
            accent = accent,
            isEstimated = !hop.isRealIcmp,
            isActiveForFilter = isActive
        )
    }

    return nodes
}

private fun computeActivePduScreenOffset(
    activePdu: PacketTracerEvent?,
    visibleHops: List<TraceHop>,
    nodeById: Map<String, PtTopologyNode>,
    packetProgress: Float,
    isSimulationMode: Boolean,
    worldToScreen: (Float, Float) -> Offset
): Offset? {
    if (!isSimulationMode || activePdu == null) return null

    // Direct 2-node cable (e.g. DNS or hop-by-hop ICMP)
    if (activePdu.fromNodeId == PacketTracerBuilder.DNS_NODE_ID ||
        activePdu.toNodeId == PacketTracerBuilder.DNS_NODE_ID ||
        activePdu.filterCategory == ProtocolFilter.ICMP
    ) {
        val from = nodeById[activePdu.fromNodeId] ?: return null
        val to = nodeById[activePdu.toNodeId] ?: return null
        val p1 = worldToScreen(from.worldX, from.worldY)
        val p2 = worldToScreen(to.worldX, to.worldY)
        return Offset(
            x = p1.x + (p2.x - p1.x) * packetProgress,
            y = p1.y + (p2.y - p1.y) * packetProgress
        )
    }

    // End-to-end TCP / TLS / HTTP traverses the full router chain
    val forwardIds = visibleHops.indices.map { PacketTracerBuilder.nodeIdForHopIndex(it) }
    val pathIds = if (activePdu.fromNodeId == forwardIds.lastOrNull()) {
        forwardIds.reversed()
    } else {
        forwardIds
    }
    return interpolateMultiHop(pathIds, nodeById, packetProgress, worldToScreen)
}

private fun interpolateMultiHop(
    nodeIds: List<String>,
    nodeById: Map<String, PtTopologyNode>,
    progress: Float,
    worldToScreen: (Float, Float) -> Offset
): Offset? {
    if (nodeIds.size < 2) return null
    val points = nodeIds.mapNotNull { id ->
        nodeById[id]?.let { worldToScreen(it.worldX, it.worldY) }
    }
    if (points.size < 2) return null

    val segCount = points.size - 1
    val scaled = progress.coerceIn(0f, 0.9999f) * segCount
    val segIdx = scaled.toInt().coerceIn(0, segCount - 1)
    val t = scaled - segIdx
    val a = points[segIdx]
    val b = points[segIdx + 1]
    return Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
}

private fun DrawScope.drawBlueprintGrid(panOffset: Offset, zoom: Float) {
    val minorStep = (28.dp.toPx() * zoom).coerceIn(18f, 90f)
    val majorStep = minorStep * 4f

    val offsetX = ((panOffset.x % minorStep) + minorStep) % minorStep
    val offsetY = ((panOffset.y % minorStep) + minorStep) % minorStep

    var x = offsetX
    var col = 0
    while (x < size.width) {
        val isMajor = col % 4 == 0
        drawLine(
            color = if (isMajor) Color(0xFF15284B) else Color(0xFF0D1A35),
            start = Offset(x, 0f),
            end = Offset(x, size.height),
            strokeWidth = if (isMajor) 1.1f else 0.7f
        )
        x += minorStep
        col++
    }

    var y = offsetY
    var row = 0
    while (y < size.height) {
        val isMajor = row % 4 == 0
        drawLine(
            color = if (isMajor) Color(0xFF15284B) else Color(0xFF0D1A35),
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = if (isMajor) 1.1f else 0.7f
        )
        y += minorStep
        row++
    }
    val _unused = majorStep
}

private fun DrawScope.drawPacketTracerCable(
    start: Offset,
    end: Offset,
    isWanSerial: Boolean,
    isEstimated: Boolean,
    isHighlighted: Boolean,
    portLeft: String,
    portRight: String,
    textMeasurer: TextMeasurer
) {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val len = hypot(dx, dy).coerceAtLeast(1f)
    val ux = dx / len
    val uy = dy / len
    val px = -uy
    val py = ux

    val alpha = if (isHighlighted) 0.92f else 0.25f
    val cableColor = when {
        isEstimated -> AmberPacket.copy(alpha = alpha)
        isWanSerial -> ElectricCoral.copy(alpha = alpha)
        else -> CyberCyan.copy(alpha = alpha)
    }

    val nodeMargin = 28.dp.toPx().coerceAtMost(len * 0.28f)
    val pStart = Offset(start.x + ux * nodeMargin, start.y + uy * nodeMargin)
    val pEnd = Offset(end.x - ux * nodeMargin, end.y - uy * nodeMargin)

    if (isEstimated) {
        drawLine(
            color = cableColor,
            start = pStart,
            end = pEnd,
            strokeWidth = 2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f), 0f)
        )
    } else if (isWanSerial && len > 95.dp.toPx()) {
        // Classic Cisco Packet Tracer Serial WAN lightning-bolt zigzag in middle of link
        val mid = Offset((pStart.x + pEnd.x) * 0.5f, (pStart.y + pEnd.y) * 0.5f)
        val zigHalf = 14.dp.toPx()
        val z1 = Offset(mid.x - ux * zigHalf, mid.y - uy * zigHalf)
        val z2 = Offset(mid.x - ux * (zigHalf * 0.2f) + px * 7.dp.toPx(), mid.y - uy * (zigHalf * 0.2f) + py * 7.dp.toPx())
        val z3 = Offset(mid.x + ux * (zigHalf * 0.2f) - px * 7.dp.toPx(), mid.y + uy * (zigHalf * 0.2f) - py * 7.dp.toPx())
        val z4 = Offset(mid.x + ux * zigHalf, mid.y + uy * zigHalf)

        val path = Path().apply {
            moveTo(pStart.x, pStart.y)
            lineTo(z1.x, z1.y)
            lineTo(z2.x, z2.y)
            lineTo(z3.x, z3.y)
            lineTo(z4.x, z4.y)
            lineTo(pEnd.x, pEnd.y)
        }
        drawPath(
            path = path,
            color = cableColor,
            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    } else {
        drawLine(
            color = cableColor,
            start = pStart,
            end = pEnd,
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    // Green/Amber Link Status Triangles (Packet Tracer signature!)
    val triColor = if (isEstimated) AmberPacket.copy(alpha = alpha) else EmeraldLive.copy(alpha = alpha)
    val triSize = 5.5.dp.toPx()
    val ledOffset = 6.dp.toPx()
    drawLinkTriangle(Offset(pStart.x + ux * ledOffset, pStart.y + uy * ledOffset), ux, uy, triSize, triColor)
    drawLinkTriangle(Offset(pEnd.x - ux * ledOffset, pEnd.y - uy * ledOffset), -ux, -uy, triSize, triColor)

    // Subtle port label near start if link is spacious
    if (len > 110.dp.toPx() && isHighlighted) {
        val portStyle = TextStyle(
            fontFamily = JetBrainsMonoFamily,
            fontSize = 8.sp,
            color = MutedSteel.copy(alpha = 0.85f)
        )
        val measured = textMeasurer.measure(portLeft, portStyle)
        drawText(
            textLayoutResult = measured,
            topLeft = Offset(
                pStart.x + ux * 16.dp.toPx() - measured.size.width * 0.5f,
                pStart.y + uy * 16.dp.toPx() - 14.dp.toPx()
            )
        )
        val _unused = portRight
    }
}

private fun DrawScope.drawLinkTriangle(
    tip: Offset,
    ux: Float,
    uy: Float,
    sizePx: Float,
    color: Color
) {
    val px = -uy
    val py = ux
    val path = Path().apply {
        moveTo(tip.x + ux * sizePx, tip.y + uy * sizePx)
        lineTo(tip.x - ux * (sizePx * 0.6f) + px * (sizePx * 0.7f), tip.y - uy * (sizePx * 0.6f) + py * (sizePx * 0.7f))
        lineTo(tip.x - ux * (sizePx * 0.6f) - px * (sizePx * 0.7f), tip.y - uy * (sizePx * 0.6f) - py * (sizePx * 0.7f))
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawSelectionBrackets(center: Offset, half: Float, color: Color) {
    val arm = 8.dp.toPx()
    val stroke = 2.dp.toPx()
    val corners = listOf(
        Offset(center.x - half, center.y - half) to (1f to 1f),
        Offset(center.x + half, center.y - half) to (-1f to 1f),
        Offset(center.x - half, center.y + half) to (1f to -1f),
        Offset(center.x + half, center.y + half) to (-1f to -1f)
    )
    corners.forEach { (pt, dir) ->
        drawLine(color, pt, Offset(pt.x + arm * dir.first, pt.y), strokeWidth = stroke)
        drawLine(color, pt, Offset(pt.x, pt.y + arm * dir.second), strokeWidth = stroke)
    }
}

private fun DrawScope.drawPtDeviceIcon(
    node: PtTopologyNode,
    center: Offset,
    alpha: Float,
    isSelected: Boolean
) {
    val accent = node.accent.copy(alpha = alpha)
    val fillDark = Color(0xFF0E1B36).copy(alpha = alpha)
    val fillTop = Color(0xFF172B52).copy(alpha = alpha)

    when (node.kind) {
        PtDeviceKind.CISCO_ROUTER -> {
            // Iconic Cisco Router Puck (3D cylinder + 4 crossing arrows on top)
            val rx = 21.dp.toPx()
            val ry = 10.dp.toPx()
            val bodyH = 12.dp.toPx()

            // Side cylinder body
            drawRoundRect(
                color = fillDark,
                topLeft = Offset(center.x - rx, center.y - bodyH * 0.2f),
                size = Size(rx * 2f, bodyH),
                cornerRadius = CornerRadius(rx, ry)
            )
            drawOval(
                color = fillDark,
                topLeft = Offset(center.x - rx, center.y + bodyH * 0.2f - ry * 0.6f),
                size = Size(rx * 2f, ry * 1.5f)
            )
            // Top elliptical disc
            drawOval(
                color = fillTop,
                topLeft = Offset(center.x - rx, center.y - ry - bodyH * 0.25f),
                size = Size(rx * 2f, ry * 1.7f)
            )
            drawOval(
                color = accent,
                topLeft = Offset(center.x - rx, center.y - ry - bodyH * 0.25f),
                size = Size(rx * 2f, ry * 1.7f),
                style = Stroke(width = if (isSelected) 2.2.dp.toPx() else 1.5.dp.toPx())
            )
            // 4 Crossing Arrows (Packet Tracer signature!)
            val cy = center.y - bodyH * 0.25f
            val arrowColor = IceWhite.copy(alpha = alpha)
            drawLine(arrowColor, Offset(center.x - 10.dp.toPx(), cy - 3.dp.toPx()), Offset(center.x + 10.dp.toPx(), cy + 3.dp.toPx()), strokeWidth = 1.6.dp.toPx())
            drawLine(arrowColor, Offset(center.x - 10.dp.toPx(), cy + 3.dp.toPx()), Offset(center.x + 10.dp.toPx(), cy - 3.dp.toPx()), strokeWidth = 1.6.dp.toPx())
            // Arrowheads
            drawCircle(accent, radius = 2.dp.toPx(), center = Offset(center.x + 10.dp.toPx(), cy - 3.dp.toPx()))
            drawCircle(accent, radius = 2.dp.toPx(), center = Offset(center.x - 10.dp.toPx(), cy + 3.dp.toPx()))
        }

        PtDeviceKind.LOCAL_GATEWAY -> {
            // Wireless Home Router with 2 antennas
            val w = 36.dp.toPx()
            val h = 16.dp.toPx()
            drawLine(accent, Offset(center.x - 10.dp.toPx(), center.y - h * 0.5f), Offset(center.x - 12.dp.toPx(), center.y - 20.dp.toPx()), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            drawLine(accent, Offset(center.x + 10.dp.toPx(), center.y - h * 0.5f), Offset(center.x + 12.dp.toPx(), center.y - 20.dp.toPx()), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            drawRoundRect(
                color = fillTop,
                topLeft = Offset(center.x - w * 0.5f, center.y - h * 0.5f),
                size = Size(w, h),
                cornerRadius = CornerRadius(4.dp.toPx())
            )
            drawRoundRect(
                color = accent,
                topLeft = Offset(center.x - w * 0.5f, center.y - h * 0.5f),
                size = Size(w, h),
                cornerRadius = CornerRadius(4.dp.toPx()),
                style = Stroke(width = 1.6.dp.toPx())
            )
            // Status LEDs
            for (k in -1..1) {
                drawCircle(EmeraldLive.copy(alpha = alpha), radius = 1.8.dp.toPx(), center = Offset(center.x + k * 7.dp.toPx(), center.y))
            }
        }

        PtDeviceKind.CLIENT_DEVICE -> {
            // Laptop / Workstation Icon
            val screenW = 30.dp.toPx()
            val screenH = 20.dp.toPx()
            drawRoundRect(
                color = fillTop,
                topLeft = Offset(center.x - screenW * 0.5f, center.y - screenH * 0.7f),
                size = Size(screenW, screenH),
                cornerRadius = CornerRadius(3.dp.toPx())
            )
            drawRoundRect(
                color = accent,
                topLeft = Offset(center.x - screenW * 0.5f, center.y - screenH * 0.7f),
                size = Size(screenW, screenH),
                cornerRadius = CornerRadius(3.dp.toPx()),
                style = Stroke(width = 1.6.dp.toPx())
            )
            // Glowing inner screen
            drawRect(
                color = accent.copy(alpha = 0.25f * alpha),
                topLeft = Offset(center.x - screenW * 0.38f, center.y - screenH * 0.55f),
                size = Size(screenW * 0.76f, screenH * 0.68f)
            )
            // Base keyboard bar
            drawRoundRect(
                color = accent,
                topLeft = Offset(center.x - 20.dp.toPx(), center.y + screenH * 0.35f),
                size = Size(40.dp.toPx(), 5.dp.toPx()),
                cornerRadius = CornerRadius(2.dp.toPx())
            )
        }

        PtDeviceKind.DNS_SERVER, PtDeviceKind.DEST_SERVER -> {
            // Packet Tracer Server Tower Rack
            val w = 26.dp.toPx()
            val h = 34.dp.toPx()
            drawRoundRect(
                color = fillTop,
                topLeft = Offset(center.x - w * 0.5f, center.y - h * 0.5f),
                size = Size(w, h),
                cornerRadius = CornerRadius(4.dp.toPx())
            )
            drawRoundRect(
                color = accent,
                topLeft = Offset(center.x - w * 0.5f, center.y - h * 0.5f),
                size = Size(w, h),
                cornerRadius = CornerRadius(4.dp.toPx()),
                style = Stroke(width = 1.7.dp.toPx())
            )
            // Server rack bay slots + LEDs
            for (slot in 0..2) {
                val sy = center.y - h * 0.32f + slot * 9.dp.toPx()
                drawLine(
                    color = accent.copy(alpha = 0.5f * alpha),
                    start = Offset(center.x - w * 0.32f, sy),
                    end = Offset(center.x + w * 0.32f, sy),
                    strokeWidth = 2.dp.toPx()
                )
                drawCircle(
                    color = if (slot == 0) EmeraldLive.copy(alpha = alpha) else accent,
                    radius = 1.7.dp.toPx(),
                    center = Offset(center.x + w * 0.28f, sy - 3.dp.toPx())
                )
            }
        }

        PtDeviceKind.WAN_CLOUD -> {
            // Cloud Backbone Node
            val r1 = 13.dp.toPx()
            val r2 = 10.dp.toPx()
            drawCircle(fillTop, radius = r1, center = Offset(center.x, center.y - 4.dp.toPx()))
            drawCircle(fillTop, radius = r2, center = Offset(center.x - 11.dp.toPx(), center.y + 2.dp.toPx()))
            drawCircle(fillTop, radius = r2, center = Offset(center.x + 11.dp.toPx(), center.y + 2.dp.toPx()))
            drawRoundRect(
                color = fillTop,
                topLeft = Offset(center.x - 16.dp.toPx(), center.y - 2.dp.toPx()),
                size = Size(32.dp.toPx(), 14.dp.toPx()),
                cornerRadius = CornerRadius(6.dp.toPx())
            )
            drawRoundRect(
                color = accent,
                topLeft = Offset(center.x - 20.dp.toPx(), center.y - 13.dp.toPx()),
                size = Size(40.dp.toPx(), 26.dp.toPx()),
                cornerRadius = CornerRadius(13.dp.toPx()),
                style = Stroke(
                    width = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
            )
        }
    }
}

private fun DrawScope.drawPtDeviceLabels(
    node: PtTopologyNode,
    center: Offset,
    alpha: Float,
    textMeasurer: TextMeasurer
) {
    val maxLabelWidthPx = 152.dp.toPx().toInt().coerceAtLeast(110)
    val nameStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.Bold,
        color = IceWhite.copy(alpha = alpha),
        textAlign = TextAlign.Center
    )
    val meaningStyle = TextStyle(
        fontSize = 8.sp,
        color = MutedSteel.copy(alpha = 0.95f * alpha),
        textAlign = TextAlign.Center
    )
    val ipStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 8.sp,
        color = node.accent.copy(alpha = alpha),
        textAlign = TextAlign.Center
    )

    val titleLayout = textMeasurer.measure(
        text = node.title,
        style = nameStyle,
        overflow = TextOverflow.Ellipsis,
        maxLines = 2,
        constraints = Constraints(maxWidth = maxLabelWidthPx)
    )
    val meaningLayout = textMeasurer.measure(
        text = node.subtitleMeaning,
        style = meaningStyle,
        overflow = TextOverflow.Ellipsis,
        maxLines = 2,
        constraints = Constraints(maxWidth = maxLabelWidthPx)
    )
    val ipLayout = textMeasurer.measure(
        text = node.subtitleIp,
        style = ipStyle,
        overflow = TextOverflow.Ellipsis,
        maxLines = 2,
        constraints = Constraints(maxWidth = maxLabelWidthPx)
    )
    val labelTop = center.y + 22.dp.toPx()

    // Pill backing for crisp readability over grid lines
    val contentMaxW = max(titleLayout.size.width, max(meaningLayout.size.width, ipLayout.size.width))
    val pillW = contentMaxW + 14.dp.toPx()
    val pillH = titleLayout.size.height + meaningLayout.size.height + ipLayout.size.height + 8.dp.toPx()
    drawRoundRect(
        color = DeepSpaceNavy.copy(alpha = 0.90f * alpha),
        topLeft = Offset(center.x - pillW * 0.5f, labelTop),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(7.dp.toPx())
    )

    val padTop = labelTop + 3.dp.toPx()
    drawText(
        textLayoutResult = titleLayout,
        topLeft = Offset(center.x - titleLayout.size.width * 0.5f, padTop)
    )
    drawText(
        textLayoutResult = meaningLayout,
        topLeft = Offset(
            center.x - meaningLayout.size.width * 0.5f,
            padTop + titleLayout.size.height + 1.dp.toPx()
        )
    )
    drawText(
        textLayoutResult = ipLayout,
        topLeft = Offset(
            center.x - ipLayout.size.width * 0.5f,
            padTop + titleLayout.size.height + meaningLayout.size.height + 2.dp.toPx()
        )
    )

    // Small RTT/TTL badge above icon
    node.badge?.let { badge ->
        val badgeStyle = TextStyle(
            fontFamily = JetBrainsMonoFamily,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = DeepSpaceNavy
        )
        val m = textMeasurer.measure(badge, badgeStyle)
        val bw = m.size.width + 8.dp.toPx()
        val bh = m.size.height + 3.dp.toPx()
        val bx = center.x + 14.dp.toPx()
        val by = center.y - 26.dp.toPx()
        drawRoundRect(
            color = node.accent.copy(alpha = alpha),
            topLeft = Offset(bx, by),
            size = Size(bw, bh),
            cornerRadius = CornerRadius(4.dp.toPx())
        )
        drawText(m, topLeft = Offset(bx + 4.dp.toPx(), by + 1.5.dp.toPx()))
    }
}

private fun DrawScope.drawPduEnvelope(
    center: Offset,
    protocol: String,
    color: Color,
    textMeasurer: TextMeasurer
) {
    val w = 28.dp.toPx()
    val h = 19.dp.toPx()

    // Outer glow
    drawCircle(
        color = color.copy(alpha = 0.28f),
        radius = 22.dp.toPx(),
        center = center
    )

    // Envelope body
    val topLeft = Offset(center.x - w * 0.5f, center.y - h * 0.5f)
    drawRoundRect(
        color = color,
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = CornerRadius(3.dp.toPx())
    )
    drawRoundRect(
        color = IceWhite,
        topLeft = topLeft,
        size = Size(w, h),
        cornerRadius = CornerRadius(3.dp.toPx()),
        style = Stroke(width = 1.4.dp.toPx())
    )

    // Envelope V-flap lines
    val flapPath = Path().apply {
        moveTo(topLeft.x + 1.5f, topLeft.y + 1.5f)
        lineTo(center.x, center.y + 1.5.dp.toPx())
        lineTo(topLeft.x + w - 1.5f, topLeft.y + 1.5f)
    }
    drawPath(
        path = flapPath,
        color = DeepSpaceNavy,
        style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round)
    )

    // Protocol tag below envelope
    val tagStyle = TextStyle(
        fontFamily = JetBrainsMonoFamily,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        color = IceWhite
    )
    val measured = textMeasurer.measure(protocol, tagStyle)
    val pw = measured.size.width + 10.dp.toPx()
    val ph = measured.size.height + 4.dp.toPx()
    val py = center.y + h * 0.5f + 3.dp.toPx()
    drawRoundRect(
        color = MidnightSurface.copy(alpha = 0.95f),
        topLeft = Offset(center.x - pw * 0.5f, py),
        size = Size(pw, ph),
        cornerRadius = CornerRadius(5.dp.toPx())
    )
    drawRoundRect(
        color = color,
        topLeft = Offset(center.x - pw * 0.5f, py),
        size = Size(pw, ph),
        cornerRadius = CornerRadius(5.dp.toPx()),
        style = Stroke(width = 1.dp.toPx())
    )
    drawText(measured, topLeft = Offset(center.x - measured.size.width * 0.5f, py + 2.dp.toPx()))
}

fun pduProtocolColor(protocol: String): Color {
    val upper = protocol.uppercase()
    return when {
        upper.contains("DNS") || upper.contains("UDP") -> IndigoNode
        upper.contains("ICMP") -> AmberPacket
        upper.contains("TLS") -> EmeraldLive
        upper.contains("HTTP") -> ElectricCoral
        upper.contains("TCP") -> CyberCyan
        else -> CyberCyan
    }
}
