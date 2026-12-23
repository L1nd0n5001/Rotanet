package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RotateRight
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ProtocolFilter
import com.example.model.TraceHop
import com.example.network.Vec3
import com.example.network.WorldMapGeometry
import com.example.ui.theme.AmberPacket
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.IceWhite
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MutedSteel
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

@Composable
fun Globe3DCanvas(
    hops: List<TraceHop>,
    referenceRouteHops: List<TraceHop>,
    activeFilter: ProtocolFilter,
    selectedHopIndex: Int?,
    trackCameraOnSelection: Boolean,
    packetProgress: Float,
    protocolLabel: String,
    onHopSelected: (Int) -> Unit,
    onClearFilter: () -> Unit,
    modifier: Modifier = Modifier
) {
    var yawDeg by remember { mutableFloatStateOf(35f) }
    var pitchDeg by remember { mutableFloatStateOf(18f) }
    var zoomFactor by remember { mutableFloatStateOf(1.0f) }
    var autoSpin by remember { mutableStateOf(false) }

    val latestOnHopSelected by rememberUpdatedState(onHopSelected)
    val infiniteTransition = rememberInfiniteTransition(label = "globe_radar")
    val radarPulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "globe_radar_pulse"
    )

    // Center globe on first hop or midpoint of route when hops change
    LaunchedEffect(hops.size) {
        val focusGeo = hops.firstOrNull()?.geo ?: return@LaunchedEffect
        val lastGeo = hops.lastOrNull()?.geo ?: focusGeo
        val midLon = (focusGeo.longitude + lastGeo.longitude) / 2.0
        val midLat = (focusGeo.latitude + lastGeo.latitude) / 2.0
        yawDeg = -midLon.toFloat()
        pitchDeg = midLat.toFloat().coerceIn(-55f, 55f)
    }

    // Smoothly rotate globe to tracked hop node when selected
    LaunchedEffect(selectedHopIndex, trackCameraOnSelection) {
        if (!trackCameraOnSelection || selectedHopIndex == null) return@LaunchedEffect
        val geo = hops.getOrNull(selectedHopIndex)?.geo ?: return@LaunchedEffect
        autoSpin = false
        val startYaw = yawDeg
        val startPitch = pitchDeg
        val targetYaw = -geo.longitude.toFloat()
        val targetPitch = geo.latitude.toFloat().coerceIn(-65f, 65f)
        var dYaw = (targetYaw - startYaw) % 360f
        if (dYaw > 180f) dYaw -= 360f
        if (dYaw < -180f) dYaw += 360f
        val anim = Animatable(0f)
        anim.animateTo(1f, animationSpec = tween(480)) {
            yawDeg = startYaw + dYaw * value
            pitchDeg = startPitch + (targetPitch - startPitch) * value
        }
    }

    LaunchedEffect(autoSpin) {
        while (autoSpin) {
            kotlinx.coroutines.delay(16L)
            yawDeg = (yawDeg + 0.35f) % 360f
        }
    }

    val textMeasurer = rememberTextMeasurer()
    val projectedPins = remember { mutableListOf<Pair<Int, Offset>>() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0E1D3D), DeepSpaceNavy)
                )
            )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("globe_3d_canvas")
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        autoSpin = false
                        yawDeg = (yawDeg + dragAmount.x * 0.38f) % 360f
                        pitchDeg = (pitchDeg + dragAmount.y * 0.35f).coerceIn(-75f, 75f)
                    }
                }
                .pointerInput(hops) {
                    detectTapGestures { tapOffset ->
                        val hit = projectedPins.minByOrNull { (_, pos) ->
                            hypot((tapOffset.x - pos.x).toDouble(), (tapOffset.y - pos.y).toDouble())
                        }
                        if (hit != null) {
                            val dist = hypot((tapOffset.x - hit.second.x).toDouble(), (tapOffset.y - hit.second.y).toDouble())
                            if (dist < 64.0) {
                                latestOnHopSelected(hit.first)
                            }
                        }
                    }
                }
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val radius = min(size.width, size.height) * 0.39f * zoomFactor

            // Outer atmosphere glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        CyberCyan.copy(alpha = 0.24f),
                        CyberCyan.copy(alpha = 0.05f),
                        Color.Transparent
                    ),
                    center = Offset(cx, cy),
                    radius = radius * 1.25f
                ),
                radius = radius * 1.25f,
                center = Offset(cx, cy)
            )

            // Ocean sphere base with specular shading
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF13294B),
                        Color(0xFF0A162C),
                        Color(0xFF050A14)
                    ),
                    center = Offset(cx - radius * 0.28f, cy - radius * 0.28f),
                    radius = radius * 1.3f
                ),
                radius = radius,
                center = Offset(cx, cy)
            )

            // Graticule (Latitude / Longitude wireframe)
            for (lat in -60..60 step 30) {
                val path = Path()
                var started = false
                for (lon in -180..180 step 10) {
                    val rot = WorldMapGeometry.rotatePoint(
                        WorldMapGeometry.latLonToSphere(lat.toDouble(), lon.toDouble()),
                        yawDeg,
                        pitchDeg
                    )
                    if (rot.z > 0f) {
                        val sx = cx + rot.x * radius
                        val sy = cy - rot.y * radius
                        if (!started) {
                            path.moveTo(sx, sy)
                            started = true
                        } else {
                            path.lineTo(sx, sy)
                        }
                    } else {
                        started = false
                    }
                }
                drawPath(path, color = CyberCyan.copy(alpha = 0.12f), style = Stroke(width = 1.2f))
            }
            for (lon in -150..180 step 30) {
                val path = Path()
                var started = false
                for (lat in -85..85 step 5) {
                    val rot = WorldMapGeometry.rotatePoint(
                        WorldMapGeometry.latLonToSphere(lat.toDouble(), lon.toDouble()),
                        yawDeg,
                        pitchDeg
                    )
                    if (rot.z > 0f) {
                        val sx = cx + rot.x * radius
                        val sy = cy - rot.y * radius
                        if (!started) {
                            path.moveTo(sx, sy)
                            started = true
                        } else {
                            path.lineTo(sx, sy)
                        }
                    } else {
                        started = false
                    }
                }
                drawPath(path, color = CyberCyan.copy(alpha = 0.12f), style = Stroke(width = 1.2f))
            }

            // Continent polygons projected on 3D sphere
            for (continent in WorldMapGeometry.continents) {
                val polyPath = Path()
                var hasPoints = false
                var visibleCount = 0
                val projected = continent.map { (lat, lon) ->
                    val rot = WorldMapGeometry.rotatePoint(
                        WorldMapGeometry.latLonToSphere(lat, lon),
                        yawDeg,
                        pitchDeg
                    )
                    if (rot.z > -0.05f) visibleCount++
                    // Clamp slightly behind horizon so land silhouette stays clean on rim
                    val clampedX = rot.x
                    val clampedY = rot.y
                    val len = hypot(clampedX.toDouble(), clampedY.toDouble()).toFloat()
                    val sx = if (rot.z >= 0f) {
                        cx + clampedX * radius
                    } else if (len > 0.001f) {
                        cx + (clampedX / len) * radius
                    } else cx
                    val sy = if (rot.z >= 0f) {
                        cy - clampedY * radius
                    } else if (len > 0.001f) {
                        cy - (clampedY / len) * radius
                    } else cy
                    Offset(sx, sy)
                }

                if (visibleCount >= 2 && projected.isNotEmpty()) {
                    projected.forEachIndexed { idx, pt ->
                        if (idx == 0) {
                            polyPath.moveTo(pt.x, pt.y)
                            hasPoints = true
                        } else {
                            polyPath.lineTo(pt.x, pt.y)
                        }
                    }
                    if (hasPoints) {
                        polyPath.close()
                        drawPath(
                            path = polyPath,
                            color = Color(0xFF1A355B).copy(alpha = 0.85f)
                        )
                        drawPath(
                            path = polyPath,
                            color = CyberCyan.copy(alpha = 0.35f),
                            style = Stroke(width = 1.6f)
                        )
                    }
                }
            }

            // Globe rim highlight
            drawCircle(
                color = CyberCyan.copy(alpha = 0.45f),
                radius = radius,
                center = Offset(cx, cy),
                style = Stroke(width = 2.2f)
            )

            // Subtle reference physical route when a protocol filter is active
            if (activeFilter != ProtocolFilter.ALL) {
                val refGeoHops = referenceRouteHops.filter { it.geo != null }
                for (i in 0 until refGeoHops.size - 1) {
                    val g1 = refGeoHops[i].geo!!
                    val g2 = refGeoHops[i + 1].geo!!
                    val gcPts = WorldMapGeometry.interpolateGreatCircle(
                        g1.latitude, g1.longitude, g2.latitude, g2.longitude, 18
                    )
                    val screenPts = gcPts.map { (lat, lon) ->
                        val base = WorldMapGeometry.latLonToSphere(lat, lon)
                        val rot = WorldMapGeometry.rotatePoint(base, yawDeg, pitchDeg)
                        Offset(cx + rot.x * radius, cy - rot.y * radius) to (rot.z > -0.1f)
                    }
                    for (j in 0 until screenPts.size - 1) {
                        val (pA, visA) = screenPts[j]
                        val (pB, visB) = screenPts[j + 1]
                        if (visA && visB) {
                            drawLine(
                                color = MutedSteel.copy(alpha = 0.25f),
                                start = pA,
                                end = pB,
                                strokeWidth = 2f
                            )
                        }
                    }
                }
            }

            // Route 3D Elevated Great-Circle Arcs
            val geoHops = hops.filter { it.geo != null }
            val allArcPoints = mutableListOf<Pair<Vec3, Boolean>>() // rotated Vec3 + visible
            val filterAccent = protocolFilterAccent(activeFilter)

            for (i in 0 until geoHops.size - 1) {
                val h1 = geoHops[i]
                val h2 = geoHops[i + 1]
                val g1 = h1.geo!!
                val g2 = h2.geo!!
                val samples = 24
                val gcPoints = WorldMapGeometry.interpolateGreatCircle(
                    g1.latitude, g1.longitude, g2.latitude, g2.longitude, samples
                )

                val arcScreenPts = mutableListOf<Pair<Offset, Boolean>>()
                val isEstimatedSeg = !h1.isRealIcmp || !h2.isRealIcmp

                gcPoints.forEachIndexed { idx, (lat, lon) ->
                    val t = idx.toFloat() / samples.toFloat()
                    // Elevate arc smoothly above sphere surface
                    val lift = 1f + sin(t * Math.PI).toFloat() * 0.22f
                    val base = WorldMapGeometry.latLonToSphere(lat, lon)
                    val elevated = Vec3(base.x * lift, base.y * lift, base.z * lift)
                    val rot = WorldMapGeometry.rotatePoint(elevated, yawDeg, pitchDeg)
                    val visible = rot.z > -0.15f
                    allArcPoints.add(rot to visible)
                    arcScreenPts.add(Offset(cx + rot.x * radius, cy - rot.y * radius) to visible)
                }

                // Draw arc segment by segment
                for (j in 0 until arcScreenPts.size - 1) {
                    val (pA, visA) = arcScreenPts[j]
                    val (pB, visB) = arcScreenPts[j + 1]
                    if (visA || visB) {
                        val segColor = when {
                            activeFilter != ProtocolFilter.ALL -> filterAccent
                            isEstimatedSeg -> AmberPacket
                            else -> CyberCyan
                        }
                        // Outer glow
                        drawLine(
                            color = segColor.copy(alpha = 0.25f),
                            start = pA,
                            end = pB,
                            strokeWidth = 9f,
                            cap = StrokeCap.Round
                        )
                        // Core beam
                        drawLine(
                            color = segColor.copy(alpha = if (isEstimatedSeg && activeFilter == ProtocolFilter.ALL) 0.8f else 1f),
                            start = pA,
                            end = pB,
                            strokeWidth = 3.5f,
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            // Animated Data Packet traveling along the 3D arcs
            if (allArcPoints.size >= 2) {
                val exactIdx = (packetProgress * (allArcPoints.size - 1)).coerceIn(0f, (allArcPoints.size - 1).toFloat())
                val i0 = exactIdx.toInt()
                val i1 = (i0 + 1).coerceAtMost(allArcPoints.size - 1)
                val frac = exactIdx - i0
                val p0 = allArcPoints[i0].first
                val p1 = allArcPoints[i1].first
                val px = p0.x + (p1.x - p0.x) * frac
                val py = p0.y + (p1.y - p0.y) * frac
                val pz = p0.z + (p1.z - p0.z) * frac
                if (pz > -0.2f) {
                    val pktPos = Offset(cx + px * radius, cy - py * radius)
                    val pktColor = if (activeFilter != ProtocolFilter.ALL) filterAccent else ElectricCoral
                    drawCircle(
                        color = pktColor.copy(alpha = 0.35f),
                        radius = 18f,
                        center = pktPos
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 7f,
                        center = pktPos
                    )
                    drawCircle(
                        color = pktColor,
                        radius = 10f,
                        center = pktPos,
                        style = Stroke(width = 2.5f)
                    )
                }
            }

            // Hop markers on sphere
            projectedPins.clear()
            hops.forEachIndexed { idx, hop ->
                val geo = hop.geo ?: return@forEachIndexed
                val base = WorldMapGeometry.latLonToSphere(geo.latitude, geo.longitude)
                val rot = WorldMapGeometry.rotatePoint(base, yawDeg, pitchDeg)
                if (rot.z > -0.08f) {
                    val pinPos = Offset(cx + rot.x * radius, cy - rot.y * radius)
                    projectedPins.add(idx to pinPos)

                    val isSelected = selectedHopIndex == idx
                    val pinColor = when {
                        hop.isOrigin -> EmeraldLive
                        hop.isDestination -> ElectricCoral
                        !hop.isRealIcmp -> AmberPacket
                        else -> CyberCyan
                    }

                    if (isSelected) {
                        drawCircle(
                            color = pinColor.copy(alpha = (1f - radarPulse) * 0.65f),
                            radius = 14f + radarPulse * 26f,
                            center = pinPos,
                            style = Stroke(width = 3f)
                        )
                        drawCircle(
                            color = pinColor.copy(alpha = 0.35f),
                            radius = 22f,
                            center = pinPos
                        )
                    }
                    drawCircle(
                        color = DeepSpaceNavy,
                        radius = if (isSelected) 12f else 8.5f,
                        center = pinPos
                    )
                    drawCircle(
                        color = pinColor,
                        radius = if (isSelected) 9f else 6.5f,
                        center = pinPos
                    )

                    if (hop.isOrigin || hop.isDestination || isSelected) {
                        val label = when {
                            hop.isOrigin -> hop.roleLabel.take(18)
                            hop.isDestination -> "${hop.roleLabel.take(18)} ${(hop.livePingMs ?: hop.rttMs)?.let { "${it.toInt()}ms" } ?: ""}".trim()
                            else -> hop.roleLabel.take(28)
                        }
                        drawHopLabelBadge(
                            textMeasurer = textMeasurer,
                            text = label,
                            anchor = pinPos,
                            accent = pinColor
                        )
                    }
                }
            }
        }

        // Top-left live telemetry HUD
        Surface(
            color = MidnightSurface.copy(alpha = 0.88f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
                .border(1.dp, CardBorderBlue, RoundedCornerShape(14.dp))
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(
                    text = "GLOBO 3D INTERATIVO",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan
                )
                Text(
                    text = "Arraste para girar • Toque nos nós",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSteel,
                    fontSize = 11.sp
                )
                if (activeFilter != ProtocolFilter.ALL) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "FILTRO: ${activeFilter.label} (${hops.size} nós)",
                        style = MaterialTheme.typography.labelSmall,
                        color = protocolFilterAccent(activeFilter)
                    )
                } else if (protocolLabel.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = protocolLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldLive
                    )
                }
            }
        }

        // Empty filter notice when selected protocol has 0 matching hops
        if (hops.isEmpty() && referenceRouteHops.isNotEmpty() && activeFilter != ProtocolFilter.ALL) {
            Surface(
                color = MidnightSurface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .border(1.dp, protocolFilterAccent(activeFilter), RoundedCornerShape(16.dp))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "Nenhum pacote ${activeFilter.label} nesta rota",
                        style = MaterialTheme.typography.titleMedium,
                        color = IceWhite
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Este destino não utilizou ${activeFilter.label} durante o rastreamento.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedSteel
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onClearFilter,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberCyan,
                            contentColor = DeepSpaceNavy
                        )
                    ) {
                        Text("Mostrar Todos os Pacotes", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Right-side 3D Globe Controls
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        ) {
            GlobeControlButton(
                icon = Icons.Default.Add,
                contentDesc = "Aumentar zoom",
                onClick = { zoomFactor = (zoomFactor + 0.2f).coerceAtMost(2.2f) }
            )
            GlobeControlButton(
                icon = Icons.Default.Remove,
                contentDesc = "Diminuir zoom",
                onClick = { zoomFactor = (zoomFactor - 0.2f).coerceAtLeast(0.65f) }
            )
            GlobeControlButton(
                icon = Icons.Default.RotateRight,
                contentDesc = "Girar globo automaticamente",
                highlighted = autoSpin,
                onClick = { autoSpin = !autoSpin }
            )
            GlobeControlButton(
                icon = Icons.Default.CenterFocusStrong,
                contentDesc = "Centralizar rota",
                onClick = {
                    val first = hops.firstOrNull()?.geo
                    val last = hops.lastOrNull()?.geo ?: first
                    if (first != null && last != null) {
                        yawDeg = -((first.longitude + last.longitude) / 2.0).toFloat()
                        pitchDeg = ((first.latitude + last.latitude) / 2.0).toFloat().coerceIn(-55f, 55f)
                        zoomFactor = 1.0f
                    }
                }
            )
        }

        // Bottom Legend
        GlobeLegendBar(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
        )
    }
}

