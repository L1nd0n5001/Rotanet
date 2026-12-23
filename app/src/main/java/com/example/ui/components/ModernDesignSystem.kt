package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.IndigoNode
import com.example.ui.theme.JetBrainsMonoFamily

/**
 * Ultra-clean geometric RotaNet brand emblem rendered on Compose Canvas.
 */
@Composable
fun RotaNetBrandEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        CyberCyan.copy(alpha = 0.16f),
                        IndigoNode.copy(alpha = 0.08f)
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.size(size).padding(7.dp)) {
            val w = this.size.width
            val h = this.size.height
            val center = Offset(w / 2f, h / 2f)
            val radius = minOf(w, h) * 0.42f

            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(CyberCyan, IndigoNode, EmeraldLive, CyberCyan)
                ),
                startAngle = -35f,
                sweepAngle = 285f,
                useCenter = false,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            val satellite = Offset(center.x + radius * 0.72f, center.y - radius * 0.68f)
            drawLine(
                color = CyberCyan.copy(alpha = 0.75f),
                start = center,
                end = satellite,
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )

            drawCircle(
                color = CyberCyan,
                radius = 2.8.dp.toPx(),
                center = center
            )

            drawCircle(
                color = EmeraldLive,
                radius = 2.2.dp.toPx(),
                center = satellite
            )
        }
    }
}

/**
 * Clean borderless circular/squircle icon surface with soft ambient tint.
 */
@Composable
fun ModernIconSquircle(
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    boxSize: Dp = 36.dp,
    iconSize: Dp = 19.dp,
    cornerRadius: Dp = 18.dp,
    contentDescription: String? = null
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(boxSize)
            .clip(RoundedCornerShape(cornerRadius))
            .background(accent.copy(alpha = 0.13f))
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = accent,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Whisper-quiet status indicator with optional live pulse dot (borderless pill).
 */
@Composable
fun ModernStatusPill(
    text: String,
    accent: Color,
    showDot: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.11f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(0.5.dp, accent.copy(alpha = 0.22f)),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
            Text(
                text = text,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Medium,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
