package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

private data class FallingRouterSpec(
    val xFraction: Float,
    val startOffset: Float,
    val speed: Float,
    val scale: Float,
    val baseTiltDeg: Float,
    val spinDeg: Float,
    val accent: Color,
    val antennas: Int,
    val hexTag: String
)

private const val INTRO_DURATION_MS = 1200L

@Composable
fun RotanetIntroOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val routers = remember {
        val accents = listOf(CyberCyan, EmeraldLive, CyberCyan, AmberPacket, EmeraldLive, ElectricCoral)
        List(12) { idx ->
            val seed = idx + 1
            val xFrac = (((seed * 37) % 88) + 6) / 100f
            val startOff = ((seed * 23) % 100) / 100f
            val speed = 0.28f + ((seed * 17) % 28) / 100f
            val scale = 0.72f + ((seed * 13) % 48) / 100f
            val tilt = (((seed * 29) % 44) - 22).toFloat()
            val spin = if (idx % 2 == 0) 24f else -24f
            FallingRouterSpec(
                xFraction = xFrac,
                startOffset = startOff,
                speed = speed,
                scale = scale,
                baseTiltDeg = tilt,
                spinDeg = spin,
                accent = accents[idx % accents.size],
                antennas = if (idx % 3 == 0) 3 else 2,
                hexTag = "0x${idx.toString(16).uppercase().padStart(2, '0')}"
            )
        }
    }

    val timeline = remember { Animatable(0f) }
    val logoAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.86f) }

    val infinite = rememberInfiniteTransition(label = "rotanet_intro_loop")
    val continuousPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "intro_continuous_phase"
    )
    val ledBlink by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "intro_led_blink"
    )

    val textMeasurer = rememberTextMeasurer()
    val scanLabelStyle = remember {
        TextStyle(
            fontFamily = JetBrainsMonoFamily,
            fontSize = 8.5.sp,
            fontWeight = FontWeight.Bold,
            color = EmeraldLive
        )
    }
    val cachedTagLayouts = remember(routers, textMeasurer, scanLabelStyle) {
        buildMap {
            put(
                "SCAN",
                textMeasurer.measure(
                    text = "SCAN::0xFF",
                    style = scanLabelStyle.copy(color = CyberCyan),
                    maxLines = 1,
                    softWrap = false
                )
            )
            routers.forEach { spec ->
                put(
                    spec.hexTag,
                    textMeasurer.measure(
                        text = "LOCK::${spec.hexTag}",
                        style = scanLabelStyle.copy(color = EmeraldLive),
                        maxLines = 1,
                        softWrap = false
                    )
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        logoAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        logoScale.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        timeline.animateTo(1f, tween(INTRO_DURATION_MS.toInt(), easing = LinearEasing))
        delay(60L)
        onFinished()
    }

    val progress = timeline.value
    val bootStatus = when {
        progress < 0.34f -> "> init::rotanet_core"
        progress < 0.68f -> "> scan::routers_active"
        else -> "> link::ready"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF071B34), Color(0xFF030B18), DeepSpaceNavy),
                    radius = 1200f
                )
            )
            .testTag("rotanet_intro_overlay")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Subtle blueprint grid
            val gridColor = CardBorderBlue.copy(alpha = 0.20f)
            val step = 28.dp.toPx()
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

            // Magnifying glass searching path (smooth figure-8 / Lissajous sweep)
            val t = continuousPhase * 2f * PI.toFloat()
            val lensCenter = Offset(
                x = w * 0.50f + sin(t * 1.0f) * w * 0.26f,
                y = h * 0.44f + sin(t * 2.0f) * h * 0.16f
            )
            val lensRadius = (minOf(w, h) * 0.155f).coerceIn(48.dp.toPx(), 84.dp.toPx())

            var lockedHex = "SCAN"

            // Draw falling routers + faint trailing beams
            routers.forEachIndexed { idx, spec ->
                val cycle = (spec.startOffset + continuousPhase * (1f + spec.speed * 1.6f)) % 1f
                val routerY = -70.dp.toPx() + cycle * (h + 140.dp.toPx())
                val swayX = sin((continuousPhase * 2f * PI.toFloat()) + idx) * 8.dp.toPx()
                val routerX = (spec.xFraction * w + swayX).coerceIn(28.dp.toPx(), w - 28.dp.toPx())
                val center = Offset(routerX, routerY)

                val distToLens = hypot(center.x - lensCenter.x, center.y - lensCenter.y)
                val insideLens = distToLens <= lensRadius * 0.96f
                if (insideLens) {
                    lockedHex = spec.hexTag
                }

                // Vertical data fall streak behind each router
                drawLine(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, spec.accent.copy(alpha = if (insideLens) 0.45f else 0.18f)),
                        startY = routerY - 62.dp.toPx(),
                        endY = routerY - 12.dp.toPx()
                    ),
                    start = Offset(routerX, routerY - 62.dp.toPx()),
                    end = Offset(routerX, routerY - 12.dp.toPx()),
                    strokeWidth = if (insideLens) 2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round
                )

                val angle = spec.baseTiltDeg + sin(t + idx * 0.9f) * spec.spinDeg
                val effectiveScale = if (insideLens) spec.scale * 1.18f else spec.scale
                val activeAccent = if (insideLens) EmeraldLive else spec.accent

                drawFallingRouter(
                    center = center,
                    scale = effectiveScale,
                    angleDeg = angle,
                    accent = activeAccent,
                    antennas = spec.antennas,
                    highlighted = insideLens,
                    ledPhase = (ledBlink + idx * 0.19f) % 1f
                )
            }

            // Draw subtle horizontal CRT scanlines behind the glass glare
            val scanColor = Color.Black.copy(alpha = 0.16f)
            var sy = 0f
            while (sy < h) {
                drawLine(scanColor, Offset(0f, sy), Offset(w, sy), strokeWidth = 1f)
                sy += 5.dp.toPx()
            }

            // Draw searching magnifying glass on top
            val tiltDeg = -32f + sin(t * 1.5f) * 8f
            drawSearchingMagnifier(
                center = lensCenter,
                radius = lensRadius,
                tiltDeg = tiltDeg,
                scanPhase = continuousPhase,
                locked = lockedHex != "SCAN"
            )

            // Pre-measured hacker tag right under the magnifier (zero per-frame text layout)
            val tagLayout = cachedTagLayouts[lockedHex] ?: cachedTagLayouts.getValue("SCAN")
            val tagX = (lensCenter.x - tagLayout.size.width / 2f).coerceIn(8.dp.toPx(), w - tagLayout.size.width - 8.dp.toPx())
            val tagY = (lensCenter.y + lensRadius + 8.dp.toPx()).coerceIn(8.dp.toPx(), h - tagLayout.size.height - 8.dp.toPx())
            drawRoundRect(
                color = Color(0xFF020914).copy(alpha = 0.85f),
                topLeft = Offset(tagX - 6.dp.toPx(), tagY - 2.dp.toPx()),
                size = Size(tagLayout.size.width + 12.dp.toPx(), tagLayout.size.height + 4.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )
            drawRoundRect(
                color = (if (lockedHex != "SCAN") EmeraldLive else CyberCyan).copy(alpha = 0.55f),
                topLeft = Offset(tagX - 6.dp.toPx(), tagY - 2.dp.toPx()),
                size = Size(tagLayout.size.width + 12.dp.toPx(), tagLayout.size.height + 4.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                style = Stroke(width = 0.8.dp.toPx())
            )
            drawText(
                textLayoutResult = tagLayout,
                topLeft = Offset(tagX, tagY)
            )
        }

        // Top-right Skip button with >=48dp interactive touch target
        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Surface(
                color = MidnightSurface.copy(alpha = 0.78f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(0.8.dp, CardBorderBlue),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onFinished)
                    .testTag("intro_skip_button")
            ) {
                Text(
                    text = "PULAR",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = MutedSteel,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        // Center Brand Badge — Rotanet
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.Center)
                .alpha(logoAlpha.value)
                .scale(logoScale.value)
                .padding(horizontal = 24.dp)
        ) {
            Surface(
                color = Color(0xFF030B18).copy(alpha = 0.78f),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.42f))
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp)
                ) {
                    RotaNetBrandEmblem(size = 56.dp)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = IceWhite, fontWeight = FontWeight.ExtraBold)) {
                                append("Rota")
                            }
                            withStyle(SpanStyle(color = CyberCyan, fontWeight = FontWeight.ExtraBold)) {
                                append("net")
                            }
                        },
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 34.sp,
                        letterSpacing = 1.5.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "NOC // NETWORK DIAGNOSTICS",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.sp,
                        letterSpacing = 1.4.sp,
                        color = EmeraldLive.copy(alpha = 0.9f)
                    )
                }
            }
        }

        // Bottom boot status & animated progress line
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 32.dp, vertical = 28.dp)
                .fillMaxWidth()
        ) {
            Text(
                text = bootStatus,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                color = EmeraldLive
            )
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .width(210.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MidnightSurface)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0.03f, 1f))
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(EmeraldLive, CyberCyan)
                            )
                        )
                )
            }
        }
    }
}

