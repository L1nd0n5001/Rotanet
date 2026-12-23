package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.model.OsiAccentRole
import com.example.model.OsiEncapsulationDirection
import com.example.model.OsiLayerSpec
import com.example.model.OsiModelBuilder
import com.example.model.OsiStackAnalysis
import com.example.model.TraceSessionState
import com.example.ui.theme.AmberPacket
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberCyanDark
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.IceWhite
import com.example.ui.theme.IndigoNode
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.SubtleDivider

@Composable
fun ClassroomProtocolsView(
    state: TraceSessionState,
    modifier: Modifier = Modifier
) {
    var direction by remember { mutableStateOf(OsiEncapsulationDirection.ENCAPSULATION_TX) }
    var expandedLayers by remember { mutableStateOf(setOf(7)) }
    var onlyAlerts by remember { mutableStateOf(false) }

    val analysis = remember(state, direction) {
        OsiModelBuilder.buildFull7Layers(state, direction)
    }

    val alertCount = remember(analysis) {
        analysis.layers.count { it.hasActiveAlert }
    }

    val displayedLayers = remember(analysis, onlyAlerts) {
        if (onlyAlerts && analysis.layers.any { it.hasActiveAlert }) {
            analysis.layers.filter { it.hasActiveAlert }
        } else {
            analysis.layers
        }
    }

    val allExpanded = displayedLayers.isNotEmpty() && displayedLayers.all { it.layerNumber in expandedLayers }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("classroom_protocols_list")
    ) {
        // 1. Hero Header + Live Stack Summary
        item {
            OsiOverviewHeroCard(state = state, analysis = analysis)
        }

        // 2. Encapsulation vs Decapsulation Switcher
        item {
            OsiDirectionSelectorCard(
                direction = direction,
                onSelectDirection = { direction = it }
            )
        }

        // 3. Visual Nested Packet / Frame Encapsulation Anatomy
        item {
            OsiPacketNestingDiagramCard(analysis = analysis)
        }

        // 4. Quick Controls Bar (Expand All / Filter Alerts)
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = ElevatedSlate,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            expandedLayers = if (allExpanded) {
                                emptySet()
                            } else {
                                displayedLayers.map { it.layerNumber }.toSet()
                            }
                        }
                        .testTag("osi_toggle_all_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = if (allExpanded) Icons.Default.UnfoldLess else Icons.Default.UnfoldMore,
                            contentDescription = if (allExpanded) "Recolher todas as camadas" else "Expandir todas as camadas",
                            tint = CyberCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (allExpanded) "Recolher Todas" else "Expandir Todas (7)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CyberCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (alertCount > 0) {
                    val activeFilter = onlyAlerts
                    Surface(
                        color = if (activeFilter) ElectricCoral.copy(alpha = 0.22f) else ElevatedSlate,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ElectricCoral.copy(alpha = if (activeFilter) 1f else 0.55f)),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onlyAlerts = !onlyAlerts
                                if (!onlyAlerts) {
                                    expandedLayers = analysis.layers.filter { it.hasActiveAlert }.map { it.layerNumber }.toSet()
                                }
                            }
                            .testTag("osi_filter_alerts_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = "Filtrar camadas com alerta",
                                tint = ElectricCoral,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (activeFilter) "Mostrar 7" else "Alertas ($alertCount)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = ElectricCoral
                            )
                        }
                    }
                }
            }
        }

        // 5. All 7 Interactive OSI Layer Cards
        items(displayedLayers, key = { it.layerNumber }) { layer ->
            val isExpanded = layer.layerNumber in expandedLayers
            OsiLayerDetailCard(
                layer = layer,
                direction = direction,
                isExpanded = isExpanded,
                onToggle = {
                    expandedLayers = if (isExpanded) {
                        expandedLayers - layer.layerNumber
                    } else {
                        expandedLayers + layer.layerNumber
                    }
                }
            )
        }

        // 6. OSI (7) vs TCP/IP (4) Equivalence Table
        item {
            OsiVsTcpIpMatrixCard()
        }

        // 7. Android Permissions Explanation Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                border = BorderStroke(1.dp, CardBorderBlue),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Permissões Android",
                            tint = AmberPacket,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Por que o Android pede Permissões?",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "• INTERNET & ACCESS_NETWORK_STATE (L3–L7): Permissões normais para abrir sockets DNS/TCP/TLS, rodar sondas ICMP e auditar cabeçalhos HTTP.\n• ACCESS_FINE_LOCATION & Wi-Fi (L1–L2): Permissões em tempo de execução usadas para ler BSSID, canal de rádio RF, SSID e posicionar o aparelho no mapa. Se negadas, o app usa fallback por IP público.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedSteel
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OsiOverviewHeroCard(
    state: TraceSessionState,
    analysis: OsiStackAnalysis
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ElevatedSlate),
        border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.School,
                    contentDescription = "Arquitetura OSI",
                    tint = CyberCyan,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Modelo OSI Completo (Camadas 1 a 7)",
                        style = MaterialTheme.typography.titleMedium,
                        color = IceWhite
                    )
                    Text(
                        text = "Alvo: ${state.effectiveDestinationServiceName}",
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFamily,
                        color = CyberCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Inspecione cada uma das 7 camadas separadamente com PDUs, campos reais de cabeçalho (IP, TCP, TLS, MAC, RF) e alertas de vulnerabilidade mapeados na rota atual.",
                style = MaterialTheme.typography.bodyMedium,
                color = MutedSteel
            )
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetricChip(label = "MTU ${analysis.mtuBytes}B", color = CyberCyan)
                MetricChip(label = "MSS ${analysis.mssBytes}B", color = IndigoNode)
                MetricChip(label = "Overhead ~${analysis.totalHeaderOverheadBytes}B", color = AmberPacket)
                MetricChip(
                    label = if (state.transport?.isTls == true) "Cripto TLS Ativa" else "TCP/UDP",
                    color = if (state.transport?.isTls == true) EmeraldLive else ElectricCoral
                )
            }
        }
    }
}

