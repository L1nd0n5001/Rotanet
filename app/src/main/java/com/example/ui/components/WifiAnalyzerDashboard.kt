package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SignalWifi4Bar
import androidx.compose.material.icons.filled.SignalWifiStatusbar4Bar
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ConnectedWifiSummary
import com.example.model.LanConnectedDevice
import com.example.model.ScannedWifiNetwork
import com.example.model.TraceSessionState
import com.example.model.WifiAnalysisReport
import com.example.model.WifiBand
import com.example.model.WifiChannelScore
import com.example.model.WifiDashboardSubTab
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

@Composable
fun WifiAnalyzerDashboard(
    state: TraceSessionState,
    onRunScan: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSubTab by remember { mutableStateOf(WifiDashboardSubTab.OVERVIEW_CHANNELS) }
    var selectedBand by remember { mutableStateOf(WifiBand.BAND_2_4_GHZ) }

    val report = state.wifiReport

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceNavy)
            .testTag("wifi_analyzer_dashboard")
    ) {
        // 1. Header Bar
        Surface(
            color = MidnightSurface,
            border = BorderStroke(1.dp, CardBorderBlue),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onBackHome,
                        modifier = Modifier.testTag("wifi_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Voltar ao início",
                            tint = CyberCyan
                        )
                    }
                    Column {
                        Text(
                            text = "Análise de Rede Wi-Fi",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                state.isScanningWifi -> "Varrendo sinais, canais e pessoas na rede..."
                                report != null -> report.scanTimestampLabel
                                else -> "Sinal, melhor canal e dispositivos conectados"
                            },
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = if (state.isScanningWifi) AmberPacket else CyberCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onRunScan,
                    enabled = !state.isScanningWifi,
                    modifier = Modifier.testTag("wifi_refresh_button")
                ) {
                    if (state.isScanningWifi) {
                        CircularProgressIndicator(
                            color = CyberCyan,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Atualizar análise Wi-Fi",
                            tint = EmeraldLive
                        )
                    }
                }
            }
        }

        if (state.isScanningWifi && report == null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().padding(24.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = CyberCyan)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Analisando Wi-Fi, canais 2.4/5 GHz e dispositivos na sub-rede...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = IceWhite
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Medindo sinal em dBm e verificando quem está conectado agora.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedSteel
                    )
                }
            }
            return@Column
        }

        val currentReport = report ?: WifiAnalysisReport()

        LazyColumn(
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Permission Prompt when Location is off (required by Android for WifiManager.scanResults)
            if (!currentReport.locationPermissionGranted) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ElevatedSlate),
                        border = BorderStroke(1.dp, AmberPacket.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = AmberPacket,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Permissão necessária para listar redes Wi-Fi próximas",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = IceWhite
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "O Android exige Localização ativa para revelar o nome (SSID) e o canal de cada roteador ao redor.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedSteel
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = onRequestLocationPermission,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberPacket,
                                    contentColor = DeepSpaceNavy
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("wifi_request_location_button")
                            ) {
                                Text("Permitir Localização e Varrer", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // 2. Three Hero KPI Cards: Best Signal | Best Channel | Connected People
            item {
                WifiHeroKpiRow(
                    report = currentReport,
                    selectedBand = selectedBand,
                    onClickSignal = { selectedSubTab = WifiDashboardSubTab.NEARBY_SIGNALS },
                    onClickChannel = { selectedSubTab = WifiDashboardSubTab.OVERVIEW_CHANNELS },
                    onClickPeople = { selectedSubTab = WifiDashboardSubTab.CONNECTED_DEVICES }
                )
            }

            // 3. Sub-tab Pill Bar
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    WifiDashboardSubTab.entries.forEach { tab ->
                        val active = selectedSubTab == tab
                        val label = when (tab) {
                            WifiDashboardSubTab.OVERVIEW_CHANNELS -> "Canais"
                            WifiDashboardSubTab.NEARBY_SIGNALS -> "Sinais (${currentReport.nearbyNetworks.size})"
                            WifiDashboardSubTab.CONNECTED_DEVICES -> "Pessoas (${currentReport.estimatedPeopleCount})"
                        }
                        Surface(
                            color = if (active) CyberCyan.copy(alpha = 0.2f) else MidnightSurface,
                            border = BorderStroke(1.dp, if (active) CyberCyan else CardBorderBlue),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedSubTab = tab }
                                .testTag("wifi_subtab_${tab.name.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                Text(
                                    text = label,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) CyberCyan else MutedSteel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 4. Active Sub-Tab Content
            when (selectedSubTab) {
                WifiDashboardSubTab.OVERVIEW_CHANNELS -> {
                    item {
                        RecommendationInsightCard(currentReport.channelRecommendationText)
                    }

                    currentReport.connectedWifi?.let { conn ->
                        item {
                            ConnectedWifiDetailCard(conn)
                        }
                    }

                    item {
                        ChannelAnalyzerCard(
                            selectedBand = selectedBand,
                            onSelectBand = { selectedBand = it },
                            scores24 = currentReport.channelScores24,
                            scores5 = currentReport.channelScores5,
                            best24 = currentReport.bestChannel24,
                            best5 = currentReport.bestChannel5
                        )
                    }
                }

                WifiDashboardSubTab.NEARBY_SIGNALS -> {
                    if (currentReport.nearbyNetworks.isEmpty()) {
                        item {
                            EmptyWifiStateCard(
                                title = "Nenhuma rede Wi-Fi listada",
                                subtitle = "Ative o Wi-Fi e conceda permissão de localização para listar todas as redes vizinhas e comparar o sinal dBm."
                            )
                        }
                    } else {
                        items(currentReport.nearbyNetworks, key = { "${it.bssid}_${it.frequencyMhz}" }) { net ->
                            NearbyWifiNetworkCard(
                                net = net,
                                isStrongest = currentReport.bestSignalNetwork?.bssid == net.bssid &&
                                    currentReport.bestSignalNetwork.frequencyMhz == net.frequencyMhz
                            )
                        }
                    }
                }

                WifiDashboardSubTab.CONNECTED_DEVICES -> {
                    item {
                        ConnectedPeopleSummaryCard(currentReport)
                    }

                    items(currentReport.lanDevices, key = { it.ip }) { dev ->
                        LanDeviceCard(dev)
                    }
                }
            }
        }
    }
}