private fun DrawScope.drawFallingRouter(
    center: Offset,
    scale: Float,
    angleDeg: Float,
    accent: Color,
    antennas: Int,
    highlighted: Boolean,
    ledPhase: Float
) {
    val bodyW = 44.dp.toPx() * scale
    val bodyH = 16.dp.toPx() * scale
    val antennaH = 14.dp.toPx() * scale
    val corner = 4.dp.toPx() * scale

    rotate(degrees = angleDeg, pivot = center) {
        if (highlighted) {
            drawRoundRect(
                color = EmeraldLive.copy(alpha = 0.25f),
                topLeft = Offset(center.x - bodyW * 0.65f, center.y - bodyH * 0.85f),
                size = Size(bodyW * 1.3f, bodyH * 1.7f),
                cornerRadius = CornerRadius(corner * 2f, corner * 2f)
            )
        }

        // Antennas
        val antennaPositions = when (antennas) {
            3 -> listOf(-0.34f, 0f, 0.34f)
            else -> listOf(-0.32f, 0.32f)
        }
        antennaPositions.forEachIndexed { idx, frac ->
            val baseX = center.x + bodyW * frac
            val baseY = center.y - bodyH * 0.5f
            val tipOffset = when (idx) {
                0 -> -4.dp.toPx() * scale
                antennaPositions.lastIndex -> 4.dp.toPx() * scale
                else -> 0f
            }
            val tip = Offset(baseX + tipOffset, baseY - antennaH)
            drawLine(
                color = accent.copy(alpha = if (highlighted) 0.95f else 0.7f),
                start = Offset(baseX, baseY),
                end = tip,
                strokeWidth = 1.6.dp.toPx() * scale,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = accent.copy(alpha = if (ledPhase > 0.5f) 0.95f else 0.45f),
                radius = 2.dp.toPx() * scale,
                center = tip
            )
        }

        // Router chassis
        val topLeft = Offset(center.x - bodyW / 2f, center.y - bodyH / 2f)
        drawRoundRect(
            color = ElevatedSlate.copy(alpha = if (highlighted) 0.95f else 0.84f),
            topLeft = topLeft,
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(corner, corner)
        )
        drawRoundRect(
            color = accent.copy(alpha = if (highlighted) 0.95f else 0.55f),
            topLeft = topLeft,
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = (if (highlighted) 1.6.dp else 1.dp).toPx())
        )

        // Ethernet ports on right side
        val portSize = 3.2.dp.toPx() * scale
        for (p in 0 until 3) {
            val px = center.x + bodyW * 0.08f + p * (portSize + 2.dp.toPx() * scale)
            val py = center.y - portSize / 2f
            drawRect(
                color = DeepSpaceNavy,
                topLeft = Offset(px, py),
                size = Size(portSize, portSize)
            )
        }

        // Blinking status LEDs on left side
        val ledColors = listOf(EmeraldLive, CyberCyan, AmberPacket)
        for (l in 0 until 3) {
            val active = ((ledPhase * 3f).toInt() % 3) == l
            val lx = center.x - bodyW * 0.34f + l * 5.dp.toPx() * scale
            drawCircle(
                color = ledColors[l].copy(alpha = if (active || highlighted) 1f else 0.28f),
                radius = 1.6.dp.toPx() * scale,
                center = Offset(lx, center.y)
            )
        }
    }
}

