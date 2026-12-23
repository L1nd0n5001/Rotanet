package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.GeoViewMode
import com.example.model.ProtocolFilter
import com.example.model.TraceHop
import com.example.model.TraceSessionState
import com.example.model.VisualizationTab
import com.example.ui.components.DetailsServicesDashboard
import com.example.ui.components.DeviceProfileDashboard
import com.example.ui.components.DnsDualStackDashboard
import com.example.ui.components.GeoMapDashboard
import com.example.ui.components.HistoryBaselineDashboard
import com.example.ui.components.HomeTraceDashboard
import com.example.ui.components.HopDetailPanel
import com.example.ui.components.LinuxTerminalDashboard
import com.example.ui.components.LiveMonitorBufferbloatDashboard
import com.example.ui.components.NetToolsDashboard
import com.example.ui.components.PacketTracerCanvas
import com.example.ui.components.PacketTracerEventPanel
import com.example.ui.components.PduInspectorDialog
import com.example.ui.components.ProtocolFilterPanel
import com.example.ui.components.ReportsAndSettingsDashboard
import com.example.ui.components.SecurityVulnerabilityDashboard
import com.example.ui.components.SimulationDashboard
import com.example.ui.components.WifiAnalyzerDashboard
import com.example.ui.components.pduProtocolColor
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
import com.example.ui.theme.SubtleDivider
import com.example.viewmodel.TraceViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: TraceViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showFilterSheet by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onLocationPermissionResult(granted)
    }

    fun requestLocationPermission() {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        )
    }

    fun openHopInGoogleMaps(hop: TraceHop) {
        val geo = hop.geo ?: return
        val label = Uri.encode("${hop.roleLabel} (${hop.ip})")
        val geoUri = Uri.parse("geo:${geo.latitude},${geo.longitude}?q=${geo.latitude},${geo.longitude}($label)")
        val intent = Intent(Intent.ACTION_VIEW, geoUri)
        val webUri = Uri.parse("https://maps.google.com/?q=${geo.latitude},${geo.longitude}")
        runCatching {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
            } else {
                context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
            }
        }
    }

    // Return to Home Dashboard on system Back when browsing secondary dashboards
    BackHandler(enabled = state.activeTab != VisualizationTab.HOME) {
        if (state.selectedHopIndex != null) {
            viewModel.selectHop(null)
        } else {
            viewModel.selectTab(VisualizationTab.HOME)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepSpaceNavy)
    ) {
        val isWideLayout = maxWidth >= 700.dp

        Scaffold(
            containerColor = DeepSpaceNavy,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!isWideLayout) {
                    BottomNavBar(
                        activeTab = state.activeTab,
                        onSelectTab = viewModel::selectTab
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWideLayout) {
                    SideNavRail(
                        activeTab = state.activeTab,
                        onSelectTab = viewModel::selectTab
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .statusBarsPadding()
                ) {
                    // Slim Status Strip on secondary dashboards (zero clutter on Galaxy J6)
                    if (state.activeTab != VisualizationTab.HOME &&
                        state.activeTab != VisualizationTab.DEVICE_PROFILE &&
                        state.activeTab != VisualizationTab.SECURITY &&
                        state.activeTab != VisualizationTab.TERMINAL &&
                        state.activeTab != VisualizationTab.WIFI_ANALYZER &&
                        state.activeTab != VisualizationTab.HISTORY_BASELINE &&
                        state.activeTab != VisualizationTab.LIVE_MONITOR &&
                        state.activeTab != VisualizationTab.DNS_DUAL_STACK &&
                        state.activeTab != VisualizationTab.NET_TOOLS &&
                        state.activeTab != VisualizationTab.REPORTS
                    ) {
                        CompactActiveTargetBar(
                            state = state,
                            onEditProfile = { viewModel.selectTab(VisualizationTab.DEVICE_PROFILE) },
                            onOpenSecurity = { viewModel.selectTab(VisualizationTab.SECURITY) },
                            onOpenTerminal = { viewModel.selectTab(VisualizationTab.TERMINAL) },
                            onEditTarget = { viewModel.selectTab(VisualizationTab.HOME) },
                            onStopTrace = viewModel::stopTrace
                        )
                    }

                    // Active Dedicated Service Dashboard
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        when (state.activeTab) {
                            VisualizationTab.HOME -> {
                                HomeTraceDashboard(
                                    state = state,
                                    presets = viewModel.presets,
                                    onInputChange = viewModel::updateTargetInput,
                                    onTrace = { viewModel.startTrace() },
                                    onStop = viewModel::stopTrace,
                                    onPresetClick = viewModel::selectPresetAndTrace,
                                    onRequestPermission = { requestLocationPermission() },
                                    onDismissPermissionBanner = viewModel::dismissPermissionBanner,
                                    onNavigateTab = viewModel::selectTab,
                                    onNavigateWithFilter = { tab, filter ->
                                        viewModel.selectProtocolFilter(filter)
                                        viewModel.selectTab(tab)
                                    },
                                    onSelectDetailsSubTab = viewModel::selectDetailsSubTab
                                )
                            }

                            VisualizationTab.PACKET_TRACER -> {
                                if (isWideLayout) {
                                    Row(modifier = Modifier.fillMaxSize()) {
                                        Box(modifier = Modifier.weight(0.62f).fillMaxHeight()) {
                                            PacketTracerCanvas(
                                                visibleHops = state.visibleHops,
                                                filteredHops = state.filteredHops,
                                                dns = state.dns,
                                                activeFilter = state.selectedProtocolFilter,
                                                selectedHopIndex = state.selectedHopIndex,
                                                isSimulationMode = state.isSimulationMode,
                                                pduEvents = state.filteredPduEvents,
                                                activePduEventIndex = state.activePduEventIndex,
                                                packetProgress = state.packetProgress,
                                                deviceDisplayName = state.deviceDisplayName,
                                                devicePresentation = state.devicePresentation,
                                                destinationServiceName = state.effectiveDestinationServiceName,
                                                gatewayIp = state.telemetry.gatewayIp,
                                                wifiSsid = state.telemetry.wifiSsid,
                                                onHopSelected = viewModel::selectHop,
                                                onToggleSimulationMode = viewModel::toggleSimulationMode,
                                                onOpenFilterSheet = { showFilterSheet = true },
                                                onInspectPdu = viewModel::inspectPduEvent,
                                                onStartDemoTrace = { viewModel.startTrace("https://google.com") }
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(0.38f)
                                                .fillMaxHeight()
                                                .border(1.dp, CardBorderBlue)
                                        ) {
                                            PacketTracerEventPanel(
                                                events = state.filteredPduEvents,
                                                activeEventIndex = state.activePduEventIndex,
                                                activeFilter = state.selectedProtocolFilter,
                                                isPlaying = state.isPlayingPacket,
                                                playbackSpeed = state.playbackSpeed,
                                                onStepBack = viewModel::stepBackPdu,
                                                onTogglePlay = viewModel::togglePacketPlayback,
                                                onStepForward = viewModel::stepForwardPdu,
                                                onCycleSpeed = viewModel::cyclePlaybackSpeed,
                                                onSelectEvent = { idx -> viewModel.selectPduEvent(idx) },
                                                onInspectEvent = viewModel::inspectPduEvent,
                                                fillListHeight = true,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                } else {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                            PacketTracerCanvas(
                                                visibleHops = state.visibleHops,
                                                filteredHops = state.filteredHops,
                                                dns = state.dns,
                                                activeFilter = state.selectedProtocolFilter,
                                                selectedHopIndex = state.selectedHopIndex,
                                                isSimulationMode = state.isSimulationMode,
                                                pduEvents = state.filteredPduEvents,
                                                activePduEventIndex = state.activePduEventIndex,
                                                packetProgress = state.packetProgress,
                                                deviceDisplayName = state.deviceDisplayName,
                                                devicePresentation = state.devicePresentation,
                                                destinationServiceName = state.effectiveDestinationServiceName,
                                                gatewayIp = state.telemetry.gatewayIp,
                                                wifiSsid = state.telemetry.wifiSsid,
                                                onHopSelected = viewModel::selectHop,
                                                onToggleSimulationMode = viewModel::toggleSimulationMode,
                                                onOpenFilterSheet = { showFilterSheet = true },
                                                onInspectPdu = viewModel::inspectPduEvent,
                                                onStartDemoTrace = { viewModel.startTrace("https://google.com") }
                                            )
                                        }

                                        if (state.isSimulationMode && state.filteredPduEvents.isNotEmpty()) {
                                            CompactSimulationControlsStrip(
                                                state = state,
                                                onStepBack = viewModel::stepBackPdu,
                                                onTogglePlay = viewModel::togglePacketPlayback,
                                                onStepForward = viewModel::stepForwardPdu,
                                                onOpenPduDashboard = { viewModel.selectTab(VisualizationTab.SIMULATION) }
                                            )
                                        }
                                    }
                                }
                            }

                            VisualizationTab.SIMULATION -> {
                                SimulationDashboard(
                                    state = state,
                                    onSelectFilter = viewModel::selectProtocolFilter,
                                    onToggleFilterExpanded = viewModel::toggleFilterPanel,
                                    onStepBack = viewModel::stepBackPdu,
                                    onTogglePlay = viewModel::togglePacketPlayback,
                                    onStepForward = viewModel::stepForwardPdu,
                                    onCycleSpeed = viewModel::cyclePlaybackSpeed,
                                    onSelectEvent = { idx -> viewModel.selectPduEvent(idx) },
                                    onInspectEvent = viewModel::inspectPduEvent
                                )
                            }

                            VisualizationTab.MAP_GEO -> {
                                GeoMapDashboard(
                                    state = state,
                                    tileManager = viewModel.tileManager,
                                    onSelectGeoMode = viewModel::selectGeoViewMode,
                                    onOpenFilterSheet = { showFilterSheet = true },
                                    onHopSelected = viewModel::selectHop,
                                    onClearFilter = { viewModel.selectProtocolFilter(ProtocolFilter.ALL) },
                                    onOpenGoogleMaps = ::openHopInGoogleMaps
                                )
                            }

                            VisualizationTab.DETAILS -> {
                                DetailsServicesDashboard(
                                    state = state,
                                    onSelectSubTab = viewModel::selectDetailsSubTab,
                                    onSelectHop = { idx ->
                                        viewModel.selectHop(idx)
                                        viewModel.selectGeoViewMode(GeoViewMode.MAP_2D)
                                        viewModel.selectTab(VisualizationTab.MAP_GEO)
                                    },
                                    onToggleEstimatedBackbone = viewModel::toggleEstimatedBackbone,
                                    onOpenGoogleMaps = ::openHopInGoogleMaps
                                )
                            }

                            VisualizationTab.DEVICE_PROFILE -> {
                                DeviceProfileDashboard(
                                    state = state,
                                    onDeviceNameChange = viewModel::updateDeviceDisplayName,
                                    onPresentationChange = viewModel::updateDevicePresentation,
                                    onCustomServiceNameChange = viewModel::updateCustomDestinationServiceName,
                                    onToggleAutoDetectService = viewModel::toggleAutoDetectServiceName,
                                    onApplyAndOpenTopology = { viewModel.selectTab(VisualizationTab.PACKET_TRACER) },
                                    onBackHome = { viewModel.selectTab(VisualizationTab.HOME) },
                                    onResetToRealName = viewModel::resetToRealDeviceName
                                )
                            }

                            VisualizationTab.SECURITY -> {
                                SecurityVulnerabilityDashboard(
                                    state = state,
                                    onRunScan = viewModel::runSecurityScan,
                                    onToggleLiveMonitor = viewModel::toggleLiveSecurityMonitor,
                                    onBackHome = { viewModel.selectTab(VisualizationTab.HOME) },
                                    onLocateHopInTopology = { hopIdx ->
                                        viewModel.selectProtocolFilter(ProtocolFilter.ALL)
                                        viewModel.selectTab(VisualizationTab.PACKET_TRACER)
                                        viewModel.selectHop(hopIdx)
                                    },
                                    onToggleMasterAlerts = viewModel::toggleNetworkAlertsEnabled,
                                    onToggleNewDevices = viewModel::toggleNotifyNewDevices,
                                    onToggleRouterAccess = viewModel::toggleNotifyUnauthorizedRouter,
                                    onToggleCyberAttacks = viewModel::toggleNotifyCyberAttacks,
                                    onRunIntrusionScan = viewModel::runIntrusionScan,
                                    onSendTestNotification = viewModel::sendTestSecurityNotification,
                                    onToggleTrustDevice = viewModel::toggleTrustLanDevice,
                                    onResetGatewayBaseline = viewModel::resetGatewayBaseline
                                )
                            }

                            VisualizationTab.TERMINAL -> {
                                LinuxTerminalDashboard(
                                    terminalState = state.terminalState,
                                    activeTargetInput = state.targetInput,
                                    onInputChange = viewModel::updateTerminalInput,
                                    onRunCommand = viewModel::runTerminalCommand,
                                    onCancelCommand = viewModel::cancelTerminalCommand,
                                    onClearTerminal = viewModel::clearTerminal,
                                    onToggleAptManager = viewModel::toggleAptManagerSheet,
                                    onUpdateAptIndex = viewModel::updateAptIndex,
                                    onInstallPackage = viewModel::installAptPackage,
                                    onRemovePackage = viewModel::removeAptPackage,
                                    onToggleTermuxBridge = viewModel::toggleTermuxBridgeSheet,
                                    onToggleAutoSyncWithApp = viewModel::toggleAutoSyncWithApp,
                                    onToggleMirrorToExternalTermux = viewModel::toggleMirrorToExternalTermux,
                                    onToggleTermuxForegroundMode = viewModel::toggleTermuxForegroundMode,
                                    onRefreshTermuxCompatibility = viewModel::refreshTermuxCompatibility,
                                    onTermuxPermissionResult = viewModel::onTermuxPermissionResult,
                                    onTestTermuxIpc = viewModel::testTermuxIpcConnection,
                                    onSendCommandToTermuxAndApp = viewModel::sendCommandToTermuxAndApp,
                                    onInstallTermuxHook = viewModel::installTermuxHookBridge,
                                    onImportFromTermuxText = viewModel::importFromTermuxText,
                                    onOpenDashboard = { tab ->
                                        viewModel.toggleTermuxBridgeSheet(false)
                                        viewModel.selectTab(tab)
                                    },
                                    onBackHome = { viewModel.selectTab(VisualizationTab.HOME) }
                                )
                            }

                            VisualizationTab.WIFI_ANALYZER -> {
                                WifiAnalyzerDashboard(
                                    state = state,
                                    onRunScan = viewModel::runWifiAnalysis,
                                    onRequestLocationPermission = { requestLocationPermission() },
                                    onBackHome = { viewModel.selectTab(VisualizationTab.HOME) }
                                )
                            }

                            VisualizationTab.HISTORY_BASELINE -> {
                                HistoryBaselineDashboard(
                                    state = state,
                                    onPinBaseline = viewModel::pinHistoryAsBaseline,
                                    onRerunHistory = viewModel::rerunFromHistory,
                                    onDeleteHistory = viewModel::deleteHistoryEntry,
                                    onClearAll = viewModel::clearAllTraceHistory,
                                    onBackHome = { viewModel.selectTab(VisualizationTab.HOME) }
                                )
                            }

                            VisualizationTab.LIVE_MONITOR -> {
                                LiveMonitorBufferbloatDashboard(
                                    state = state,
                                    onToggleLiveMonitor = viewModel::toggleLiveChartMonitor,
                                    onClearSamples = viewModel::clearLiveChartSamples,
                                    onRunBufferbloat = viewModel::runBufferbloatTest,
                                    onBackHome = { viewModel.selectTab(VisualizationTab.HOME) }
                                )
                            }

                            VisualizationTab.DNS_DUAL_STACK -> {
                                DnsDualStackDashboard(
                                    state = state,
                                    onRunAudit = { viewModel.runAdvancedDnsAudit() },
                                    onBackHome = { viewModel.selectTab(VisualizationTab.HOME) }
                                )
                            }

                            VisualizationTab.NET_TOOLS -> {
                                NetToolsDashboard(
                                    netTools = state.netToolsState,
                                    defaultTarget = state.targetInput,
                                    onSelectSection = viewModel::selectNetToolSection,
                                    onSubnetInputChange = viewModel::updateSubnetInput,
                                    onIpv6InputChange = viewModel::updateIpv6Input,
                                    onCalculateSubnet = viewModel::calculateSubnetAndIpv6,
                                    onWhoisQueryChange = viewModel::updateWhoisQuery,
                                    onRunWhois = viewModel::runWhoisLookup,
                                    onMtuTargetChange = viewModel::updateMtuTarget,
                                    onRunMtu = viewModel::runMtuTest,
                                    onTcpTargetChange = viewModel::updateTcpTarget,
                                    onTcpPortsChange = viewModel::updateTcpPorts,
                                    onRunTcp = viewModel::runTcpDiagnostics,
                                    onRefreshDhcp = viewModel::refreshDhcpDiagnostics,
                                    onBackHome = { viewModel.selectTab(VisualizationTab.HOME) }
                                )
                            }

                            VisualizationTab.REPORTS -> {
                                ReportsAndSettingsDashboard(
                                    state = state,
                                    onExportReport = viewModel::exportReport,
                                    onShareSavedReport = viewModel::shareSavedReport,
                                    onDeleteSavedReport = viewModel::deleteSavedReport,
                                    onClearSecurityOccurrences = viewModel::clearSecurityOccurrences,
                                    onChangeThemeMode = viewModel::changeThemeMode,
                                    onToggleExternalConsent = viewModel::toggleExternalLookupsConsent,
                                    onToggleIncludeLogs = viewModel::toggleIncludeLogsInReports,
                                    onClearLogs = viewModel::clearDiagnosticLogs,
                                    onBackHome = { viewModel.selectTab(VisualizationTab.HOME) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Clean ModalBottomSheet for Hop Details (prevents overlapping cramped screens!)
        val selectedIdx = state.selectedHopIndex
        val selectedHop = selectedIdx?.let { state.filteredHops.getOrNull(it) }
        val shouldShowHopSheet = selectedHop != null && (
            state.activeTab == VisualizationTab.PACKET_TRACER ||
                state.activeTab == VisualizationTab.MAP_GEO
            )
        if (shouldShowHopSheet && selectedHop != null && selectedIdx != null) {
            ModalBottomSheet(
                onDismissRequest = { viewModel.selectHop(null) },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MidnightSurface,
                contentColor = IceWhite
            ) {
                HopDetailPanel(
                    hop = selectedHop,
                    hopIndex = selectedIdx,
                    totalHops = state.filteredHops.size,
                    dns = state.dns,
                    transport = state.transport,
                    trackCameraOnSelection = state.trackCameraOnSelection,
                    onToggleCameraTracking = viewModel::toggleCameraTracking,
                    onPingHop = { viewModel.pingHop(selectedIdx) },
                    onPrevHop = {
                        if (selectedIdx > 0) viewModel.selectHop(selectedIdx - 1)
                    },
                    onNextHop = {
                        if (selectedIdx < state.filteredHops.lastIndex) viewModel.selectHop(selectedIdx + 1)
                    },
                    onOpenGoogleMaps = { openHopInGoogleMaps(selectedHop) },
                    onDismiss = { viewModel.selectHop(null) },
                    showCameraTracking = state.activeTab == VisualizationTab.MAP_GEO,
                    onInspectPdu = {
                        viewModel.selectHop(null)
                        viewModel.inspectActiveOrHopPdu(selectedIdx)
                    },
                    gatewayIp = state.telemetry.gatewayIp,
                    wifiSsid = state.telemetry.wifiSsid,
                    deviceDisplayName = state.deviceDisplayName,
                    destinationServiceName = state.effectiveDestinationServiceName,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        // Clean ModalBottomSheet for Protocol Filter on Topology & Geo Map
        if (showFilterSheet) {
            ModalBottomSheet(
                onDismissRequest = { showFilterSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MidnightSurface,
                contentColor = IceWhite
            ) {
                Column(modifier = Modifier.padding(bottom = 18.dp)) {
                    ProtocolFilterPanel(
                        state = state.copy(isFilterPanelExpanded = true),
                        onSelectFilter = { filter ->
                            viewModel.selectProtocolFilter(filter)
                            showFilterSheet = false
                        },
                        onToggleExpanded = {}
                    )
                }
            }
        }

        // Cisco Packet Tracer PDU / OSI Inspector Modal
        state.inspectedPduEvent?.let { inspectedEvent ->
            PduInspectorDialog(
                event = inspectedEvent,
                onDismiss = { viewModel.inspectPduEvent(null) }
            )
        }
    }
}

@Composable
private fun CompactActiveTargetBar(
    state: TraceSessionState,
    onEditProfile: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenTerminal: () -> Unit,
    onEditTarget: () -> Unit,
    onStopTrace: () -> Unit
) {
    val originDevice = state.deviceDisplayName.ifBlank { "Dispositivo" }
    val destService = state.effectiveDestinationServiceName
    val hostIpSummary = state.dns?.let { "${it.host} (${it.primaryIp})" } ?: state.targetInput

    Surface(
        color = MidnightSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onEditProfile)
                        .padding(vertical = 4.dp)
                        .testTag("compact_bar_edit_profile")
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (state.isTracing) AmberPacket else EmeraldLive)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "$originDevice → $destService",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = IceWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (state.isTracing) {
                                "${state.phase.label} • $hostIpSummary"
                            } else if (state.visibleHops.isNotEmpty()) {
                                "$hostIpSummary • ${state.visibleHops.size} saltos • ${state.filteredPduEvents.size} PDUs"
                            } else {
                                "$hostIpSummary • Toque para editar perfil"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.isTracing) CyberCyan else MutedSteel,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                val audit = state.securityAudit
                val shieldColor = when {
                    audit == null -> CyberCyan
                    audit.willBreakAnySystem || audit.riskScore >= 60 -> ElectricCoral
                    audit.activeAttackFindings.isNotEmpty() || audit.riskScore >= 25 -> AmberPacket
                    else -> EmeraldLive
                }
                Surface(
                    color = shieldColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.85.dp, shieldColor.copy(alpha = 0.50f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenSecurity)
                        .testTag("compact_bar_security")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "Abrir painel de vulnerabilidades",
                            tint = shieldColor,
                            modifier = Modifier.size(15.dp)
                        )
                        if (audit != null && (audit.willBreakAnySystem || audit.activeAttackFindings.isNotEmpty())) {
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "${audit.findings.size}",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = shieldColor
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                Surface(
                    color = EmeraldLive.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.85.dp, EmeraldLive.copy(alpha = 0.50f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenTerminal)
                        .testTag("compact_bar_terminal")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = "Abrir Terminal Linux",
                            tint = EmeraldLive,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                if (state.isTracing) {
                    Surface(
                        color = ElectricCoral.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.85.dp, ElectricCoral),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onStopTrace)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Parar",
                                tint = ElectricCoral,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Parar", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ElectricCoral)
                        }
                    }
                } else {
                    Surface(
                        color = ElevatedSlate,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.85.dp, CardBorderBlue),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onEditTarget)
                            .testTag("compact_bar_change_target")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Alterar alvo",
                                tint = CyberCyan,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Alvo", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CyberCyan)
                        }
                    }
                }
            }

            if (state.isTracing) {
                LinearProgressIndicator(
                    progress = { (state.phase.stepIndex / 5f).coerceIn(0.15f, 1f) },
                    color = CyberCyan,
                    trackColor = ElevatedSlate,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                )
            }
            HorizontalDivider(color = SubtleDivider, thickness = 0.8.dp)
        }
    }
}

@Composable
private fun CompactSimulationControlsStrip(
    state: TraceSessionState,
    onStepBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onStepForward: () -> Unit,
    onOpenPduDashboard: () -> Unit
) {
    val activeEvent = state.filteredPduEvents.getOrNull(state.activePduEventIndex)
    val protoColor = activeEvent?.let { pduProtocolColor(it.protocol) } ?: CyberCyan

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
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onStepBack) {
                    Icon(
                        Icons.Rounded.SkipPrevious,
                        contentDescription = "Voltar PDU",
                        tint = IceWhite,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onTogglePlay) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(CyberCyan.copy(alpha = 0.18f))
                    ) {
                        Icon(
                            imageVector = if (state.isPlayingPacket) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlayingPacket) "Pausar simulação" else "Reproduzir simulação",
                            tint = CyberCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                IconButton(onClick = onStepForward) {
                    Icon(
                        Icons.Rounded.SkipNext,
                        contentDescription = "Avançar PDU",
                        tint = AmberPacket,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(
                    text = activeEvent?.let { "${it.protocol} • ${it.sourceName} → ${it.destName}" } ?: "Simulação",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = protoColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = activeEvent?.info.orEmpty(),
                    fontSize = 10.sp,
                    color = MutedSteel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                color = ElevatedSlate,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(0.85.dp, CardBorderBlue),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenPduDashboard)
                    .testTag("open_pdu_list_shortcut")
            ) {
                Text(
                    text = "${state.activePduEventIndex + 1}/${state.filteredPduEvents.size}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = CyberCyan,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun BottomNavBar(
    activeTab: VisualizationTab,
    onSelectTab: (VisualizationTab) -> Unit
) {
    Column {
        HorizontalDivider(color = IceWhite.copy(alpha = 0.07f), thickness = 0.6.dp)
        NavigationBar(
            containerColor = DeepSpaceNavy.copy(alpha = 0.96f),
            contentColor = IceWhite,
            tonalElevation = 0.dp,
            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            val items = listOf(
                Triple(VisualizationTab.HOME, "Rastrear", Pair(Icons.Rounded.Search, Icons.Outlined.Search)),
                Triple(VisualizationTab.PACKET_TRACER, "Topologia", Pair(Icons.Rounded.Hub, Icons.Outlined.Hub)),
                Triple(VisualizationTab.SIMULATION, "PDUs", Pair(Icons.Rounded.ViewAgenda, Icons.Outlined.ViewAgenda)),
                Triple(VisualizationTab.MAP_GEO, "Mapa", Pair(Icons.Rounded.Explore, Icons.Outlined.Explore)),
                Triple(VisualizationTab.DETAILS, "Serviços", Pair(Icons.Rounded.Layers, Icons.Outlined.Layers))
            )
            items.forEach { (tab, label, icons) ->
                val selected = activeTab == tab || (
                    tab == VisualizationTab.HOME &&
                        (activeTab == VisualizationTab.DEVICE_PROFILE ||
                            activeTab == VisualizationTab.SECURITY ||
                            activeTab == VisualizationTab.TERMINAL ||
                            activeTab == VisualizationTab.WIFI_ANALYZER ||
                            activeTab == VisualizationTab.HISTORY_BASELINE ||
                            activeTab == VisualizationTab.LIVE_MONITOR ||
                            activeTab == VisualizationTab.DNS_DUAL_STACK ||
                            activeTab == VisualizationTab.NET_TOOLS ||
                            activeTab == VisualizationTab.REPORTS)
                    )
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectTab(tab) },
                    icon = {
                        Icon(
                            imageVector = if (selected) icons.first else icons.second,
                            contentDescription = label
                        )
                    },
                    label = {
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = CyberCyan,
                        selectedTextColor = CyberCyan,
                        indicatorColor = CyberCyan.copy(alpha = 0.14f),
                        unselectedIconColor = MutedSteel,
                        unselectedTextColor = MutedSteel
                    ),
                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
private fun SideNavRail(
    activeTab: VisualizationTab,
    onSelectTab: (VisualizationTab) -> Unit
) {
    Surface(
        color = MidnightSurface,
        border = BorderStroke(1.dp, CardBorderBlue),
        modifier = Modifier
            .width(184.dp)
            .fillMaxHeight()
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                com.example.ui.components.RotaNetBrandEmblem(size = 28.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Rotanet",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = IceWhite
                    )
                    Text(
                        text = "NOC & REDES",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.sp,
                        color = CyberCyan
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = SubtleDivider)
            Spacer(modifier = Modifier.height(10.dp))

            val navItems = listOf(
                Triple(VisualizationTab.HOME, "NOC Overview", Icons.Rounded.Search),
                Triple(VisualizationTab.PACKET_TRACER, "Topologia", Icons.Rounded.Hub),
                Triple(VisualizationTab.SIMULATION, "PDUs", Icons.Rounded.ViewAgenda),
                Triple(VisualizationTab.MAP_GEO, "Mapa & Globo", Icons.Rounded.Explore),
                Triple(VisualizationTab.DETAILS, "Serviços / OSI", Icons.Rounded.Layers),
                Triple(VisualizationTab.SECURITY, "Segurança", Icons.Rounded.Shield),
                Triple(VisualizationTab.TERMINAL, "Terminal Linux", Icons.Rounded.Terminal),
                Triple(VisualizationTab.NET_TOOLS, "NetTools Pro", Icons.Outlined.Search),
                Triple(VisualizationTab.REPORTS, "Relatórios", Icons.Outlined.Layers)
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                navItems.forEach { (tab, label, icon) ->
                    val selected = activeTab == tab
                    Surface(
                        color = if (selected) CyberCyan.copy(alpha = 0.16f) else androidx.compose.ui.graphics.Color.Transparent,
                        shape = RoundedCornerShape(8.dp),
                        border = if (selected) BorderStroke(0.8.dp, CyberCyan.copy(alpha = 0.55f)) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectTab(tab) }
                            .testTag("nav_tab_${tab.name.lowercase()}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = if (selected) CyberCyan else MutedSteel,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(9.dp))
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) IceWhite else MutedSteel,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Surface(
                color = EmeraldLive.copy(alpha = 0.12f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(0.75.dp, EmeraldLive.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(EmeraldLive)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "SISTEMA ATIVO",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldLive
                    )
                }
            }
        }
    }
}