@Composable
private fun WifiHeroKpiRow(
    report: WifiAnalysisReport,
    selectedBand: WifiBand,
    onClickSignal: () -> Unit,
    onClickChannel: () -> Unit,
    onClickPeople: () -> Unit
) {
    val bestNet = report.bestSignalNetwork
    val bestCh = if (selectedBand == WifiBand.BAND_5_GHZ) report.bestChannel5 else report.bestChannel24

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        // KPI 1: Best Signal
        HeroKpiCard(
            title = "MELHOR SINAL",
            mainValue = bestNet?.let { "${it.signalPercent}%" } ?: "--",
            subValue = bestNet?.let { "${it.ssid.take(12)} (${it.rssiDbm} dBm)" } ?: "Sem leitura",
            icon = Icons.Default.SignalWifi4Bar,
            accent = EmeraldLive,
            onClick = onClickSignal,
            modifier = Modifier.weight(1f)
        )

        // KPI 2: Best Channel
        HeroKpiCard(
            title = "MELHOR CANAL",
            mainValue = bestCh?.let { "CH ${it.channel}" } ?: "--",
            subValue = bestCh?.let { "${it.band.label} • ${it.directNetworkCount} rede(s)" } ?: "Calculando",
            icon = Icons.Default.NetworkCheck,
            accent = CyberCyan,
            onClick = onClickChannel,
            modifier = Modifier.weight(1f)
        )

        // KPI 3: Connected People / Devices
        HeroKpiCard(
            title = "CONECTADOS",
            mainValue = "${report.estimatedPeopleCount}",
            subValue = if (report.totalActiveDevicesCount > report.estimatedPeopleCount) {
                "pessoas (+ roteador)"
            } else {
                "na sub-rede"
            },
            icon = Icons.Default.Group,
            accent = AmberPacket,
            onClick = onClickPeople,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun HeroKpiCard(
    title: String,
    mainValue: String,
    subValue: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = title,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = mainValue,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = IceWhite,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subValue,
                fontSize = 10.sp,
                color = MutedSteel,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 13.sp
            )
        }
    }
}

@Composable
private fun RecommendationInsightCard(text: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ElevatedSlate),
        border = BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.WifiFind,
                contentDescription = null,
                tint = EmeraldLive,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = IceWhite,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