private fun DrawScope.drawSearchingMagnifier(
    center: Offset,
    radius: Float,
    tiltDeg: Float,
    scanPhase: Float,
    locked: Boolean
) {
    val rimColor = if (locked) EmeraldLive else CyberCyan

    // Outer ambient radar ring
    drawCircle(
        color = rimColor.copy(alpha = 0.14f),
        radius = radius * 1.18f,
        center = center
    )

    // Handle extending down-right
    rotate(degrees = tiltDeg, pivot = center) {
        val handleStart = Offset(center.x, center.y + radius + 2.dp.toPx())
        val handleEnd = Offset(center.x, center.y + radius + 54.dp.toPx())
        drawLine(
            color = rimColor.copy(alpha = 0.35f),
            start = handleStart,
            end = handleEnd,
            strokeWidth = 14.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = ElevatedSlate,
            start = handleStart,
            end = handleEnd,
            strokeWidth = 10.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = rimColor,
            start = Offset(center.x, center.y + radius + 6.dp.toPx()),
            end = Offset(center.x, center.y + radius + 16.dp.toPx()),
            strokeWidth = 6.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    // Translucent glass interior
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(rimColor.copy(alpha = 0.16f), Color(0xFF061B2E).copy(alpha = 0.26f)),
            center = center,
            radius = radius
        ),
        radius = radius,
        center = center
    )

    // Rotating dashed reticle ring inside lens
    rotate(degrees = scanPhase * 360f, pivot = center) {
        drawCircle(
            color = rimColor.copy(alpha = 0.55f),
            radius = radius * 0.80f,
            center = center,
            style = Stroke(
                width = 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
            )
        )
    }

    // Sweeping horizontal scan beam inside lens
    val sweepY = center.y - radius * 0.68f + ((scanPhase * 2f) % 1f) * radius * 1.36f
    val dx = kotlin.math.sqrt((radius * radius - (sweepY - center.y) * (sweepY - center.y)).coerceAtLeast(0f))
    drawLine(
        color = EmeraldLive.copy(alpha = 0.55f),
        start = Offset(center.x - dx * 0.85f, sweepY),
        end = Offset(center.x + dx * 0.85f, sweepY),
        strokeWidth = 1.5.dp.toPx(),
        cap = StrokeCap.Round
    )

    // Center crosshair
    val ch = 10.dp.toPx()
    drawLine(rimColor.copy(alpha = 0.7f), Offset(center.x - ch, center.y), Offset(center.x + ch, center.y), strokeWidth = 1.dp.toPx())
    drawLine(rimColor.copy(alpha = 0.7f), Offset(center.x, center.y - ch), Offset(center.x, center.y + ch), strokeWidth = 1.dp.toPx())

    // Glass specular glare arc
    drawArc(
        color = Color.White.copy(alpha = 0.34f),
        startAngle = 205f,
        sweepAngle = 55f,
        useCenter = false,
        topLeft = Offset(center.x - radius * 0.78f, center.y - radius * 0.78f),
        size = Size(radius * 1.56f, radius * 1.56f),
        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
    )

    // Main outer bezel rim
    drawCircle(
        color = rimColor,
        radius = radius,
        center = center,
        style = Stroke(width = 4.5.dp.toPx())
    )
    drawCircle(
        color = IceWhite.copy(alpha = 0.65f),
        radius = radius + 2.dp.toPx(),
        center = center,
        style = Stroke(width = 0.9.dp.toPx())
    )
}
