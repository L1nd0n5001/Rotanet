package com.example.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DataObject
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BaselineDeltaStatus
import com.example.model.DetailsSubTab
import com.example.model.GeoViewMode
import com.example.model.PacketTracerEvent
import com.example.model.PresetTarget
import com.example.model.ProtocolFilter
import com.example.model.TraceHop
import com.example.model.TraceSessionState
import com.example.model.VisualizationTab
import com.example.network.MapTileManager
import com.example.network.SystemHealthReader
import com.example.ui.theme.AmberPacket
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.GlassCardSurface
import com.example.ui.theme.IceWhite
import com.example.ui.theme.IndigoNode
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MutedSteel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeTraceDashboard(
    state: TraceSessionState,
    presets: List<PresetTarget>,
    onInputChange: (String) -> Unit,
    onTrace: () -> Unit,
    onStop: () -> Unit,
    onPresetClick: (PresetTarget) -> Unit,
    onRequestPermission: () -> Unit,
    onDismissPermissionBanner: () -> Unit,
    onNavigateTab: (VisualizationTab) -> Unit,
    onNavigateWithFilter: (VisualizationTab, ProtocolFilter) -> Unit,
    onSelectDetailsSubTab: (DetailsSubTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val hairline = CardBorderBlue.copy(alpha = 0.85f)
    val health = remember(
        state.visibleHops,
        state.securityAudit,
        state.telemetry,
        state.wifiReport,
        state.netToolsState.dhcpResult,
        state.isTracing
    ) {
        SystemHealthReader.capture(context, state)
    }
    val clockLabel = remember(state.isTracing, state.hops.size, state.securityAudit?.scannedAtEpochMs) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 680.dp

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .background(DeepSpaceNavy)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(CyberCyan.copy(alpha = 0.11f), Color.Transparent),
                            center = Offset(size.width * 0.22f, size.height * 0.02f),
                            radius = size.width * 0.72f
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(EmeraldLive.copy(alpha = 0.05f), Color.Transparent),
                            center = Offset(size.width * 0.85f, size.height * 0.18f),
                            radius = size.width * 0.55f
                        )
                    )
                }
                .testTag("home_trace_dashboard")
        ) {
            // 1. NOC Overview Header (matched to reference screenshot)
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        RotaNetBrandEmblem(size = 34.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "— NOC // TELEMETRIA DE REDE",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 8.sp,
                                letterSpacing = 0.9.sp,
                                color = CyberCyan.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
                                fontSize = 19.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = MidnightSurface,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(0.9.dp, EmeraldLive.copy(alpha = 0.45f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(if (state.isTracing) AmberPacket else EmeraldLive)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (isWide) "LIVE $clockLabel" else clockLabel,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldLive
                                )
                            }
                        }

                        val permGranted = state.telemetry.locationPermissionGranted
                        val gpsAccent = if (permGranted) EmeraldLive else AmberPacket
                        Surface(
                            color = MidnightSurface,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(0.8.dp, gpsAccent.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onRequestPermission)
                                .testTag("permission_status_pill")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = if (permGranted) Icons.Rounded.LocationOn else Icons.Rounded.LocationOff,
                                    contentDescription = "Permissão de localização",
                                    tint = gpsAccent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "GPS",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = gpsAccent
                                )
                            }
                        }
                    }
                }
            }

            // 1b. KPI Status Strip (6 sharp NOC telemetry counters)
            item {
                val kpiItems = listOf(
                    Triple("NÓS ATIVOS", "${health.nodesUpCount}", Triple("/${health.nodesTotalCount}", Icons.Rounded.CheckCircle, EmeraldLive)),
                    Triple("SEM RESPOSTA", "${state.visibleHops.count { it.rttMs == null && !it.isOrigin }}", Triple("", Icons.Rounded.Cancel, ElectricCoral)),
                    Triple("ESTIMADOS", "${health.nodesDegradedCount}", Triple("/${health.nodesTotalCount}", Icons.Rounded.WarningAmber, AmberPacket)),
                    Triple("ALERTAS", "${health.activeAlertCount}", Triple("", Icons.Rounded.Notifications, AmberPacket)),
                    Triple("CRÍTICOS", "${health.criticalAlertCount}", Triple("", Icons.Rounded.Bolt, ElectricCoral)),
                    Triple("HISTÓRICO", "${state.traceHistory.size}", Triple("", Icons.Rounded.ShowChart, CyberCyan))
                )
                if (isWide) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        kpiItems.forEachIndexed { idx, (label, metricValue, meta) ->
                            val onTap: (() -> Unit) = when (idx) {
                                0, 1, 2 -> ({ onNavigateTab(VisualizationTab.PACKET_TRACER) })
                                3, 4 -> ({ onNavigateTab(VisualizationTab.SECURITY) })
                                else -> ({ onNavigateTab(VisualizationTab.HISTORY_BASELINE) })
                            }
                            NocKpiTile(
                                label = label,
                                value = metricValue,
                                suffix = meta.first,
                                icon = meta.second,
                                accent = meta.third,
                                onClick = onTap,
                                modifier = Modifier.weight(1f),
                                testTag = "noc_kpi_$idx"
                            )
                        }
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        kpiItems.forEachIndexed { idx, (label, metricValue, meta) ->
                            val onTap: (() -> Unit) = when (idx) {
                                0, 1, 2 -> ({ onNavigateTab(VisualizationTab.PACKET_TRACER) })
                                3, 4 -> ({ onNavigateTab(VisualizationTab.SECURITY) })
                                else -> ({ onNavigateTab(VisualizationTab.HISTORY_BASELINE) })
                            }
                            NocKpiTile(
                                label = label,
                                value = metricValue,
                                suffix = meta.first,
                                icon = meta.second,
                                accent = meta.third,
                                onClick = onTap,
                                modifier = Modifier.width(108.dp),
                                testTag = "noc_kpi_$idx"
                            )
                        }
                    }
                }
            }

            // 1c. Centerpiece Radial Health Gauges + Diagnostic Forecast Panel
            item {
                NocHealthGaugesPanel(
                    health = health,
                    isWide = isWide,
                    onOpenReports = { onNavigateTab(VisualizationTab.REPORTS) },
                    onOpenSecurity = { onNavigateTab(VisualizationTab.SECURITY) }
                )
            }

            // 1d. Split Infrastructure Inventory + Live Topo-Map Preview
            item {
                if (isWide) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        NocInventoryCard(
                            hops = state.visibleHops,
                            deviceDisplayName = state.deviceDisplayName,
                            destinationServiceName = state.effectiveDestinationServiceName,
                            gatewayIp = state.telemetry.gatewayIp,
                            onOpenTopology = { onNavigateTab(VisualizationTab.PACKET_TRACER) },
                            onOpenNetTools = { onNavigateTab(VisualizationTab.NET_TOOLS) },
                            modifier = Modifier.weight(0.58f)
                        )
                        NocMiniTopoMapCard(
                            hops = state.visibleHops,
                            isTracing = state.isTracing,
                            localIp = state.telemetry.localIp,
                            gatewayIp = state.telemetry.gatewayIp,
                            targetInput = state.targetInput,
                            onOpenFullTopology = { onNavigateTab(VisualizationTab.PACKET_TRACER) },
                            modifier = Modifier.weight(0.42f)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        NocMiniTopoMapCard(
                            hops = state.visibleHops,
                            isTracing = state.isTracing,
                            localIp = state.telemetry.localIp,
                            gatewayIp = state.telemetry.gatewayIp,
                            targetInput = state.targetInput,
                            onOpenFullTopology = { onNavigateTab(VisualizationTab.PACKET_TRACER) }
                        )
                        NocInventoryCard(
                            hops = state.visibleHops,
                            deviceDisplayName = state.deviceDisplayName,
                            destinationServiceName = state.effectiveDestinationServiceName,
                            gatewayIp = state.telemetry.gatewayIp,
                            onOpenTopology = { onNavigateTab(VisualizationTab.PACKET_TRACER) },
                            onOpenNetTools = { onNavigateTab(VisualizationTab.NET_TOOLS) }
                        )
                    }
                }
            }

        // 2. Floating Spotlight Search Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = GlassCardSurface.copy(alpha = 0.88f)),
                border = BorderStroke(0.75.dp, hairline),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = state.targetInput,
                            onValueChange = onInputChange,
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = "IP ou domínio (ex: google.com)",
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MutedSteel.copy(alpha = 0.65f)
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = CyberCyan,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                color = IceWhite
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    keyboard?.hide()
                                    onTrace()
                                }
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyberCyan.copy(alpha = 0.7f),
                                unfocusedBorderColor = IceWhite.copy(alpha = 0.08f),
                                focusedContainerColor = DeepSpaceNavy.copy(alpha = 0.65f),
                                unfocusedContainerColor = DeepSpaceNavy.copy(alpha = 0.45f),
                                cursorColor = CyberCyan
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("target_ip_url_input")
                        )

                        Surface(
                            color = if (state.isTracing) ElectricCoral else CyberCyan,
                            shape = CircleShape,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .clickable {
                                    keyboard?.hide()
                                    if (state.isTracing) onStop() else onTrace()
                                }
                                .testTag("trace_action_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (state.isTracing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = if (state.isTracing) "Parar rastreamento" else "Iniciar rastreamento",
                                    tint = DeepSpaceNavy,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        presets.forEach { preset ->
                            val selected = state.targetInput.equals(preset.target, ignoreCase = true)
                            Surface(
                                color = if (selected) CyberCyan.copy(alpha = 0.16f) else IceWhite.copy(alpha = 0.04f),
                                shape = RoundedCornerShape(999.dp),
                                border = if (selected) BorderStroke(0.75.dp, CyberCyan.copy(alpha = 0.45f)) else null,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        keyboard?.hide()
                                        onPresetClick(preset)
                                    }
                            ) {
                                Text(
                                    text = preset.label,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) CyberCyan else MutedSteel,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = state.isTracing || state.errorMessage != null) {
                        Column(modifier = Modifier.padding(top = 10.dp)) {
                            if (state.isTracing) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = state.phase.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CyberCyan
                                    )
                                    Text(
                                        text = "${state.hops.size} nós",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldLive
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { (state.phase.stepIndex / 5f).coerceIn(0.15f, 1f) },
                                    color = CyberCyan,
                                    trackColor = ElevatedSlate,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            }
                            state.errorMessage?.let { err ->
                                Surface(
                                    color = ElectricCoral.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp)
                                ) {
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = IceWhite,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Slim 1-Line Identity & Optional GPS Strip
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = GlassCardSurface.copy(alpha = 0.65f),
                    border = BorderStroke(0.6.dp, hairline),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onNavigateTab(VisualizationTab.DEVICE_PROFILE) }
                        .testTag("dash_card_device_profile")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Smartphone,
                                contentDescription = null,
                                tint = EmeraldLive,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${state.deviceDisplayName.ifBlank { "Dispositivo" }} → ${state.effectiveDestinationServiceName}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = IceWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Editar",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = EmeraldLive
                        )
                    }
                }

                if (state.showPermissionBanner && !state.telemetry.locationPermissionGranted) {
                    Surface(
                        color = CyberCyan.copy(alpha = 0.12f),
                        border = BorderStroke(0.6.dp, CyberCyan.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .testTag("permission_request_card")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(onClick = onRequestPermission)
                                    .padding(start = 10.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)
                                    .testTag("grant_location_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOn,
                                    contentDescription = "Permitir GPS",
                                    tint = CyberCyan,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "GPS",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CyberCyan
                                )
                            }
                            IconButton(onClick = onDismissPermissionBanner) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dispensar aviso de GPS",
                                    tint = MutedSteel,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. Primary Tools Bento Grid (Clean & Airy Above-the-Fold)
        item {
            SectionCategoryHeader(title = "PAINÉIS PRINCIPAIS")
        }

        item {
            val samples = state.liveLatencySamples
            val bloat = state.bufferbloatReport
            val liveAccent = when {
                bloat != null && bloat.grade.code in listOf("D", "F") -> ElectricCoral
                bloat != null && bloat.grade.code in listOf("B", "C") -> AmberPacket
                state.isLiveChartMonitoring || bloat != null -> EmeraldLive
                else -> CyberCyan
            }
            val liveMetric = when {
                state.isRunningBufferbloat -> state.bufferbloatStatus
                bloat != null -> "+${String.format(Locale.US, "%.0f", bloat.bloatDeltaMs)} ms sob carga"
                samples.isNotEmpty() -> "${samples.size} amostras ao vivo"
                else -> "Latência, jitter & fila"
            }
            val liveBadge = when {
                state.isRunningBufferbloat -> "${state.bufferbloatProgress}%"
                bloat != null -> "Nota ${bloat.grade.code}"
                state.isLiveChartMonitoring -> "LIVE"
                else -> "Gráfico"
            }

            val comp = state.baselineComparison
            val histCount = state.traceHistory.size
            val histAccent = when (comp?.status) {
                BaselineDeltaStatus.IMPROVED -> EmeraldLive
                BaselineDeltaStatus.DEGRADED -> ElectricCoral
                BaselineDeltaStatus.CHANGED -> AmberPacket
                BaselineDeltaStatus.STABLE -> CyberCyan
                null -> IndigoNode
            }
            val histMetric = when {
                comp != null -> comp.summary
                histCount > 0 -> "$histCount rota(s) salva(s)"
                else -> "Room SQLite & deltas"
            }
            val histBadge = when {
                comp != null -> comp.status.label
                histCount > 0 -> "$histCount logs"
                else -> "Baseline"
            }

            BentoTileRow(
                left = BentoTileData(
                    title = "Monitor & Bufferbloat",
                    subtitle = liveMetric,
                    badgeText = liveBadge,
                    icon = Icons.Rounded.Speed,
                    accent = liveAccent,
                    showLiveDot = state.isLiveChartMonitoring,
                    onClick = { onNavigateTab(VisualizationTab.LIVE_MONITOR) },
                    testTag = "dash_card_live_monitor"
                ),
                right = BentoTileData(
                    title = "Histórico & Baseline",
                    subtitle = histMetric,
                    badgeText = histBadge,
                    icon = Icons.Rounded.History,
                    accent = histAccent,
                    onClick = { onNavigateTab(VisualizationTab.HISTORY_BASELINE) },
                    testTag = "dash_card_history_baseline"
                )
            )
        }

        item {
            val adv = state.advancedDnsReport
            val dnsAccent = when {
                adv == null -> IndigoNode
                adv.dnssecAuthenticated && adv.deviceHasGlobalIpv6 -> EmeraldLive
                adv.dnssecAuthenticated || adv.spfPresent -> CyberCyan
                else -> AmberPacket
            }
            val dnsMetric = when {
                state.isRunningAdvancedDns -> "Consultando DoH..."
                adv != null -> "${adv.records.size} reg. • ${if (adv.dnssecAuthenticated) "DNSSEC" else "Sem DNSSEC"}"
                else -> "DoH, DNSSEC & IPv6"
            }
            val dnsBadge = when {
                state.isRunningAdvancedDns -> "DoH..."
                adv != null -> if (adv.deviceHasGlobalIpv6) "Dual" else "IPv4"
                else -> "IPv6"
            }

            val audit = state.securityAudit
            val secAccent = when {
                audit == null -> CyberCyan
                audit.willBreakAnySystem || audit.riskScore >= 60 -> ElectricCoral
                audit.activeAttackFindings.isNotEmpty() || audit.riskScore >= 25 -> AmberPacket
                else -> EmeraldLive
            }
            val secMetric = when {
                state.isScanningSecurity -> "Auditando portas & TLS..."
                audit == null -> "Portas, TLS, DoH & ARP"
                audit.willBreakAnySystem -> "Risco crítico"
                audit.activeAttackFindings.isNotEmpty() -> "${audit.activeAttackFindings.size} alerta(s)"
                else -> "Perda ${audit.packetLossPercent}%"
            }
            val secBadge = when {
                state.isScanningSecurity -> "Scan..."
                audit == null -> "Auditar"
                else -> "Risco ${audit.riskScore}"
            }

            BentoTileRow(
                left = BentoTileData(
                    title = "DNS & IPv6",
                    subtitle = dnsMetric,
                    badgeText = dnsBadge,
                    icon = Icons.Rounded.VerifiedUser,
                    accent = dnsAccent,
                    onClick = { onNavigateTab(VisualizationTab.DNS_DUAL_STACK) },
                    testTag = "dash_card_dns_dual_stack"
                ),
                right = BentoTileData(
                    title = "Vulnerabilidades",
                    subtitle = secMetric,
                    badgeText = secBadge,
                    icon = Icons.Rounded.Shield,
                    accent = secAccent,
                    showLiveDot = state.isLiveSecurityMonitorEnabled,
                    onClick = { onNavigateTab(VisualizationTab.SECURITY) },
                    testTag = "dash_card_security"
                )
            )
        }

        item {
            val wifi = state.wifiReport
            val wifiMetric = when {
                state.isScanningWifi -> "Escaneando canais..."
                wifi != null -> {
                    val sig = wifi.bestSignalNetwork?.let { "${it.rssiDbm} dBm" } ?: "Wi-Fi"
                    val ch = wifi.bestChannel24?.let { "CH ${it.channel}" } ?: ""
                    "$sig $ch • ${wifi.estimatedPeopleCount} na rede"
                }
                else -> "Sinal, canais & pessoas"
            }
            val wifiBadge = when {
                state.isScanningWifi -> "Scan..."
                wifi != null -> "${wifi.estimatedPeopleCount} rede"
                else -> "Wi-Fi"
            }

            val term = state.terminalState
            val freeMb = term.storageStats.freeStorageMb
            val pkgCount = term.installedPackages.size
            val termMetric = if (freeMb > 0L) {
                "$pkgCount pkgs • $freeMb MB"
            } else {
                "APT & Ponte Termux"
            }

            BentoTileRow(
                left = BentoTileData(
                    title = "Wi-Fi & Canais",
                    subtitle = wifiMetric,
                    badgeText = wifiBadge,
                    icon = Icons.Rounded.Wifi,
                    accent = CyberCyan,
                    onClick = { onNavigateTab(VisualizationTab.WIFI_ANALYZER) },
                    testTag = "dash_card_wifi"
                ),
                right = BentoTileData(
                    title = "Terminal & Termux",
                    subtitle = termMetric,
                    badgeText = if (pkgCount > 0) "$pkgCount pkgs" else "Shell",
                    icon = Icons.Rounded.Terminal,
                    accent = EmeraldLive,
                    onClick = { onNavigateTab(VisualizationTab.TERMINAL) },
                    testTag = "dash_card_terminal"
                )
            )
        }

        item {
            BentoTileRow(
                left = BentoTileData(
                    title = "NetTools Pro",
                    subtitle = "CIDR, WHOIS, MTU & TCP",
                    badgeText = "5 Tools",
                    icon = Icons.Rounded.Tune,
                    accent = IndigoNode,
                    onClick = { onNavigateTab(VisualizationTab.NET_TOOLS) },
                    testTag = "dash_card_net_tools"
                ),
                right = BentoTileData(
                    title = "Relatórios & Tema",
                    subtitle = "PDF, CSV, JSON & Logs",
                    badgeText = if (state.savedReports.isNotEmpty()) "${state.savedReports.size} arq." else "Exportar",
                    icon = Icons.Rounded.VerifiedUser,
                    accent = AmberPacket,
                    onClick = { onNavigateTab(VisualizationTab.REPORTS) },
                    testTag = "dash_card_reports"
                )
            )
        }

        // 5. Visualização & Protocolos
        item {
            SectionCategoryHeader(title = "TOPOLOGIA, MAPAS & PROTOCOLOS")
        }

        item {
            BentoTileRow(
                left = BentoTileData(
                    title = "Topologia 3D",
                    subtitle = if (state.visibleHops.isEmpty()) {
                        "Nós, cabos e pacotes"
                    } else {
                        "${state.visibleHops.size} dispositivos na rota"
                    },
                    badgeText = if (state.visibleHops.isEmpty()) "Lógico" else "${state.visibleHops.size} nós",
                    icon = Icons.Rounded.Hub,
                    accent = CyberCyan,
                    onClick = { onNavigateTab(VisualizationTab.PACKET_TRACER) },
                    testTag = "dash_card_topology"
                ),
                right = BentoTileData(
                    title = "Simulador PDUs",
                    subtitle = if (state.simulationEvents.isEmpty()) {
                        "DNS, TCP, TLS & HTTP"
                    } else {
                        "${state.simulationEvents.size} PDUs capturados"
                    },
                    badgeText = if (state.simulationEvents.isEmpty()) "PDUs" else "${state.simulationEvents.size} ev.",
                    icon = Icons.Rounded.DataObject,
                    accent = AmberPacket,
                    onClick = { onNavigateTab(VisualizationTab.SIMULATION) },
                    testTag = "dash_card_pdus"
                )
            )
        }

        item {
            val originCity = state.telemetry.originGeo?.displayLocation
            val destCity = state.hops.lastOrNull()?.geo?.displayLocation
            BentoTileRow(
                left = BentoTileData(
                    title = "Mapa 2D & Globo",
                    subtitle = if (originCity != null && destCity != null) {
                        "$originCity → $destCity"
                    } else {
                        "Traçado geográfico real"
                    },
                    badgeText = "3D / 2D",
                    icon = Icons.Rounded.Public,
                    accent = EmeraldLive,
                    onClick = { onNavigateTab(VisualizationTab.MAP_GEO) },
                    testTag = "dash_card_map"
                ),
                right = BentoTileData(
                    title = "Camadas OSI",
                    subtitle = "Modelo L1–L7 TX/RX",
                    badgeText = "7 OSI",
                    icon = Icons.Rounded.Layers,
                    accent = CyberCyan,
                    onClick = {
                        onSelectDetailsSubTab(DetailsSubTab.JOURNEY)
                        onNavigateTab(VisualizationTab.DETAILS)
                    },
                    testTag = "dash_card_details"
                )
            )
        }

        item {
            val dns = state.dns
            val t = state.transport
            BentoTileRow(
                left = BentoTileData(
                    title = "DNS (UDP/53)",
                    subtitle = when {
                        dns == null -> "Domínio → IP"
                        dns.isRawIpInput -> dns.primaryIp
                        else -> "${dns.host} → ${dns.primaryIp}"
                    },
                    badgeText = dns?.let { "${it.durationMs} ms" } ?: "UDP/53",
                    icon = Icons.Rounded.Dns,
                    accent = IndigoNode,
                    onClick = { onNavigateWithFilter(VisualizationTab.SIMULATION, ProtocolFilter.DNS) },
                    testTag = "dash_card_dns"
                ),
                right = BentoTileData(
                    title = "TCP / TLS / HTTP",
                    subtitle = if (t == null) {
                        "Handshake & TLS"
                    } else {
                        listOfNotNull(
                            "P.${t.port}",
                            t.tcpHandshakeMs?.let { "${it}ms" },
                            t.tlsVersion
                        ).joinToString(" • ")
                    },
                    badgeText = t?.httpStatusCode?.let { "HTTP $it" } ?: "TCP/TLS",
                    icon = Icons.Rounded.Lock,
                    accent = ElectricCoral,
                    onClick = {
                        val filter = when {
                            t?.httpStatusCode != null -> ProtocolFilter.HTTP
                            t?.isTls == true -> ProtocolFilter.TLS
                            else -> ProtocolFilter.TCP
                        }
                        onNavigateWithFilter(VisualizationTab.SIMULATION, filter)
                    },
                    testTag = "dash_card_transport"
                )
            )
        }

        // 6. Clean Technical Specifications Sheet
        item {
            SectionCategoryHeader(title = "ESPECIFICAÇÕES DO APP & ORIGEM")
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = GlassCardSurface.copy(alpha = 0.72f)),
                border = BorderStroke(0.6.dp, hairline),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("app_specifications_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ModernIconSquircle(
                                icon = Icons.Rounded.Tune,
                                accent = CyberCyan,
                                boxSize = 32.dp,
                                iconSize = 16.dp,
                                cornerRadius = 16.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Hardware, Rede & Motor",
                                style = MaterialTheme.typography.titleMedium,
                                fontSize = 14.5.sp,
                                color = IceWhite
                            )
                        }
                        Text(
                            text = "SDK ${Build.VERSION.SDK_INT}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = EmeraldLive
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = hairline, thickness = 0.6.dp)
                    Spacer(modifier = Modifier.height(8.dp))

                    if (state.telemetry.realDeviceName.isNotBlank()) {
                        TelemetryRow("Dispositivo", state.telemetry.realDeviceName)
                    }
                    if (state.telemetry.deviceIdentifier.isNotBlank()) {
                        TelemetryRow("Identificador", state.telemetry.deviceIdentifier)
                    }
                    TelemetryRow("Interface", state.telemetry.connectionType)
                    TelemetryRow("IP Local", state.telemetry.localIp)
                    if (state.telemetry.publicIp.isNotBlank()) {
                        TelemetryRow("IP Público", state.telemetry.publicIp)
                    }
                    if (state.telemetry.gatewayDeviceName.isNotBlank() || state.telemetry.gatewayIp.isNotBlank()) {
                        val gwSummary = listOfNotNull(
                            state.telemetry.gatewayDeviceName.takeIf { it.isNotBlank() },
                            state.telemetry.gatewayIp.takeIf { it.isNotBlank() },
                            state.telemetry.gatewayMac.takeIf { it.isNotBlank() }
                        ).joinToString(" • ")
                        TelemetryRow("Gateway", gwSummary)
                    }
                    if (state.telemetry.systemDnsIps.isNotEmpty()) {
                        TelemetryRow("DNS Ativo", state.telemetry.systemDnsIps.joinToString(", "))
                    }
                    TelemetryRow("Localização", state.telemetry.locationSourceLabel)

                    Spacer(modifier = Modifier.height(6.dp))
                    HorizontalDivider(color = hairline, thickness = 0.6.dp)
                    Spacer(modifier = Modifier.height(6.dp))

                    TelemetryRow("ABI / Kernel", Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64")
                    TelemetryRow("Persistência", "Room SQLite (Histórico & Baselines)")
                    TelemetryRow("Protocolos", "ICMP, TCP, TLS 1.3, HTTP/2, DoH + IPv6")
                    TelemetryRow("Camadas & Mapas", "OSI L1–L7 TX/RX • Mapa 2D & Globo 3D")
                    TelemetryRow("Shell Linux", "RootFS local + Ponte IPC Termux")
                }
            }
        }
    }
    }
}