private fun ConnectedWifiDetailCard(conn: ConnectedWifiSummary) {
    val sigColor = signalColorForRssi(conn.rssiDbm)
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, CardBorderBlue),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Wifi,
                        contentDescription = null,
                        tint = sigColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "SUA CONEXÃO WI-FI ATUAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberCyan
                        )
                        Text(
                            text = conn.ssid,
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    color = sigColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, sigColor),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "${conn.qualityLabel} • ${conn.rssiDbm} dBm",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = sigColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { conn.signalPercent / 100f },
                color = sigColor,
                trackColor = ElevatedSlate,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )

            Spacer(modifier = Modifier.height(10.dp))
            TelemetryRow("Canal / Banda", "Canal ${conn.channel} (${conn.band.label} • ${conn.frequencyMhz} MHz)")
            if (conn.linkSpeedMbps > 0) {
                TelemetryRow("Velocidade Link", "${conn.linkSpeedMbps} Mbps (${conn.wifiStandardLabel})")
            }
            if (conn.bssid.isNotBlank()) {
                TelemetryRow("BSSID (Roteador)", conn.bssid)
            }
            TelemetryRow("IP / Sub-rede", "${conn.localIp} (${conn.subnetCidr})")
            if (conn.gatewayIp.isNotBlank()) {
                TelemetryRow("Gateway Roteador", conn.gatewayIp)
            }
        }
    }
}

@Composable
private fun ChannelAnalyzerCard(
    selectedBand: WifiBand,
    onSelectBand: (WifiBand) -> Unit,
    scores24: List<WifiChannelScore>,
    scores5: List<WifiChannelScore>,
    best24: WifiChannelScore?,
    best5: WifiChannelScore?
) {
    val activeScores = if (selectedBand == WifiBand.BAND_5_GHZ) scores5 else scores24
    val bestScore = if (selectedBand == WifiBand.BAND_5_GHZ) best5 else best24

    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, CardBorderBlue),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CONGESTIONAMENTO DE CANAIS",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberCyan
                    )
                    Text(
                        text = bestScore?.let {
                            "Melhor Canal ${it.band.label}: Canal ${it.channel} (${it.frequencyMhz} MHz)"
                        } ?: "Analisando canais",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = IceWhite
                    )
                }

                // Band Toggle
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    BandPill(
                        label = "2.4G",
                        selected = selectedBand == WifiBand.BAND_2_4_GHZ,
                        onClick = { onSelectBand(WifiBand.BAND_2_4_GHZ) },
                        testTag = "wifi_band_24"
                    )
                    BandPill(
                        label = "5G",
                        selected = selectedBand == WifiBand.BAND_5_GHZ,
                        onClick = { onSelectBand(WifiBand.BAND_5_GHZ) },
                        testTag = "wifi_band_5"
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Spectrum Bar Chart Canvas
            if (activeScores.isNotEmpty()) {
                val maxInterference = activeScores.maxOf { it.interferenceScore }.coerceAtLeast(40)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(124.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(DeepSpaceNavy)
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val count = activeScores.size
                        val slotW = size.width / count.toFloat()
                        val barW = (slotW * 0.62f).coerceAtLeast(6f)

                        activeScores.forEachIndexed { idx, item ->
                            val ratio = if (item.interferenceScore == 0) {
                                0.08f
                            } else {
                                (item.interferenceScore.toFloat() / maxInterference.toFloat()).coerceIn(0.14f, 1f)
                            }
                            val barH = size.height * ratio
                            val left = idx * slotW + (slotW - barW) / 2f
                            val top = size.height - barH

                            val barColor = when {
                                item.isRecommended -> EmeraldLive
                                item.isCurrentChannel -> AmberPacket
                                item.interferenceScore > maxInterference * 0.65f -> ElectricCoral
                                item.directNetworkCount > 0 -> CyberCyan
                                else -> IndigoNode.copy(alpha = 0.45f)
                            }

                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(left, top),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(4f, 4f)
                            )
                        }
                    }
                }

                // Channel Labels underneath bars
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    activeScores.forEach { item ->
                        val chColor = when {
                            item.isRecommended -> EmeraldLive
                            item.isCurrentChannel -> AmberPacket
                            else -> MutedSteel
                        }
                        Text(
                            text = "${item.channel}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.sp,
                            fontWeight = if (item.isRecommended || item.isCurrentChannel) FontWeight.Bold else FontWeight.Normal,
                            color = chColor
                        )
                    }
                }

                // Legend Row
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    LegendDot("Melhor Canal", EmeraldLive)
                    LegendDot("Seu Canal", AmberPacket)
                    LegendDot("Congestionado", ElectricCoral)
                }

                // Top 3 Cleanest Channels Breakdown
                Spacer(modifier = Modifier.height(10.dp))
                val top3 = activeScores.sortedWith(
                    compareBy<WifiChannelScore> { it.interferenceScore }.thenByDescending { it.isRecommended }
                ).take(3)
                top3.forEachIndexed { idx, ch ->
                    val badge = when {
                        ch.isRecommended -> "RECOMENDADO"
                        ch.isCurrentChannel -> "SEU CANAL"
                        else -> "#${idx + 1} LIVRE"
                    }
                    val color = if (ch.isRecommended) EmeraldLive else if (ch.isCurrentChannel) AmberPacket else CyberCyan
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                    ) {
                        Text(
                            text = "Canal ${ch.channel} (${ch.frequencyMhz} MHz) • ${ch.directNetworkCount} rede(s) direta(s)",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = IceWhite,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            color = color.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = badge,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = color,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BandPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = if (selected) CyberCyan.copy(alpha = 0.2f) else ElevatedSlate,
        border = BorderStroke(1.dp, if (selected) CyberCyan else CardBorderBlue),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
            Text(
                text = label,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (selected) CyberCyan else MutedSteel
            )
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
        Text(text = label, fontSize = 10.sp, color = MutedSteel)
    }
}

