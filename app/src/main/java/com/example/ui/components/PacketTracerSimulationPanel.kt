package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.window.Dialog
import com.example.model.PacketTracerEvent
import com.example.model.PduDirection
import com.example.model.ProtocolFilter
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
import com.example.ui.theme.SubtleDivider

@Composable
fun PacketTracerEventPanel(
    events: List<PacketTracerEvent>,
    activeEventIndex: Int,
    activeFilter: ProtocolFilter,
    isPlaying: Boolean,
    playbackSpeed: Float,
    onStepBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onStepForward: () -> Unit,
    onCycleSpeed: () -> Unit,
    onSelectEvent: (Int) -> Unit,
    onInspectEvent: (PacketTracerEvent) -> Unit,
    modifier: Modifier = Modifier,
    fillListHeight: Boolean = false
) {
    val listState = rememberLazyListState()

    LaunchedEffect(activeEventIndex, events.size) {
        if (events.isNotEmpty() && activeEventIndex in events.indices) {
            listState.animateScrollToItem(activeEventIndex)
        }
    }

    Surface(
        color = MidnightSurface,
        border = BorderStroke(1.dp, CardBorderBlue),
        modifier = modifier
            .fillMaxWidth()
            .testTag("pt_simulation_event_panel")
    ) {
        Column {
            // Packet Tracer Simulation Controls Strip
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ElevatedSlate.copy(alpha = 0.72f))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "SIMULAÇÃO",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberPacket,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    if (events.isNotEmpty()) {
                        Surface(
                            color = CyberCyan.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "${(activeEventIndex + 1).coerceAtMost(events.size)}/${events.size} PDUs",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = CyberCyan,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // Capture/Forward, Play, Back, Speed
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onStepBack,
                        enabled = events.isNotEmpty(),
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("pt_step_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Voltar PDU",
                            tint = if (events.isNotEmpty()) IceWhite else MutedSteel.copy(alpha = 0.4f)
                        )
                    }
                    IconButton(
                        onClick = onTogglePlay,
                        enabled = events.isNotEmpty(),
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(CyberCyan.copy(alpha = 0.2f))
                            .testTag("pt_play_pause_button")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pausar captura automática" else "Auto capturar PDUs",
                            tint = CyberCyan
                        )
                    }
                    IconButton(
                        onClick = onStepForward,
                        enabled = events.isNotEmpty(),
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("pt_capture_forward_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Capturar / Avançar PDU",
                            tint = if (events.isNotEmpty()) AmberPacket else MutedSteel.copy(alpha = 0.4f)
                        )
                    }

                    Surface(
                        color = DeepSpaceNavy,
                        shape = RoundedCornerShape(7.dp),
                        border = BorderStroke(1.dp, CardBorderBlue),
                        modifier = Modifier
                            .clickable(onClick = onCycleSpeed)
                            .testTag("pt_speed_button")
                    ) {
                        Text(
                            text = "${playbackSpeed}x",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = CyberCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = SubtleDivider)

            // Column Header (Cisco Packet Tracer Event List Columns)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DeepSpaceNavy.copy(alpha = 0.85f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text("PDU", style = ptColHeaderStyle(), modifier = Modifier.width(34.dp))
                Text("Tempo", style = ptColHeaderStyle(), modifier = Modifier.width(56.dp))
                Text("Origem → Destino", style = ptColHeaderStyle(), modifier = Modifier.weight(1f))
                Text("Tipo", style = ptColHeaderStyle(), modifier = Modifier.width(52.dp))
                Text("OSI", style = ptColHeaderStyle(), modifier = Modifier.width(36.dp))
            }

            HorizontalDivider(color = SubtleDivider)

            if (events.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Text(
                        text = if (activeFilter == ProtocolFilter.ALL) {
                            "Inicie um rastreamento para capturar eventos PDU."
                        } else {
                            "Nenhum evento ${activeFilter.label} capturado para este destino."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedSteel,
                        fontSize = 12.sp
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = if (fillListHeight) {
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 175.dp)
                    }
                ) {
                    itemsIndexed(events, key = { _, e -> e.id }) { idx, event ->
                        val isActive = idx == activeEventIndex
                        val protoColor = pduProtocolColor(event.protocol)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isActive) protoColor.copy(alpha = 0.14f) else Color.Transparent
                                )
                                .clickable { onSelectEvent(idx) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("pt_event_row_$idx")
                        ) {
                            // Envelope swatch
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .width(34.dp)
                            ) {
                                Surface(
                                    color = protoColor.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(5.dp),
                                    border = BorderStroke(1.dp, protoColor)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Mail,
                                        contentDescription = "PDU ${event.protocol}",
                                        tint = protoColor,
                                        modifier = Modifier
                                            .padding(4.dp)
                                            .size(13.dp)
                                    )
                                }
                            }

                            Text(
                                text = "${"%.1f".format(event.timeMs)}ms",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = if (isActive) IceWhite else MutedSteel,
                                modifier = Modifier.width(56.dp),
                                maxLines = 1
                            )

                            Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                                Text(
                                    text = "${event.sourceName} → ${event.destName}",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isActive) IceWhite else IceWhite.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = event.info,
                                    fontSize = 10.sp,
                                    color = MutedSteel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Surface(
                                color = protoColor.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(5.dp),
                                modifier = Modifier.width(48.dp)
                            ) {
                                Text(
                                    text = event.protocol,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = protoColor,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(4.dp))

                            IconButton(
                                onClick = { onInspectEvent(event) },
                                modifier = Modifier
                                    .size(32.dp)
                                    .testTag("pt_event_inspect_$idx")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Layers,
                                    contentDescription = "Inspecionar camadas OSI",
                                    tint = if (isActive) protoColor else MutedSteel,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        HorizontalDivider(color = SubtleDivider.copy(alpha = 0.55f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ptColHeaderStyle() = MaterialTheme.typography.labelSmall.copy(
    fontSize = 9.5.sp,
    color = MutedSteel,
    fontWeight = FontWeight.Bold
)

@Composable
fun PduInspectorDialog(
    event: PacketTracerEvent,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val protoColor = pduProtocolColor(event.protocol)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = MidnightSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.4.dp, protoColor),
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pt_pdu_inspector_dialog")
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Surface(
                            color = protoColor.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, protoColor)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mail,
                                contentDescription = null,
                                tint = protoColor,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Informações da PDU • ${event.protocol}",
                                style = MaterialTheme.typography.titleMedium,
                                color = IceWhite
                            )
                            Text(
                                text = "${event.sourceName} → ${event.destName} (${"%.1f".format(event.timeMs)} ms)",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = protoColor
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("pt_pdu_dialog_close")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Fechar inspetor de PDU",
                            tint = MutedSteel
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Packet Tracer Tabs: OSI Model | Outbound PDU Details
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = ElevatedSlate,
                    contentColor = protoColor,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = protoColor
                        )
                    },
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Modelo OSI", fontSize = 12.sp) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Detalhes PDU", fontSize = 12.sp) }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (selectedTab == 0) {
                        event.osiLayers.forEach { layer ->
                            val borderColor = if (layer.isHighlighted) protoColor.copy(alpha = 0.7f) else CardBorderBlue
                            Surface(
                                color = if (layer.isHighlighted) ElevatedSlate else DeepSpaceNavy.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, borderColor),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    Surface(
                                        color = if (layer.isHighlighted) protoColor.copy(alpha = 0.22f) else SubtleDivider,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "L${layer.layerNumber}",
                                            fontFamily = JetBrainsMonoFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = if (layer.isHighlighted) protoColor else MutedSteel,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = layer.layerName,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (layer.isHighlighted) IceWhite else MutedSteel
                                        )
                                        Text(
                                            text = layer.summary,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 11.sp,
                                            color = if (layer.isHighlighted) IceWhite.copy(alpha = 0.88f) else MutedSteel
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Outbound / Inbound Frame & Header Diagram
                        Surface(
                            color = ElevatedSlate,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CardBorderBlue),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "ENCAPSULAMENTO DO QUADRO / PACOTE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = protoColor
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                val dirLabel = when (event.direction) {
                                    PduDirection.OUTBOUND -> "Saída (Outbound PDU)"
                                    PduDirection.INBOUND -> "Retorno (Inbound PDU)"
                                    PduDirection.HOP_BY_HOP -> "Encaminhamento Salto-a-Salto"
                                }
                                TelemetryRow("Direção", dirLabel)
                                TelemetryRow("Protocolo", event.protocol)
                                TelemetryRow("Origem", "${event.sourceName} (${event.sourceIp})")
                                TelemetryRow("Destino", "${event.destName} (${event.destIp})")
                                TelemetryRow("Instante", "${"%.1f".format(event.timeMs)} ms")
                                TelemetryRow("Evento", event.info)
                            }
                        }

                        Surface(
                            color = DeepSpaceNavy,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Dica para a Aula:",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = EmeraldLive
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "Observe que os IPs de Origem e Destino permanecem na Camada 3 (Rede), enquanto o quadro da Camada 2 (MAC) é reescrito em cada roteador do caminho.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MutedSteel,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onDismiss,
                    border = BorderStroke(1.dp, protoColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Fechar", color = protoColor, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