@Composable
private fun OsiDirectionSelectorCard(
    direction: OsiEncapsulationDirection,
    onSelectDirection: (OsiEncapsulationDirection) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, CardBorderBlue),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "FLUXO DO PACOTE NA PILHA OSI",
                style = MaterialTheme.typography.labelSmall,
                color = CyberCyan
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                DirectionPill(
                    selected = direction == OsiEncapsulationDirection.ENCAPSULATION_TX,
                    label = "Envio (7→1)",
                    icon = Icons.Default.ArrowDownward,
                    accent = CyberCyan,
                    onClick = { onSelectDirection(OsiEncapsulationDirection.ENCAPSULATION_TX) },
                    modifier = Modifier.weight(1f),
                    testTag = "osi_direction_tx"
                )
                DirectionPill(
                    selected = direction == OsiEncapsulationDirection.DECAPSULATION_RX,
                    label = "Recepção (1→7)",
                    icon = Icons.Default.ArrowUpward,
                    accent = EmeraldLive,
                    onClick = { onSelectDirection(OsiEncapsulationDirection.DECAPSULATION_RX) },
                    modifier = Modifier.weight(1f),
                    testTag = "osi_direction_rx"
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = direction.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MutedSteel
            )
        }
    }
}

@Composable
private fun DirectionPill(
    selected: Boolean,
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    Surface(
        color = if (selected) accent.copy(alpha = 0.2f) else ElevatedSlate,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (selected) accent else CardBorderBlue),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) accent else MutedSteel,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accent else MutedSteel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OsiPacketNestingDiagramCard(analysis: OsiStackAnalysis) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, CardBorderBlue),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.DataObject,
                    contentDescription = "Anatomia do Quadro",
                    tint = AmberPacket,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "ANATOMIA DO QUADRO NO FIO / RÁDIO (ENCAPSULAMENTO)",
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberPacket
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .background(DeepSpaceNavy, RoundedCornerShape(10.dp))
                    .padding(8.dp)
            ) {
                FrameBlock("L1 Preâmbulo", "8B", MutedSteel)
                FrameBlock("L2 MAC", "18B", EmeraldLive)
                FrameBlock("L3 IPv4", "20B", CyberCyan)
                FrameBlock("L4 TCP", "20B", IndigoNode)
                FrameBlock("L5 Sessão", "9B", IndigoNode.copy(alpha = 0.85f))
                FrameBlock("L6 TLS", "29B", AmberPacket)
                FrameBlock("L7 Dados HTTP/DNS", "Payload", ElectricCoral)
                FrameBlock("L2 FCS", "4B", EmeraldLive)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Cada cabeçalho envolve o anterior como uma boneca russa: útil para o roteador ler apenas L2/L3 sem abrir seus dados L6/L7.",
                fontSize = 11.sp,
                color = MutedSteel
            )
        }
    }
}