private data class BentoTileData(
    val title: String,
    val subtitle: String,
    val badgeText: String,
    val icon: ImageVector,
    val accent: Color,
    val showLiveDot: Boolean = false,
    val onClick: () -> Unit,
    val testTag: String
)

@Composable
private fun SectionCategoryHeader(
    title: String
) {
    Text(
        text = title,
        fontFamily = JetBrainsMonoFamily,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.2.sp,
        color = MutedSteel.copy(alpha = 0.85f),
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    )
}

@Composable
private fun BentoTileRow(
    left: BentoTileData,
    right: BentoTileData
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Max)
    ) {
        BentoDashboardTile(
            data = left,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
        BentoDashboardTile(
            data = right,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        )
    }
}

@Composable
private fun BentoDashboardTile(
    data: BentoTileData,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = GlassCardSurface.copy(alpha = 0.78f)),
        border = BorderStroke(0.6.dp, IceWhite.copy(alpha = 0.08f)),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = data.onClick)
            .testTag(data.testTag)
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                ModernIconSquircle(
                    icon = data.icon,
                    accent = data.accent,
                    boxSize = 36.dp,
                    iconSize = 18.dp,
                    cornerRadius = 18.dp
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (data.showLiveDot) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(data.accent)
                        )
                    }
                    Text(
                        text = data.badgeText,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = data.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column {
                Text(
                    text = data.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = IceWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = data.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSteel,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SimulationDashboard(
    state: TraceSessionState,
    onSelectFilter: (ProtocolFilter) -> Unit,
    onToggleFilterExpanded: () -> Unit,
    onStepBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onStepForward: () -> Unit,
    onCycleSpeed: () -> Unit,
    onSelectEvent: (Int) -> Unit,
    onInspectEvent: (PacketTracerEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("simulation_pdu_dashboard")
    ) {
        ProtocolFilterPanel(
            state = state,
            onSelectFilter = onSelectFilter,
            onToggleExpanded = onToggleFilterExpanded
        )

        val activePdu = state.filteredPduEvents.getOrNull(state.activePduEventIndex)
        if (activePdu != null) {
            val protoColor = pduProtocolColor(activePdu.protocol)
            Surface(
                color = ElevatedSlate,
                border = BorderStroke(0.9.dp, protoColor.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onInspectEvent(activePdu) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "PDU ATIVO • ${activePdu.protocol}",
                            style = MaterialTheme.typography.labelSmall,
                            color = protoColor
                        )
                        Text(
                            text = "${activePdu.sourceName} → ${activePdu.destName}: ${activePdu.info}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = IceWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    ModernStatusPill(text = "Camadas OSI", accent = protoColor)
                }
            }
        }

        PacketTracerEventPanel(
            events = state.filteredPduEvents,
            activeEventIndex = state.activePduEventIndex,
            activeFilter = state.selectedProtocolFilter,
            isPlaying = state.isPlayingPacket,
            playbackSpeed = state.playbackSpeed,
            onStepBack = onStepBack,
            onTogglePlay = onTogglePlay,
            onStepForward = onStepForward,
            onCycleSpeed = onCycleSpeed,
            onSelectEvent = onSelectEvent,
            onInspectEvent = onInspectEvent,
            fillListHeight = true,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun GeoMapDashboard(
    state: TraceSessionState,
    tileManager: MapTileManager,
    onSelectGeoMode: (GeoViewMode) -> Unit,
    onOpenFilterSheet: () -> Unit,
    onHopSelected: (Int) -> Unit,
    onClearFilter: () -> Unit,
    onOpenGoogleMaps: (TraceHop) -> Unit,
    modifier: Modifier = Modifier
) {
    val allVisibleHops = state.visibleHops
    val filteredHops = state.filteredHops
    val protocolBadge = state.transport?.protocolLabel ?: state.dns?.let {
        if (it.isRawIpInput) "IPv4 / ICMP" else "DNS (UDP/53) -> ${it.scheme.uppercase()}"
    } ?: ""

    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("geo_map_dashboard")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .background(MidnightSurface)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Surface(
                color = ElevatedSlate,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(0.9.dp, CardBorderBlue)
            ) {
                Row(modifier = Modifier.padding(3.dp)) {
                    GeoModePill(
                        label = "Mapa 2D",
                        icon = Icons.Rounded.Map,
                        selected = state.geoViewMode == GeoViewMode.MAP_2D,
                        onClick = { onSelectGeoMode(GeoViewMode.MAP_2D) },
                        testTag = "geo_mode_map2d"
                    )
                    GeoModePill(
                        label = "Globo 3D",
                        icon = Icons.Rounded.Public,
                        selected = state.geoViewMode == GeoViewMode.GLOBE_3D,
                        onClick = { onSelectGeoMode(GeoViewMode.GLOBE_3D) },
                        testTag = "geo_mode_globe3d"
                    )
                }
            }

            val filterAccent = protocolFilterAccent(state.selectedProtocolFilter)
            Surface(
                color = if (state.selectedProtocolFilter != ProtocolFilter.ALL) filterAccent.copy(alpha = 0.2f) else ElevatedSlate,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(
                    0.9.dp,
                    if (state.selectedProtocolFilter != ProtocolFilter.ALL) filterAccent else CardBorderBlue
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenFilterSheet)
                    .testTag("geo_open_filter_sheet")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FilterList,
                        contentDescription = "Filtrar pacotes",
                        tint = if (state.selectedProtocolFilter != ProtocolFilter.ALL) filterAccent else CyberCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (state.selectedProtocolFilter == ProtocolFilter.ALL) {
                            "Filtro"
                        } else {
                            state.selectedProtocolFilter.label
                        },
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (state.selectedProtocolFilter != ProtocolFilter.ALL) filterAccent else IceWhite
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (state.geoViewMode == GeoViewMode.MAP_2D) {
                Map2DCanvas(
                    hops = filteredHops,
                    referenceRouteHops = allVisibleHops,
                    activeFilter = state.selectedProtocolFilter,
                    selectedHopIndex = state.selectedHopIndex,
                    trackCameraOnSelection = state.trackCameraOnSelection,
                    packetProgress = state.packetProgress,
                    protocolLabel = protocolBadge,
                    tileManager = tileManager,
                    onHopSelected = onHopSelected,
                    onClearFilter = onClearFilter,
                    onOpenGoogleMaps = onOpenGoogleMaps
                )
            } else {
                Globe3DCanvas(
                    hops = filteredHops,
                    referenceRouteHops = allVisibleHops,
                    activeFilter = state.selectedProtocolFilter,
                    selectedHopIndex = state.selectedHopIndex,
                    trackCameraOnSelection = state.trackCameraOnSelection,
                    packetProgress = state.packetProgress,
                    protocolLabel = protocolBadge,
                    onHopSelected = onHopSelected,
                    onClearFilter = onClearFilter
                )
            }
        }
    }
}

@Composable
private fun GeoModePill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = if (selected) CyberCyan.copy(alpha = 0.22f) else Color.Transparent,
        shape = RoundedCornerShape(9.dp),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) CyberCyan else MutedSteel,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) CyberCyan else MutedSteel
            )
        }
    }
}

