package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ProtocolFilter
import com.example.model.TraceSessionState
import com.example.ui.theme.AmberPacket
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.IceWhite
import com.example.ui.theme.IndigoNode
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MutedSteel

fun protocolFilterAccent(filter: ProtocolFilter): Color {
    return when (filter) {
        ProtocolFilter.ALL -> CyberCyan
        ProtocolFilter.DNS -> IndigoNode
        ProtocolFilter.TCP -> CyberCyan
        ProtocolFilter.TLS -> EmeraldLive
        ProtocolFilter.HTTP -> ElectricCoral
        ProtocolFilter.ICMP -> AmberPacket
    }
}

@Composable
fun ProtocolFilterPanel(
    state: TraceSessionState,
    onSelectFilter: (ProtocolFilter) -> Unit,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeFilter = state.selectedProtocolFilter
    val activeAccent = protocolFilterAccent(activeFilter)
    val totalCount = state.visibleHops.size
    val filteredCount = state.filteredHops.size

    Surface(
        color = MidnightSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (activeFilter == ProtocolFilter.ALL) CardBorderBlue else activeAccent.copy(alpha = 0.65f)
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("protocol_filter_panel")
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .padding(vertical = 2.dp)
                    .testTag("protocol_filter_header")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.FilterAlt,
                        contentDescription = "Filtro de protocolos",
                        tint = activeAccent,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (activeFilter == ProtocolFilter.ALL) {
                            "Filtrar Pacotes e PDUs"
                        } else {
                            "Filtro Ativo: ${activeFilter.label}"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = IceWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (totalCount > 0) {
                        Surface(
                            color = activeAccent.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "$filteredCount/$totalCount nós",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                color = activeAccent,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Icon(
                        imageVector = if (state.isFilterPanelExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (state.isFilterPanelExpanded) "Recolher filtros" else "Expandir filtros",
                        tint = MutedSteel,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            AnimatedVisibility(visible = state.isFilterPanelExpanded) {
                Column(modifier = Modifier.padding(top = 6.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        ProtocolFilter.entries.forEach { filter ->
                            val selected = activeFilter == filter
                            val accent = protocolFilterAccent(filter)
                            val count = if (totalCount > 0) state.countHopsForFilter(filter) else null
                            val chipLabel = if (count != null && filter != ProtocolFilter.ALL) {
                                "${filter.label} ($count)"
                            } else {
                                filter.label
                            }

                            FilterChip(
                                selected = selected,
                                onClick = { onSelectFilter(filter) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (count == 0) MutedSteel.copy(alpha = 0.4f) else accent)
                                    )
                                },
                                label = {
                                    Text(
                                        text = chipLabel,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 11.sp
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = ElevatedSlate,
                                    labelColor = if (count == 0) MutedSteel.copy(alpha = 0.6f) else MutedSteel,
                                    selectedContainerColor = accent.copy(alpha = 0.2f),
                                    selectedLabelColor = accent
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = CardBorderBlue,
                                    selectedBorderColor = accent
                                ),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("protocol_filter_chip_${filter.name.lowercase()}")
                            )
                        }
                    }

                    if (activeFilter != ProtocolFilter.ALL) {
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = activeFilter.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = activeAccent.copy(alpha = 0.92f),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}