@Composable
private fun FrameBlock(title: String, bytes: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.7f))
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            Text(
                text = title,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Text(
                text = bytes,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 9.sp,
                color = IceWhite
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OsiLayerDetailCard(
    layer: OsiLayerSpec,
    direction: OsiEncapsulationDirection,
    isExpanded: Boolean,
    onToggle: () -> Unit
) {
    val accent = accentForRole(layer.accentRole)
    val borderColor = when {
        layer.hasActiveAlert -> ElectricCoral
        isExpanded -> accent
        else -> CardBorderBlue
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("osi_layer_${layer.layerNumber}")
            .clickable(onClick = onToggle)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            color = accent.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "L${layer.layerNumber}",
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            color = ElevatedSlate,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, CardBorderBlue)
                        ) {
                            Text(
                                text = layer.tcpIpEquivalent,
                                fontSize = 10.sp,
                                color = MutedSteel,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            color = DeepSpaceNavy,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "PDU: ${layer.pduName}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = IceWhite.copy(alpha = 0.85f),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (layer.hasActiveAlert) {
                            Surface(
                                color = ElectricCoral.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "ALERTA",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ElectricCoral,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(7.dp))
                    Text(
                        text = layer.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = IceWhite
                    )
                    Text(
                        text = layer.shortTitle,
                        fontSize = 12.sp,
                        color = MutedSteel
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = layer.protocols,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        color = accent
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "Recolher ${layer.name}" else "Expandir ${layer.name}",
                        tint = if (isExpanded) accent else MutedSteel
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 12.dp)
                ) {
                    HorizontalDivider(color = SubtleDivider)

                    // 1. Role in current direction (TX vs RX)
                    val directionLabel = if (direction == OsiEncapsulationDirection.ENCAPSULATION_TX) {
                        "NO ENVIO (ENCAPSULAMENTO)"
                    } else {
                        "NA RECEPÇÃO (DESENCAPSULAMENTO)"
                    }
                    val actionText = if (direction == OsiEncapsulationDirection.ENCAPSULATION_TX) {
                        layer.actionTx
                    } else {
                        layer.actionRx
                    }
                    Column {
                        Text(
                            text = directionLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = actionText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = IceWhite.copy(alpha = 0.92f)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Envelope / Cabeçalho: ${layer.headerAdded}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = AmberPacket
                        )
                    }

                    // 2. Protocol Header Fields Breakdown
                    Surface(
                        color = DeepSpaceNavy,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CardBorderBlue)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Layers,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "CAMPOS DO CABEÇALHO & ESTRUTURA PDU",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            layer.headerFieldsBreakdown.forEach { (k, v) ->
                                TelemetryRow(k, v)
                            }
                        }
                    }

                    // 3. Real Live Telemetry from active session
                    Surface(
                        color = ElevatedSlate,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Sensors,
                                    contentDescription = null,
                                    tint = EmeraldLive,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "DADOS REAIS DA CONEXÃO ATUAL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldLive
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            layer.liveFields.forEach { (k, v) ->
                                TelemetryRow(k, v)
                            }
                        }
                    }

                    // 4. Security & Layer Failure Diagnostics
                    val secAccent = if (layer.hasActiveAlert) ElectricCoral else IndigoNode
                    Surface(
                        color = secAccent.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, secAccent.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (layer.hasActiveAlert) Icons.Default.WarningAmber else Icons.Default.Security,
                                    contentDescription = null,
                                    tint = secAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (layer.hasActiveAlert) {
                                        "ALERTAS & VULNERABILIDADES DETECTADAS NESTA CAMADA"
                                    } else {
                                        "SEGURANÇA & FALHAS TÍPICAS NESTA CAMADA"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = secAccent
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            layer.securityNotes.forEach { note ->
                                Text(
                                    text = "• $note",
                                    fontSize = 12.sp,
                                    color = IceWhite.copy(alpha = 0.9f),
                                    modifier = Modifier.padding(bottom = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OsiVsTcpIpMatrixCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, CardBorderBlue),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = "EQUIVALÊNCIA: MODELO OSI (7) × TCP/IP (4)",
                style = MaterialTheme.typography.labelSmall,
                color = CyberCyan
            )
            Spacer(modifier = Modifier.height(8.dp))
            TcpIpMappingRow(
                osiGroup = "L7 Aplicação + L6 Apresentação + L5 Sessão",
                tcpIpLayer = "4. Aplicação",
                protocols = "HTTP/2, DNS, TLS 1.3, Sockets",
                accent = ElectricCoral
            )
            TcpIpMappingRow(
                osiGroup = "L4 Transporte",
                tcpIpLayer = "3. Transporte",
                protocols = "TCP (Handshake/ACK), UDP",
                accent = CyberCyan
            )
            TcpIpMappingRow(
                osiGroup = "L3 Rede",
                tcpIpLayer = "2. Internet",
                protocols = "IPv4, IPv6, ICMP, BGP, NAT",
                accent = EmeraldLive
            )
            TcpIpMappingRow(
                osiGroup = "L2 Enlace + L1 Física",
                tcpIpLayer = "1. Acesso à Rede",
                protocols = "Wi-Fi 802.11, ARP, MAC, Fibra",
                accent = AmberPacket
            )
        }
    }
}

@Composable
private fun TcpIpMappingRow(
    osiGroup: String,
    tcpIpLayer: String,
    protocols: String,
    accent: Color
) {
    Surface(
        color = ElevatedSlate,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, CardBorderBlue),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = osiGroup,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = IceWhite
                )
                Text(
                    text = protocols,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = MutedSteel
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                color = accent.copy(alpha = 0.16f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = tcpIpLayer,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun MetricChip(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.15f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

private fun accentForRole(role: OsiAccentRole): Color {
    return when (role) {
        OsiAccentRole.APP_CORAL -> ElectricCoral
        OsiAccentRole.PRESENTATION_AMBER -> AmberPacket
        OsiAccentRole.SESSION_PURPLE -> CyberCyanDark
        OsiAccentRole.TRANSPORT_INDIGO -> IndigoNode
        OsiAccentRole.NETWORK_CYAN -> CyberCyan
        OsiAccentRole.DATALINK_EMERALD -> EmeraldLive
        OsiAccentRole.PHYSICAL_STEEL -> MutedSteel
    }
}