@Composable
fun GlobeControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDesc: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        color = if (highlighted) CyberCyan.copy(alpha = 0.2f) else MidnightSurface.copy(alpha = 0.9f),
        shape = CircleShape,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .border(1.dp, if (highlighted) CyberCyan else CardBorderBlue, CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = if (highlighted) CyberCyan else IceWhite,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun GlobeLegendBar(modifier: Modifier = Modifier) {
    Surface(
        color = MidnightSurface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.border(1.dp, CardBorderBlue, RoundedCornerShape(12.dp))
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            LegendDot("Origem", EmeraldLive)
            LegendDot("Salto Real", CyberCyan)
            LegendDot("Backbone Est.", AmberPacket)
            LegendDot("Destino", ElectricCoral)
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = IceWhite,
            fontSize = 10.sp
        )
    }
}

fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHopLabelBadge(
    textMeasurer: TextMeasurer,
    text: String,
    anchor: Offset,
    accent: Color
) {
    val style = TextStyle(
        color = IceWhite,
        fontSize = 10.sp,
        fontFamily = JetBrainsMonoFamily,
        fontWeight = FontWeight.Bold
    )
    val measured = textMeasurer.measure(text, style = style)
    val padX = 8f
    val padY = 4f
    val boxW = measured.size.width + padX * 2
    val boxH = measured.size.height + padY * 2
    val topLeft = Offset(
        x = (anchor.x - boxW / 2f).coerceIn(8f, size.width - boxW - 8f),
        y = (anchor.y - boxH - 14f).coerceAtLeast(8f)
    )
    drawRoundRect(
        color = MidnightSurface.copy(alpha = 0.92f),
        topLeft = topLeft,
        size = androidx.compose.ui.geometry.Size(boxW, boxH),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f)
    )
    drawRoundRect(
        color = accent.copy(alpha = 0.85f),
        topLeft = topLeft,
        size = androidx.compose.ui.geometry.Size(boxW, boxH),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f),
        style = Stroke(width = 1.5f)
    )
    drawText(
        textLayoutResult = measured,
        topLeft = Offset(topLeft.x + padX, topLeft.y + padY)
    )
}
