package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Terminal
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AmberPacket
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.IceWhite
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.NocGlowBlue
import kotlinx.coroutines.launch

private data class PresentationSlide(
    val codeTag: String,
    val title: String,
    val subtitle: String,
    val highlights: List<String>,
    val icon: ImageVector,
    val accent: Color
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RotanetPresentationOverlay(
    onOpenApp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val slides = listOf(
        PresentationSlide(
            codeTag = "01 // NOC OVERVIEW",
            title = "Telemetria e Saúde em Tempo Real",
            subtitle = "Acompanhe conexão, gateway, DNS, latência, memória RAM, armazenamento e sinal do aparelho em um painel limpo e direto.",
            highlights = listOf("MEDIDORES REAIS", "KPIS AO VIVO", "ALERTAS TÉCNICOS"),
            icon = Icons.Rounded.Speed,
            accent = CyberCyan
        ),
        PresentationSlide(
            codeTag = "02 // TRACE & TOPO-MAP",
            title = "Rastreamento Salto a Salto",
            subtitle = "Veja cada roteador, CGNAT, servidor ISP e destino com traçado animado em estilo código, Packet Tracer, Mapa 2D e Globo 3D.",
            highlights = listOf("TRAÇADO AO VIVO", "NOMES REAIS DOS NÓS", "CAMADAS OSI / PDU"),
            icon = Icons.Rounded.Hub,
            accent = EmeraldLive
        ),
        PresentationSlide(
            codeTag = "03 // SEGURANÇA & TERMUX",
            title = "Suíte Completa de Redes e TI",
            subtitle = "Central de segurança, NetTools (CIDR, IPv6, WHOIS, MTU, TCP, DHCP), relatórios PDF/CSV/JSON e ponte direta com Termux.",
            highlights = listOf("AUDITORIA TLS/PORTAS", "PDF / CSV / JSON", "TERMUX SYNC"),
            icon = Icons.Rounded.Security,
            accent = AmberPacket
        )
    )

    val pagerState = rememberPagerState(pageCount = { slides.size })
    val scope = rememberCoroutineScope()
    val currentSlide = slides[pagerState.currentPage]
    val isLastPage = pagerState.currentPage == slides.lastIndex

    val infinite = rememberInfiniteTransition(label = "presentation_bg")
    val pulse by infinite.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bg_pulse"
    )
    val scanY by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(5500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bg_scan"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceNavy)
            .testTag("rotanet_presentation_overlay")
    ) {
        // Subtle glowing NOC grid & scanning line backdrop
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(currentSlide.accent.copy(alpha = 0.14f * pulse), Color.Transparent),
                    center = Offset(w * 0.5f, h * 0.34f),
                    radius = w * 0.85f
                )
            )

            val gridColor = CardBorderBlue.copy(alpha = 0.22f)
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

            val lineY = scanY * h
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, EmeraldLive.copy(alpha = 0.32f), Color.Transparent)
                ),
                start = Offset(0f, lineY),
                end = Offset(w, lineY),
                strokeWidth = 1.6.dp.toPx()
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .widthIn(max = 560.dp)
                .align(Alignment.Center)
        ) {
            // Top bar: Rotanet brand + quick Pular/Abrir shortcut
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RotaNetBrandEmblem(size = 32.dp)
                    Spacer(modifier = Modifier.width(8.dp))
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
                        fontSize = 18.sp,
                        letterSpacing = 0.6.sp
                    )
                }

                Surface(
                    color = MidnightSurface.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(0.8.dp, CardBorderBlue),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onOpenApp)
                        .testTag("presentation_skip_button")
                ) {
                    Text(
                        text = "PULAR",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp,
                        color = MutedSteel,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.6f))

            // Interactive slide deck
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth()
            ) { page ->
                val slide = slides[page]
                PresentationSlideCard(slide = slide)
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Animated page indicator pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(slides.size) { idx ->
                    val selected = pagerState.currentPage == idx
                    val width by animateDpAsState(
                        targetValue = if (selected) 26.dp else 8.dp,
                        animationSpec = tween(250),
                        label = "dot_width"
                    )
                    val color by animateColorAsState(
                        targetValue = if (selected) currentSlide.accent else CardBorderBlue,
                        animationSpec = tween(250),
                        label = "dot_color"
                    )
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(color)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.8f))

            // Bottom primary action: Próximo -> Abrir o App
            Button(
                onClick = {
                    if (isLastPage) {
                        onOpenApp()
                    } else {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isLastPage) EmeraldLive else NocGlowBlue,
                    contentColor = if (isLastPage) DeepSpaceNavy else IceWhite
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag(if (isLastPage) "presentation_open_app_button" else "presentation_next_button")
            ) {
                Text(
                    text = if (isLastPage) "ABRIR ROTANET" else "PRÓXIMO",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = if (isLastPage) Icons.Rounded.PlayArrow else Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Terminal,
                    contentDescription = null,
                    tint = EmeraldLive.copy(alpha = 0.8f),
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "SISTEMA PRONTO • TELEMETRIA REAL",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.5.sp,
                    letterSpacing = 0.9.sp,
                    color = MutedSteel
                )
            }
        }
    }
}

@Composable
private fun PresentationSlideCard(slide: PresentationSlide) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface.copy(alpha = 0.92f)),
        border = BorderStroke(1.dp, slide.accent.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 28.dp)
        ) {
            Surface(
                color = slide.accent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(0.75.dp, slide.accent.copy(alpha = 0.45f))
            ) {
                Text(
                    text = slide.codeTag,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = slide.accent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(slide.accent.copy(alpha = 0.28f), ElevatedSlate)
                        )
                    )
            ) {
                Surface(
                    color = Color.Transparent,
                    shape = CircleShape,
                    border = BorderStroke(1.6.dp, slide.accent.copy(alpha = 0.75f)),
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            imageVector = slide.icon,
                            contentDescription = slide.title,
                            tint = slide.accent,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = slide.title,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = IceWhite,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = slide.subtitle,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = MutedSteel,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth()
            ) {
                slide.highlights.forEach { tag ->
                    Surface(
                        color = ElevatedSlate,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(0.7.dp, CardBorderBlue)
                    ) {
                        Text(
                            text = tag,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 7.8.sp,
                            fontWeight = FontWeight.Bold,
                            color = slide.accent,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}