@Composable
private fun NearbyWifiNetworkCard(
    net: ScannedWifiNetwork,
    isStrongest: Boolean
) {
    val sigColor = signalColorForRssi(net.rssiDbm)
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(
            width = if (isStrongest || net.isConnected) 1.5.dp else 1.dp,
            color = when {
                isStrongest -> EmeraldLive
                net.isConnected -> CyberCyan
                else -> CardBorderBlue
            }
        ),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.SignalWifiStatusbar4Bar,
                        contentDescription = null,
                        tint = sigColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = net.ssid,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = IceWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOfNotNull(
                                net.bssid.takeIf { it.isNotBlank() },
                                net.vendor.takeIf { it.isNotBlank() }
                            ).joinToString(" • "),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = MutedSteel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${net.rssiDbm} dBm (${net.signalPercent}%)",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = sigColor
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (isStrongest) {
                            SmallTagBadge("MELHOR SINAL", EmeraldLive)
                        }
                        if (net.isConnected) {
                            SmallTagBadge("CONECTADO", CyberCyan)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { net.signalPercent / 100f },
                color = sigColor,
                trackColor = ElevatedSlate,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
            )

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Canal ${net.channel} (${net.band.label} • ${net.channelWidthMhz} MHz) • ${net.security} • ${net.qualityLabel}",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                color = MutedSteel
            )
        }
    }
}

@Composable
private fun ConnectedPeopleSummaryCard(report: WifiAnalysisReport) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ElevatedSlate),
        border = BorderStroke(1.dp, AmberPacket.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            Surface(
                color = AmberPacket.copy(alpha = 0.16f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Group,
                        contentDescription = null,
                        tint = AmberPacket,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "${report.estimatedPeopleCount} pessoa(s) / dispositivo(s) na rede",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = IceWhite
                )
                Text(
                    text = "${report.totalActiveDevicesCount} nó(s) ativo(s) contando o roteador • ${report.discoveryNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSteel,
                    lineHeight = 15.sp
                )
            }
        }
    }
}

@Composable
private fun LanDeviceCard(dev: LanConnectedDevice) {
    val accent = when {
        dev.isThisDevice -> EmeraldLive
        dev.isGateway -> CyberCyan
        else -> AmberPacket
    }
    val icon = when {
        dev.isGateway -> Icons.Default.Router
        dev.deviceRoleGuess.contains("TV", true) -> Icons.Default.Tv
        dev.deviceRoleGuess.contains("Celular", true) || dev.isThisDevice -> Icons.Default.PhoneAndroid
        else -> Icons.Default.Devices
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            Surface(
                color = accent.copy(alpha = 0.14f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dev.hostname.ifBlank { dev.deviceRoleGuess },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = IceWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOfNotNull(
                        dev.ip,
                        dev.mac.takeIf { it.isNotBlank() },
                        dev.vendor.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = CyberCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${dev.deviceRoleGuess} • ${dev.discoverySource}",
                    fontSize = 10.sp,
                    color = MutedSteel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (dev.latencyMs != null) {
                SmallTagBadge("${dev.latencyMs} ms", accent)
            }
        }
    }
}

@Composable
private fun EmptyWifiStateCard(title: String, subtitle: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MidnightSurface),
        border = BorderStroke(1.dp, CardBorderBlue),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = IceWhite)
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MutedSteel)
        }
    }
}

@Composable
private fun SmallTagBadge(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = text,
            fontFamily = JetBrainsMonoFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = color,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

private fun signalColorForRssi(rssi: Int): Color = when {
    rssi >= -55 -> EmeraldLive
    rssi >= -67 -> CyberCyan
    rssi >= -78 -> AmberPacket
    else -> ElectricCoral
}
