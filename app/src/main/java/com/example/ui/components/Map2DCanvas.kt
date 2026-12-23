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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ProtocolFilter
import com.example.model.TraceHop
import com.example.network.MapTileManager
import com.example.network.WorldMapGeometry
import com.example.ui.theme.AmberPacket
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.IceWhite
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MutedSteel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun Map2DCanvas(
    hops: List<TraceHop>,
    referenceRouteHops: List<TraceHop>,
    activeFilter: ProtocolFilter,
    selectedHopIndex: Int?,
    trackCameraOnSelection: Boolean,
    packetProgress: Float,
    protocolLabel: String,
    tileManager: MapTileManager,
    onHopSelected: (Int) -> Unit,
    onClearFilter: () -> Unit,
    onOpenGoogleMaps: (TraceHop) -> Unit,
    modifier: Modifier = Modifier
) {
    // Center in normalized Web Mercator [0..1]
    var centerNormX by remember { mutableFloatStateOf(0.42f) }
    var centerNormY by remember { mutableFloatStateOf(0.55f) }
    var zoomLevel by remember { mutableFloatStateOf(2.4f) }

    val tileRevision by tileManager.tileRevision.collectAsState()
    val textMeasurer = rememberTextMeasurer()
    val projectedPins = remember { mutableListOf<Pair<Int, Offset>>() }
    val latestOnHopSelected by rememberUpdatedState(onHopSelected)

    val infiniteTransition = rememberInfiniteTransition(label = "map2d_radar")
    val radarPulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radar_pulse_2d"
    )

    // Smooth camera tracking when a hop node is selected
    LaunchedEffect(selectedHopIndex, trackCameraOnSelection, hops.size) {
        if (!trackCameraOnSelection || selectedHopIndex == null) return@LaunchedEffect
        val hopGeo = hops.getOrNull(selectedHopIndex)?.geo ?: return@LaunchedEffect
        val targetX = WorldMapGeometry.lonToNormX(hopGeo.longitude).toFloat()
        val targetY = WorldMapGeometry.latToNormY(hopGeo.latitude).toFloat().coerceIn(0.08f, 0.92f)
        val startX = centerNormX
        val startY = centerNormY
        var dx = targetX - startX
        if (dx > 0.5f) dx -= 1f
        if (dx < -0.5f) dx += 1f

        val anim = Animatable(0f)
        anim.animateTo(1f, animationSpec = tween(420)) {
            val t = value
            centerNormX = ((startX + dx * t) % 1f + 1f) % 1f
            centerNormY = (startY + (targetY - startY) * t).coerceIn(0.08f, 0.92f)
        }
    }

    // Auto-fit route bounds when hops arrive
    LaunchedEffect(hops.size) {
        val geoHops = hops.mapNotNull { it.geo }
        if (geoHops.isNotEmpty()) {
            val xs = geoHops.map { WorldMapGeometry.lonToNormX(it.longitude) }
            val ys = geoHops.map { WorldMapGeometry.latToNormY(it.latitude) }
            val minX = xs.minOrNull() ?: 0.5
            val maxX = xs.maxOrNull() ?: 0.5
            val minY = ys.minOrNull() ?: 0.5
            val maxY = ys.maxOrNull() ?: 0.5
            centerNormX = ((minX + maxX) / 2.0).toFloat()
            centerNormY = ((minY + maxY) / 2.0).toFloat()
            val span = max(maxX - minX, maxY - minY).coerceAtLeast(0.03)
            zoomLevel = when {
                span > 0.55 -> 1.8f
                span > 0.30 -> 2.4f
                span > 0.14 -> 3.3f
                span > 0.06 -> 4.3f
                else -> 5.2f
            }
        }
    }

    fun project2D(normX: Double, normY: Double, canvasW: Float, canvasH: Float): Offset {
        val worldPixels = 256.0 * 2.0.pow(zoomLevel.toDouble())
        var dxNorm = normX - centerNormX
        if (dxNorm > 0.5) dxNorm -= 1.0
        if (dxNorm < -0.5) dxNorm += 1.0
        val px = canvasW / 2f + (dxNorm * worldPixels).toFloat()
        val py = canvasH / 2f + ((normY - centerNormY) * worldPixels).toFloat()
        return Offset(px, py)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceNavy)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("map_2d_canvas")
                .pointerInput(zoomLevel) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        val worldPixels = 256f * 2f.pow(zoomLevel)
                        centerNormX = ((centerNormX - drag.x / worldPixels) % 1f + 1f) % 1f
                        centerNormY = (centerNormY - drag.y / worldPixels).coerceIn(0.08f, 0.92f)
                    }
                }
                .pointerInput(hops) {
                    detectTapGestures { tap ->
                        val hit = projectedPins.minByOrNull { (_, pos) ->
                            hypot((tap.x - pos.x).toDouble(), (tap.y - pos.y).toDouble())
                        }
                        if (hit != null) {
                            val dist = hypot((tap.x - hit.second.x).toDouble(), (tap.y - hit.second.y).toDouble())
                            if (dist < 64.0) {
                                latestOnHopSelected(hit.first)
                            }
                        }
                    }
                }
        ) {
            val rev = tileRevision
            val w = size.width
            val h = size.height

            // 1. Crisp 2D CartoDB Dark Matter tiles
            val intZoom = floor(zoomLevel).toInt().coerceIn(1, 6)
            val numTiles = 1 shl intZoom
            val tileSpanNorm = 1.0 / numTiles
            val worldPixels = 256.0 * 2.0.pow(zoomLevel.toDouble())
            val tileDrawSize = (worldPixels * tileSpanNorm).toFloat()

            val halfSpanX = (w / 2.0) / worldPixels
            val halfSpanY = (h / 2.0) / worldPixels
            val minTileX = floor((centerNormX - halfSpanX) * numTiles).toInt() - 1
            val maxTileX = ceil((centerNormX + halfSpanX) * numTiles).toInt() + 1
            val minTileY = floor((centerNormY - halfSpanY) * numTiles).toInt().coerceAtLeast(0)
            val maxTileY = ceil((centerNormY + halfSpanY) * numTiles).toInt().coerceAtMost(numTiles - 1)

            for (ty in minTileY..maxTileY) {
                for (rawTx in minTileX..maxTileX) {
                    val wrappedTx = ((rawTx % numTiles) + numTiles) % numTiles
                    val nx0 = rawTx * tileSpanNorm
                    val ny0 = ty * tileSpanNorm
                    // Compute screen position without wrapping jump for tiles right around center
                    val dxNorm = nx0 - centerNormX
                    val sx = (w / 2f + (dxNorm * worldPixels).toFloat())
                    val sy = (h / 2f + ((ny0 - centerNormY) * worldPixels).toFloat())

                    val tileBitmap = tileManager.getTile(intZoom, wrappedTx, ty)
                    if (tileBitmap != null) {
                        drawImage(
                            image = tileBitmap,
                            dstOffset = IntOffset(sx.roundToInt(), sy.roundToInt()),
                            dstSize = IntSize(ceil(tileDrawSize).toInt(), ceil(tileDrawSize).toInt())
                        )
                    } else {
                        drawRect(
                            color = Color(0xFF0D182F),
                            topLeft = Offset(sx, sy),
                            size = Size(tileDrawSize, tileDrawSize)
                        )
                        drawRect(
                            color = CyberCyan.copy(alpha = 0.08f),
                            topLeft = Offset(sx, sy),
                            size = Size(tileDrawSize, tileDrawSize),
                            style = Stroke(width = 1f)
                        )
                    }
                }
            }

            // 2. Crisp 2D vector coastline overlay
            if (rev >= 0) {
                for (continent in WorldMapGeometry.continents) {
                    val path = Path()
                    var prevPt: Offset? = null
                    for ((lat, lon) in continent) {
                        val nx = WorldMapGeometry.lonToNormX(lon)
                        val ny = WorldMapGeometry.latToNormY(lat)
                        val pt = project2D(nx, ny, w, h)
                        if (prevPt == null || abs(pt.x - prevPt.x) > w * 0.6f) {
                            path.moveTo(pt.x, pt.y)
                        } else {
                            path.lineTo(pt.x, pt.y)
                        }
                        prevPt = pt
                    }
                    drawPath(
                        path = path,
                        color = CyberCyan.copy(alpha = 0.2f),
                        style = Stroke(width = 1.3f)
                    )
                }
            }

            // 3. Subtle reference route when protocol filter is active
            if (activeFilter != ProtocolFilter.ALL) {
                val refGeoHops = referenceRouteHops.filter { it.geo != null }
                for (i in 0 until refGeoHops.size - 1) {
                    val g1 = refGeoHops[i].geo!!
                    val g2 = refGeoHops[i + 1].geo!!
                    val p1 = project2D(WorldMapGeometry.lonToNormX(g1.longitude), WorldMapGeometry.latToNormY(g1.latitude), w, h)
                    val p2 = project2D(WorldMapGeometry.lonToNormX(g2.longitude), WorldMapGeometry.latToNormY(g2.latitude), w, h)
                    val refPath = Path().apply {
                        moveTo(p1.x, p1.y)
                        lineTo(p2.x, p2.y)
                    }
                    drawPath(
                        path = refPath,
                        color = MutedSteel.copy(alpha = 0.32f),
                        style = Stroke(
                            width = 2f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                        )
                    )
                }
            }

            // 4. Flat 2D curved route paths for active/filtered hops
            val geoHops = hops.filter { it.geo != null }
            val routeSamplePts = mutableListOf<Offset>()
            val filterAccent = protocolFilterAccent(activeFilter)

            for (i in 0 until geoHops.size - 1) {
                val h1 = geoHops[i]
                val h2 = geoHops[i + 1]
                val g1 = h1.geo!!
                val g2 = h2.geo!!
                val isEst = !h1.isRealIcmp || !h2.isRealIcmp

                val nx1 = WorldMapGeometry.lonToNormX(g1.longitude)
                val ny1 = WorldMapGeometry.latToNormY(g1.latitude)
                val nx2 = WorldMapGeometry.lonToNormX(g2.longitude)
                val ny2 = WorldMapGeometry.latToNormY(g2.latitude)

                val p1 = project2D(nx1, ny1, w, h)
                val p2 = project2D(nx2, ny2, w, h)
                val distPx = hypot((p2.x - p1.x).toDouble(), (p2.y - p1.y).toDouble()).toFloat()
                val curveLift = (distPx * 0.16f).coerceIn(12f, 65f)

                val segPts = (0..24).map { s ->
                    val t = s / 24f
                    val bx = p1.x + (p2.x - p1.x) * t
                    val by = p1.y + (p2.y - p1.y) * t - sin(t * PI).toFloat() * curveLift
                    Offset(bx, by)
                }
                routeSamplePts.addAll(segPts)

                val path = Path().apply {
                    moveTo(segPts.first().x, segPts.first().y)
                    segPts.drop(1).forEach { lineTo(it.x, it.y) }
                }
                val segColor = when {
                    activeFilter != ProtocolFilter.ALL -> filterAccent
                    isEst -> AmberPacket
                    else -> CyberCyan
                }
                drawPath(
                    path = path,
                    color = segColor.copy(alpha = 0.28f),
                    style = Stroke(width = 10f, cap = StrokeCap.Round)
                )
                drawPath(
                    path = path,
                    color = segColor,
                    style = Stroke(width = 3.8f, cap = StrokeCap.Round)
                )
            }

            // 5. Animated Packet Pulse moving along the 2D route
            if (routeSamplePts.size >= 2) {
                val idxF = (packetProgress * (routeSamplePts.size - 1))
                    .coerceIn(0f, (routeSamplePts.size - 1).toFloat())
                val i0 = idxF.toInt()
                val i1 = (i0 + 1).coerceAtMost(routeSamplePts.size - 1)
                val f = idxF - i0
                val p0 = routeSamplePts[i0]
                val p1 = routeSamplePts[i1]
                val pkt = Offset(p0.x + (p1.x - p0.x) * f, p0.y + (p1.y - p0.y) * f)
                val pktColor = if (activeFilter != ProtocolFilter.ALL) filterAccent else ElectricCoral

                drawCircle(color = pktColor.copy(alpha = 0.35f), radius = 19f, center = pkt)
                drawCircle(color = Color.White, radius = 7f, center = pkt)
                drawCircle(color = pktColor, radius = 10.5f, center = pkt, style = Stroke(width = 2.5f))
            }

            // 6. Hop Markers on 2D Map
            projectedPins.clear()
            hops.forEachIndexed { idx, hop ->
                val geo = hop.geo ?: return@forEachIndexed
                val pinPos = project2D(
                    WorldMapGeometry.lonToNormX(geo.longitude),
                    WorldMapGeometry.latToNormY(geo.latitude),
                    w,
                    h
                )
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
                        radius = 14f + radarPulse * 28f,
                        center = pinPos,
                        style = Stroke(width = 3f)
                    )
                    drawCircle(color = pinColor.copy(alpha = 0.3f), radius = 22f, center = pinPos)
                }
                drawCircle(color = DeepSpaceNavy, radius = if (isSelected) 12.5f else 9f, center = pinPos)
                drawCircle(color = pinColor, radius = if (isSelected) 9f else 6.5f, center = pinPos)

                if (hop.isOrigin || hop.isDestination || isSelected) {
                    val label = when {
                        hop.isOrigin -> "${hop.roleLabel.take(18)} • ${geo.city.ifBlank { "Local" }}"
                        hop.isDestination -> "${hop.roleLabel.take(20)} • ${(hop.livePingMs ?: hop.rttMs)?.let { "${it.toInt()}ms" } ?: hop.ip}"
                        else -> "${hop.roleLabel.take(28)} • ${hop.ip}"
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

        // Top-left 2D Map HUD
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
                    text = "MAPA 2D INTERATIVO",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan
                )
                Text(
                    text = "Zoom ${"%.1f".format(zoomLevel)}x • Toque nos nós",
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

        // Right-side 2D Map Controls
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        ) {
            GlobeControlButton(
                icon = Icons.Default.Add,
                contentDesc = "Aumentar zoom do mapa",
                onClick = { zoomLevel = (zoomLevel + 0.55f).coerceAtMost(6.2f) }
            )
            GlobeControlButton(
                icon = Icons.Default.Remove,
                contentDesc = "Diminuir zoom do mapa",
                onClick = { zoomLevel = (zoomLevel - 0.55f).coerceAtLeast(1.3f) }
            )
            GlobeControlButton(
                icon = Icons.Default.CenterFocusStrong,
                contentDesc = "Enquadrar rota completa",
                onClick = {
                    val geoHops = hops.mapNotNull { it.geo }
                    if (geoHops.isNotEmpty()) {
                        val xs = geoHops.map { WorldMapGeometry.lonToNormX(it.longitude) }
                        val ys = geoHops.map { WorldMapGeometry.latToNormY(it.latitude) }
                        centerNormX = (((xs.minOrNull() ?: 0.5) + (xs.maxOrNull() ?: 0.5)) / 2.0).toFloat()
                        centerNormY = (((ys.minOrNull() ?: 0.5) + (ys.maxOrNull() ?: 0.5)) / 2.0).toFloat()
                    }
                }
            )
            val targetHop = selectedHopIndex?.let { hops.getOrNull(it) } ?: hops.lastOrNull { it.geo != null }
            if (targetHop?.geo != null) {
                GlobeControlButton(
                    icon = Icons.Default.Map,
                    contentDesc = "Abrir destino no Google Maps",
                    highlighted = true,
                    onClick = { onOpenGoogleMaps(targetHop) }
                )
            }
        }

        // Bottom Legend when no HopDetailPanel is open
        if (selectedHopIndex == null) {
            GlobeLegendBar(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
            )
        }
    }
}