@Composable
fun DetailsServicesDashboard(
    state: TraceSessionState,
    onSelectSubTab: (DetailsSubTab) -> Unit,
    onSelectHop: (Int) -> Unit,
    onToggleEstimatedBackbone: (Boolean) -> Unit,
    onOpenGoogleMaps: (TraceHop) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("details_services_dashboard")
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(MidnightSurface)
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            DetailsSubPill(
                label = "Jornada (Fases 1–5)",
                icon = Icons.Rounded.Route,
                selected = state.detailsSubTab == DetailsSubTab.JOURNEY,
                onClick = { onSelectSubTab(DetailsSubTab.JOURNEY) },
                modifier = Modifier.weight(1f),
                testTag = "details_tab_journey"
            )
            DetailsSubPill(
                label = "Camadas OSI (1–7)",
                icon = Icons.Rounded.Layers,
                selected = state.detailsSubTab == DetailsSubTab.CLASSROOM,
                onClick = { onSelectSubTab(DetailsSubTab.CLASSROOM) },
                modifier = Modifier.weight(1f),
                testTag = "details_tab_classroom"
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (state.detailsSubTab == DetailsSubTab.JOURNEY) {
                PacketJourneyView(
                    state = state,
                    onSelectHop = onSelectHop,
                    onToggleEstimatedBackbone = onToggleEstimatedBackbone,
                    onOpenGoogleMaps = onOpenGoogleMaps
                )
            } else {
                ClassroomProtocolsView(state = state)
            }
        }
    }
}

@Composable
private fun DetailsSubPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    Surface(
        color = if (selected) CyberCyan.copy(alpha = 0.18f) else ElevatedSlate,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(0.9.dp, if (selected) CyberCyan else CardBorderBlue),
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) CyberCyan else MutedSteel,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) CyberCyan else MutedSteel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
