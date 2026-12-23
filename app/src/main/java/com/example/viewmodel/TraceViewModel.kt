package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.DiagnosticLogger
import com.example.data.AppDatabase
import com.example.data.AppThemeMode
import com.example.data.PreferencesRepository
import com.example.data.SavedReportEntity
import com.example.data.SavedReportRepository
import com.example.data.SecurityOccurrenceEntity
import com.example.data.SecurityOccurrenceRepository
import com.example.data.TraceHistoryEntity
import com.example.data.TraceHistoryRepository
import com.example.model.DetailsSubTab
import com.example.model.GeoViewMode
import com.example.model.PacketTracerBuilder
import com.example.model.PacketTracerEvent
import com.example.model.PresetTarget
import com.example.model.ProtocolFilter
import com.example.model.TerminalLine
import com.example.model.TerminalLineKind
import com.example.model.TermuxBridgeEvent
import com.example.model.TermuxCommandType
import com.example.model.TracePhase
import com.example.model.TraceSessionState
import com.example.model.VisualizationTab
import com.example.network.AdvancedDnsDualStackEngine
import com.example.network.BaselineComparator
import com.example.network.LinuxTerminalEngine
import com.example.network.LiveLatencyMonitorEngine
import com.example.network.MapTileManager
import com.example.network.NetworkTracerEngine
import com.example.network.SecurityAuditEngine
import com.example.network.TerminalExecutionSummary
import com.example.network.TerminalOutputChunk
import com.example.network.TermuxBridge
import com.example.network.TermuxBridgeBus
import com.example.network.TermuxIncomingPayload
import com.example.network.TraceEvent
import com.example.model.NetToolSection
import com.example.model.ReportFormat
import com.example.network.NetToolsEngine
import com.example.network.ReportExportEngine
import com.example.network.SubnetCalculatorEngine
import com.example.network.WifiAnalyzerEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TraceViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val engine by lazy { NetworkTracerEngine(appContext) }
    private val securityEngine by lazy { SecurityAuditEngine(appContext) }
    private val terminalEngine by lazy { LinuxTerminalEngine(appContext) }
    private val wifiEngine by lazy { WifiAnalyzerEngine(appContext) }
    private val latencyMonitorEngine by lazy { LiveLatencyMonitorEngine() }
    private val advancedDnsEngine by lazy { AdvancedDnsDualStackEngine() }
    private val db by lazy { AppDatabase.getInstance(appContext) }
    private val historyRepository by lazy { TraceHistoryRepository(db.traceHistoryDao()) }
    private val securityOccurrenceRepository by lazy { SecurityOccurrenceRepository(db.securityOccurrenceDao()) }
    private val savedReportRepository by lazy { SavedReportRepository(db.savedReportDao()) }
    private val preferencesRepository by lazy { PreferencesRepository(appContext) }
    private val netToolsEngine by lazy { NetToolsEngine(appContext) }
    private val reportExportEngine by lazy { ReportExportEngine(appContext) }
    private val intrusionEngine by lazy { com.example.network.IntrusionDetectionEngine(appContext) }
    private val alertNotifier by lazy { com.example.network.NetworkAlertNotifier(appContext) }
    private val notifiedAlertIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    private var intrusionScanJob: Job? = null
    val tileManager by lazy { MapTileManager() }

    val presets = listOf(
        PresetTarget("Google DNS", "8.8.8.8", "IP"),
        PresetTarget("Google Web", "https://google.com", "HTTPS"),
        PresetTarget("Cloudflare", "1.1.1.1", "IP"),
        PresetTarget("GitHub", "https://github.com", "TLS 1.3"),
        PresetTarget("Registro.br", "https://registro.br", "BR"),
        PresetTarget("Wikipedia", "https://wikipedia.org", "HTTP/2")
    )

    private val _uiState = MutableStateFlow(TraceSessionState())
    val uiState: StateFlow<TraceSessionState> = _uiState.asStateFlow()

    private var traceJob: Job? = null
    private var securityScanJob: Job? = null
    private var liveMonitorJob: Job? = null
    private var liveChartJob: Job? = null
    private var bufferbloatJob: Job? = null
    private var advancedDnsJob: Job? = null
    private var terminalJob: Job? = null
    private var wifiScanJob: Job? = null
    private var nextTerminalLineId = 1L
    private var nextBridgeEventId = 1L
    private var nextLiveSampleIndex = 1

    init {
        observeTermuxBridgeEvents()
        viewModelScope.launch(Dispatchers.IO) {
            delay(150L)
            refreshTelemetry()
            calculateSubnetAndIpv6()
            observePreferencesAndStores()
            observeTraceHistory()
            initTerminalEnvironment()
        }
        startPacketAnimationLoop()
    }

    private fun startPacketAnimationLoop() {
        viewModelScope.launch {
            while (isActive) {
                val state = _uiState.value
                val animatingPdu = (state.activeTab == VisualizationTab.PACKET_TRACER || state.activeTab == VisualizationTab.SIMULATION) &&
                    state.isSimulationMode && state.isPlayingPacket && state.filteredPduEvents.isNotEmpty()
                val animatingRoute = state.isPlayingPacket && state.filteredHops.size >= 2

                if (!animatingPdu && !animatingRoute) {
                    delay(260L)
                    continue
                }

                delay(16L)
                val fresh = _uiState.value
                if (!fresh.isPlayingPacket) continue

                if ((fresh.activeTab == VisualizationTab.PACKET_TRACER || fresh.activeTab == VisualizationTab.SIMULATION) && fresh.isSimulationMode) {
                    val pduEvents = fresh.filteredPduEvents
                    if (pduEvents.isNotEmpty()) {
                        val step = 0.012f * fresh.playbackSpeed
                        val nextProgress = fresh.packetProgress + step
                        if (nextProgress >= 1f) {
                            val nextIdx = (fresh.activePduEventIndex + 1) % pduEvents.size
                            _uiState.update {
                                it.copy(
                                    packetProgress = 0f,
                                    activePduEventIndex = nextIdx
                                )
                            }
                        } else {
                            _uiState.update { it.copy(packetProgress = nextProgress) }
                        }
                    }
                } else if (fresh.filteredHops.size >= 2) {
                    val step = 0.0038f * fresh.playbackSpeed
                    val next = (fresh.packetProgress + step).let { if (it >= 1f) 0f else it }
                    _uiState.update { it.copy(packetProgress = next) }
                }
            }
        }
    }

    private fun rebuildSimulationEvents(state: TraceSessionState): TraceSessionState {
        val originName = state.deviceDisplayName.trim().ifBlank { "Dispositivo" }
        val serviceName = state.effectiveDestinationServiceName
        val lastIdx = state.hops.lastIndex
        val labeledHops = state.hops.mapIndexed { idx, hop ->
            hop.copy(
                roleLabel = com.example.model.formatRouterHopLabel(
                    hop = hop,
                    index = idx,
                    lastIndex = lastIdx,
                    deviceName = originName,
                    destinationServiceName = serviceName
                )
            )
        }
        val updatedState = state.copy(hops = labeledHops)
        val events = PacketTracerBuilder.buildEvents(
            telemetry = updatedState.telemetry,
            dns = updatedState.dns,
            visibleHops = updatedState.visibleHops,
            transport = updatedState.transport,
            deviceName = originName,
            destinationServiceName = serviceName
        )
        val filteredCount = if (updatedState.selectedProtocolFilter == ProtocolFilter.ALL) {
            events.size
        } else {
            events.count { it.filterCategory == updatedState.selectedProtocolFilter }
        }
        val clampedIdx = if (filteredCount == 0) 0 else updatedState.activePduEventIndex.coerceIn(0, filteredCount - 1)
        return updatedState.copy(
            simulationEvents = events,
            activePduEventIndex = clampedIdx
        )
    }

    fun refreshTelemetry() {
        viewModelScope.launch {
            val fastTelemetry = withContext(Dispatchers.IO) {
                engine.readDeviceTelemetry(probeGatewayHttp = false)
            }
            _uiState.update { current ->
                val autoName = if (!current.hasCustomDeviceName && fastTelemetry.realDeviceName.isNotBlank()) {
                    fastTelemetry.realDeviceName
                } else {
                    current.deviceDisplayName
                }
                rebuildSimulationEvents(
                    current.copy(
                        telemetry = fastTelemetry,
                        deviceDisplayName = autoName,
                        showPermissionBanner = !fastTelemetry.locationPermissionGranted && current.showPermissionBanner
                    )
                )
            }
            // Optional gateway model enrichment strictly in background
            val enrichedTelemetry = withContext(Dispatchers.IO) {
                engine.readDeviceTelemetry(probeGatewayHttp = true)
            }
            if (enrichedTelemetry.gatewayDeviceName != fastTelemetry.gatewayDeviceName) {
                _uiState.update { current ->
                    rebuildSimulationEvents(current.copy(telemetry = enrichedTelemetry))
                }
            }
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        val telemetry = engine.readDeviceTelemetry().copy(locationPermissionGranted = granted)
        _uiState.update { current ->
            val autoName = if (!current.hasCustomDeviceName && telemetry.realDeviceName.isNotBlank()) {
                telemetry.realDeviceName
            } else {
                current.deviceDisplayName
            }
            current.copy(
                telemetry = telemetry,
                deviceDisplayName = autoName,
                showPermissionBanner = false
            )
        }
        // If user just granted permission and we already had a trace, update origin telemetry
        if (granted && _uiState.value.hops.isNotEmpty() && !_uiState.value.isTracing) {
            startTrace()
        }
        if (_uiState.value.activeTab == VisualizationTab.WIFI_ANALYZER) {
            runWifiAnalysis()
        }
    }

    fun dismissPermissionBanner() {
        _uiState.update { it.copy(showPermissionBanner = false) }
    }

    fun updateTargetInput(value: String) {
        _uiState.update { it.copy(targetInput = value, errorMessage = null) }
    }

    fun selectPresetAndTrace(preset: PresetTarget) {
        _uiState.update { it.copy(targetInput = preset.target, errorMessage = null) }
        startTrace(preset.target)
    }

    fun selectTab(tab: VisualizationTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == VisualizationTab.SECURITY && _uiState.value.securityAudit == null && !_uiState.value.isScanningSecurity) {
            runSecurityScan()
        }
        if (tab == VisualizationTab.WIFI_ANALYZER && _uiState.value.wifiReport == null && !_uiState.value.isScanningWifi) {
            runWifiAnalysis()
        }
        if (tab == VisualizationTab.LIVE_MONITOR && !_uiState.value.isLiveChartMonitoring && _uiState.value.liveLatencySamples.isEmpty()) {
            toggleLiveChartMonitor(true)
        }
        if (tab == VisualizationTab.DNS_DUAL_STACK && _uiState.value.advancedDnsReport == null && !_uiState.value.isRunningAdvancedDns) {
            runAdvancedDnsAudit()
        }
        if (tab == VisualizationTab.TERMINAL) {
            refreshTermuxCompatibility()
        }
        if (tab == VisualizationTab.NET_TOOLS && _uiState.value.netToolsState.dhcpResult == null) {
            refreshDhcpDiagnostics()
        }
    }

    fun runWifiAnalysis() {
        if (_uiState.value.isScanningWifi) return
        wifiScanJob?.cancel()
        _uiState.update { it.copy(isScanningWifi = true) }
        wifiScanJob = viewModelScope.launch {
            try {
                val freshTelemetry = withContext(Dispatchers.IO) {
                    engine.readDeviceTelemetry()
                }
                _uiState.update { current ->
                    val autoName = if (!current.hasCustomDeviceName && freshTelemetry.realDeviceName.isNotBlank()) {
                        freshTelemetry.realDeviceName
                    } else {
                        current.deviceDisplayName
                    }
                    current.copy(telemetry = freshTelemetry, deviceDisplayName = autoName)
                }
                val report = wifiEngine.runWifiAnalysis(freshTelemetry)
                _uiState.update {
                    it.copy(
                        wifiReport = report,
                        isScanningWifi = false
                    )
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isScanningWifi = false) }
            }
        }
    }

    fun runSecurityScan() {
        if (_uiState.value.isScanningSecurity) return
        securityScanJob?.cancel()
        val snapshot = _uiState.value
        _uiState.update { it.copy(isScanningSecurity = true) }
        securityScanJob = viewModelScope.launch {
            try {
                val report = securityEngine.runSecurityAudit(
                    targetInput = snapshot.targetInput,
                    telemetry = snapshot.telemetry,
                    dns = snapshot.dns,
                    hops = snapshot.hops,
                    transport = snapshot.transport
                )
                _uiState.update {
                    it.copy(
                        securityAudit = report,
                        isScanningSecurity = false
                    )
                }
                if (_uiState.value.appPreferences.autoSaveSecurityOccurrences && report.findings.isNotEmpty()) {
                    val occurrences = report.findings.take(15).map { f ->
                        SecurityOccurrenceEntity(
                            targetHost = report.targetHost,
                            title = f.title,
                            severityLabel = f.severity.label,
                            directionLabel = f.direction.label,
                            layerLabel = f.affectedLayer.label,
                            evidence = f.evidence,
                            mitigation = f.mitigation,
                            riskScore = report.riskScore
                        )
                    }
                    viewModelScope.launch(Dispatchers.IO) {
                        securityOccurrenceRepository.record(occurrences)
                    }
                }
                DiagnosticLogger.info("SECURITY", "Auditoria concluída: risco ${report.riskScore}/100, ${report.findings.size} achados")
            } catch (e: Exception) {
                DiagnosticLogger.error("SECURITY", "Erro na auditoria de segurança", e)
                _uiState.update { it.copy(isScanningSecurity = false) }
            }
        }
    }

    fun toggleLiveSecurityMonitor(enabled: Boolean) {
        _uiState.update { it.copy(isLiveSecurityMonitorEnabled = enabled) }
        liveMonitorJob?.cancel()
        if (enabled) {
            liveMonitorJob = viewModelScope.launch {
                while (isActive && _uiState.value.isLiveSecurityMonitorEnabled) {
                    if (!_uiState.value.isScanningSecurity && !_uiState.value.isTracing) {
                        val snapshot = _uiState.value
                        val report = runCatching {
                            securityEngine.runSecurityAudit(
                                targetInput = snapshot.targetInput,
                                telemetry = snapshot.telemetry,
                                dns = snapshot.dns,
                                hops = snapshot.hops,
                                transport = snapshot.transport
                            )
                        }.getOrNull()
                        if (report != null) {
                            _uiState.update {
                                it.copy(
                                    securityAudit = report,
                                    isScanningSecurity = false
                                )
                            }
                        }
                        if (!_uiState.value.intrusionMonitorState.isScanning &&
                            _uiState.value.appPreferences.networkAlertsEnabled
                        ) {
                            runIntrusionScan()
                        }
                    }
                    delay(5500L)
                }
            }
        }
    }

    fun selectGeoViewMode(mode: GeoViewMode) {
        _uiState.update { it.copy(geoViewMode = mode) }
    }

    fun selectDetailsSubTab(subTab: DetailsSubTab) {
        _uiState.update { it.copy(detailsSubTab = subTab) }
    }

    fun updateDeviceDisplayName(name: String) {
        _uiState.update {
            rebuildSimulationEvents(
                it.copy(
                    deviceDisplayName = name,
                    hasCustomDeviceName = true
                )
            )
        }
    }

    fun resetToRealDeviceName() {
        _uiState.update { current ->
            val realName = current.telemetry.realDeviceName.ifBlank { current.deviceDisplayName }
            rebuildSimulationEvents(
                current.copy(
                    deviceDisplayName = realName,
                    hasCustomDeviceName = false
                )
            )
        }
    }

    fun updateDevicePresentation(presentation: String) {
        _uiState.update { it.copy(devicePresentation = presentation) }
    }

    fun updateCustomDestinationServiceName(serviceName: String) {
        _uiState.update {
            rebuildSimulationEvents(
                it.copy(
                    customDestinationServiceName = serviceName,
                    autoDetectServiceName = false
                )
            )
        }
    }

    fun toggleAutoDetectServiceName(enabled: Boolean) {
        _uiState.update {
            rebuildSimulationEvents(it.copy(autoDetectServiceName = enabled))
        }
    }

    fun selectHop(index: Int?) {
        _uiState.update { state ->
            val activeHops = state.filteredHops
            val syncedProgress = if (index != null && activeHops.size >= 2 && index in activeHops.indices) {
                index.toFloat() / (activeHops.size - 1).toFloat()
            } else {
                state.packetProgress
            }
            val matchingPduIndex = if (index != null) {
                state.filteredPduEvents.indexOfFirst { it.relatedHopIndex == index }
                    .takeIf { it >= 0 } ?: state.activePduEventIndex
            } else {
                state.activePduEventIndex
            }
            state.copy(
                selectedHopIndex = index,
                packetProgress = syncedProgress,
                activePduEventIndex = matchingPduIndex
            )
        }
    }

    fun selectProtocolFilter(filter: ProtocolFilter) {
        _uiState.update {
            it.copy(
                selectedProtocolFilter = filter,
                selectedHopIndex = null,
                packetProgress = 0f,
                activePduEventIndex = 0
            )
        }
    }

    fun toggleFilterPanel() {
        _uiState.update { it.copy(isFilterPanelExpanded = !it.isFilterPanelExpanded) }
    }

    fun toggleCameraTracking() {
        _uiState.update { it.copy(trackCameraOnSelection = !it.trackCameraOnSelection) }
    }

    fun toggleSimulationMode(simulation: Boolean) {
        _uiState.update {
            it.copy(
                isSimulationMode = simulation,
                packetProgress = 0f,
                isPlayingPacket = true
            )
        }
    }

    fun toggleEventListPanel() {
        _uiState.update { it.copy(showEventListPanel = !it.showEventListPanel) }
    }

    fun selectPduEvent(index: Int, openInspector: Boolean = false) {
        _uiState.update { state ->
            val list = state.filteredPduEvents
            if (list.isEmpty()) return@update state
            val clamped = index.coerceIn(0, list.lastIndex)
            val event = list[clamped]
            state.copy(
                activePduEventIndex = clamped,
                packetProgress = 0.5f,
                isPlayingPacket = false,
                isSimulationMode = true,
                inspectedPduEvent = if (openInspector) event else state.inspectedPduEvent
            )
        }
    }

    fun stepForwardPdu() {
        _uiState.update { state ->
            val list = state.filteredPduEvents
            if (list.isEmpty()) return@update state
            val next = (state.activePduEventIndex + 1) % list.size
            state.copy(
                isSimulationMode = true,
                isPlayingPacket = false,
                activePduEventIndex = next,
                packetProgress = 0.55f
            )
        }
    }

    fun stepBackPdu() {
        _uiState.update { state ->
            val list = state.filteredPduEvents
            if (list.isEmpty()) return@update state
            val prev = if (state.activePduEventIndex <= 0) list.lastIndex else state.activePduEventIndex - 1
            state.copy(
                isSimulationMode = true,
                isPlayingPacket = false,
                activePduEventIndex = prev,
                packetProgress = 0.55f
            )
        }
    }

    fun inspectPduEvent(event: PacketTracerEvent?) {
        _uiState.update { it.copy(inspectedPduEvent = event) }
    }

    fun inspectActiveOrHopPdu(hopIndex: Int? = null) {
        val state = _uiState.value
        val pduList = state.filteredPduEvents
        val target = if (hopIndex != null) {
            pduList.firstOrNull { it.relatedHopIndex == hopIndex }
                ?: pduList.getOrNull(state.activePduEventIndex)
        } else {
            pduList.getOrNull(state.activePduEventIndex)
        }
        if (target != null) {
            _uiState.update { it.copy(inspectedPduEvent = target, isPlayingPacket = false) }
        }
    }

    fun pingHop(visibleIndex: Int) {
        val state = _uiState.value
        val targetHop = state.filteredHops.getOrNull(visibleIndex) ?: return
        val fullIndex = state.hops.indexOfFirst {
            it.hopNumber == targetHop.hopNumber && it.ip == targetHop.ip
        }
        if (fullIndex < 0) return

        _uiState.update { current ->
            val updated = current.hops.toMutableList()
            updated[fullIndex] = updated[fullIndex].copy(isPingingLive = true)
            current.copy(hops = updated)
        }

        val port = state.transport?.port ?: state.dns?.port ?: 443
        viewModelScope.launch {
            val (rtt, note) = engine.probeSingleHopPing(targetHop.ip, port)
            _uiState.update { current ->
                val updated = current.hops.toMutableList()
                val idxNow = updated.indexOfFirst {
                    it.hopNumber == targetHop.hopNumber && it.ip == targetHop.ip
                }
                if (idxNow >= 0) {
                    updated[idxNow] = updated[idxNow].copy(
                        isPingingLive = false,
                        livePingMs = rtt ?: updated[idxNow].livePingMs,
                        livePingNote = note
                    )
                }
                rebuildSimulationEvents(current.copy(hops = updated))
            }
        }
    }

    fun toggleEstimatedBackbone(enabled: Boolean) {
        _uiState.update {
            rebuildSimulationEvents(
                it.copy(includeEstimatedBackbone = enabled, selectedHopIndex = null, activePduEventIndex = 0)
            )
        }
    }

    fun togglePacketPlayback() {
        _uiState.update { it.copy(isPlayingPacket = !it.isPlayingPacket) }
    }

    fun cyclePlaybackSpeed() {
        _uiState.update { state ->
            val nextSpeed = when (state.playbackSpeed) {
                0.5f -> 1f
                1f -> 2f
                else -> 0.5f
            }
            state.copy(playbackSpeed = nextSpeed)
        }
    }

    fun stepPacketToHop(hopIndex: Int) {
        val count = _uiState.value.filteredHops.size
        if (count < 2) return
        val clamped = hopIndex.coerceIn(0, count - 1)
        val progress = clamped.toFloat() / (count - 1).toFloat()
        _uiState.update {
            it.copy(
                isPlayingPacket = false,
                packetProgress = progress,
                selectedHopIndex = clamped
            )
        }
    }

    fun stopTrace() {
        traceJob?.cancel()
        _uiState.update {
            it.copy(
                isTracing = false,
                phase = if (it.hops.isNotEmpty()) TracePhase.COMPLETED else TracePhase.IDLE
            )
        }
    }

    fun startTrace(overrideTarget: String? = null) {
        val target = (overrideTarget ?: _uiState.value.targetInput).trim()
        if (target.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Digite um IP ou URL válida.") }
            return
        }

        traceJob?.cancel()
        _uiState.update {
            it.copy(
                targetInput = target,
                isTracing = true,
                phase = TracePhase.TELEMETRY,
                dns = null,
                hops = emptyList(),
                transport = null,
                selectedHopIndex = null,
                natFilteredWarning = false,
                errorMessage = null,
                packetProgress = 0f,
                isPlayingPacket = true,
                simulationEvents = emptyList(),
                activePduEventIndex = 0,
                inspectedPduEvent = null,
                securityAudit = null
            )
        }

        traceJob = viewModelScope.launch {
            engine.runTrace(target).collect { event ->
                when (event) {
                    is TraceEvent.PhaseChanged -> {
                        _uiState.update {
                            it.copy(
                                phase = event.phase,
                                isTracing = event.phase != TracePhase.COMPLETED
                            )
                        }
                        if (event.phase == TracePhase.COMPLETED) {
                            runSecurityScan()
                            syncSessionEnvToRootFs()
                            persistTraceHistoryAndComputeBaseline()
                        }
                    }
                    is TraceEvent.TelemetryReady -> {
                        _uiState.update { current ->
                            val autoName = if (!current.hasCustomDeviceName && event.telemetry.realDeviceName.isNotBlank()) {
                                event.telemetry.realDeviceName
                            } else {
                                current.deviceDisplayName
                            }
                            rebuildSimulationEvents(
                                current.copy(
                                    telemetry = event.telemetry,
                                    deviceDisplayName = autoName
                                )
                            )
                        }
                    }
                    is TraceEvent.DnsReady -> {
                        _uiState.update { rebuildSimulationEvents(it.copy(dns = event.dns)) }
                    }
                    is TraceEvent.HopsUpdated -> {
                        _uiState.update {
                            rebuildSimulationEvents(
                                it.copy(
                                    hops = event.hops,
                                    natFilteredWarning = event.natFiltered
                                )
                            )
                        }
                    }
                    is TraceEvent.TransportReady -> {
                        _uiState.update { current ->
                            val t = event.transport
                            val d = current.dns
                            val enrichedHops = current.hops.map { hop ->
                                if (hop.isOrigin || hop.isDestination) {
                                    val updatedProtos = hop.protocols.toMutableSet()
                                    if (t.tcpHandshakeMs != null) updatedProtos.add("TCP")
                                    if (t.isTls) updatedProtos.add("TLS")
                                    if (t.httpStatusCode != null) updatedProtos.add("HTTP")
                                    if (d != null && (!d.isRawIpInput || d.primaryIp == "8.8.8.8" || d.primaryIp == "1.1.1.1")) {
                                        updatedProtos.add("DNS")
                                    }
                                    val updatedRealName = if (hop.isDestination) {
                                        listOfNotNull(
                                            hop.realDeviceName.takeIf { it.isNotBlank() }
                                                ?: d?.canonicalHost?.takeIf { it.isNotBlank() }
                                                ?: hop.hostname.takeIf { it.isNotBlank() },
                                            t.serverHeader?.takeIf { it.isNotBlank() }?.let { "Srv: $it" }
                                        ).distinct().joinToString(" • ")
                                    } else {
                                        hop.realDeviceName
                                    }
                                    val updatedIdentifier = if (hop.isDestination) {
                                        listOfNotNull(
                                            hop.ip,
                                            hop.geo?.asn?.takeIf { it.isNotBlank() },
                                            "TCP/${t.port}"
                                        ).distinct().joinToString(" • ")
                                    } else {
                                        hop.deviceIdentifier
                                    }
                                    hop.copy(
                                        protocols = updatedProtos.toList(),
                                        realDeviceName = updatedRealName,
                                        deviceIdentifier = updatedIdentifier
                                    )
                                } else {
                                    hop
                                }
                            }
                            rebuildSimulationEvents(current.copy(transport = t, hops = enrichedHops))
                        }
                    }
                    is TraceEvent.Failed -> {
                        _uiState.update {
                            it.copy(
                                isTracing = false,
                                phase = TracePhase.IDLE,
                                errorMessage = event.message
                            )
                        }
                    }
                }
            }
        }
    }

    private fun nextLine(text: String, kind: TerminalLineKind = TerminalLineKind.OUTPUT): TerminalLine {
        return TerminalLine(id = nextTerminalLineId++, text = text, kind = kind)
    }

    private fun initTerminalEnvironment() {
        viewModelScope.launch {
            val (installed, stats) = withContext(Dispatchers.IO) {
                terminalEngine.ensureRootFsInitialized()
            }
            val compat = TermuxBridge.detectCompatibility(getApplication())
            val host = terminalEngine.hostLabel
            val motd = listOf(
                nextLine("RotaNet Linux Shell • Kernel Android (${android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64"})", TerminalLineKind.INFO),
                nextLine("RootFS no armazenamento do celular: ${stats.rootFsPath}", TerminalLineKind.SUCCESS),
                nextLine("Espaço livre no aparelho: ${stats.freeStorageMb} MB • Pacotes APT ativos: ${installed.size}", TerminalLineKind.INFO),
                nextLine("Termux Bridge: ${compat.diagnosticNote}", if (compat.termuxInstalled && compat.runCommandPermissionGranted) TerminalLineKind.SUCCESS else TerminalLineKind.WARNING),
                nextLine("Digite 'help', 'apt-get update' ou 'apt-get install curl' para começar.", TerminalLineKind.OUTPUT)
            )
            _uiState.update { state ->
                state.copy(
                    terminalState = state.terminalState.copy(
                        lines = if (state.terminalState.lines.isEmpty()) motd else state.terminalState.lines,
                        hostname = host,
                        installedPackages = installed,
                        storageStats = stats,
                        termuxInstalled = compat.termuxInstalled,
                        termuxCompatibility = compat
                    )
                )
            }
        }
    }

    fun updateTerminalInput(input: String) {
        _uiState.update { state ->
            state.copy(terminalState = state.terminalState.copy(currentInput = input))
        }
    }

    fun runTerminalCommand(overrideCmd: String? = null) {
        val currentTerminal = _uiState.value.terminalState
        val rawCmd = (overrideCmd ?: currentTerminal.currentInput).trim()
        if (rawCmd.isEmpty() || currentTerminal.isRunningCommand) return

        val promptPrefix = "${currentTerminal.username}@${currentTerminal.hostname}:${currentTerminal.currentWorkingDir}$"
        val cmdLineEntry = nextLine("$promptPrefix $rawCmd", TerminalLineKind.COMMAND)
        val updatedHistory = (currentTerminal.commandHistory + rawCmd).takeLast(40)

        _uiState.update { state ->
            val t = state.terminalState
            state.copy(
                terminalState = t.copy(
                    lines = (t.lines + cmdLineEntry).takeLast(400),
                    currentInput = if (overrideCmd == null) "" else t.currentInput,
                    isRunningCommand = true,
                    commandHistory = updatedHistory
                )
            )
        }

        val parsedBridgeCmd = TermuxBridge.parseCommandString(rawCmd)

        terminalJob?.cancel()
        terminalJob = viewModelScope.launch {
            try {
                terminalEngine.executeCommand(
                    rawCommand = rawCmd,
                    currentWorkingDir = currentTerminal.currentWorkingDir,
                    commandHistory = updatedHistory
                ).collect { item ->
                    when (item) {
                        is TerminalOutputChunk -> {
                            val newLine = nextLine(item.text, item.kind)
                            _uiState.update { state ->
                                val t = state.terminalState
                                state.copy(
                                    terminalState = t.copy(
                                        lines = (t.lines + newLine).takeLast(400)
                                    )
                                )
                            }
                        }
                        is TerminalExecutionSummary -> {
                            _uiState.update { state ->
                                val t = state.terminalState
                                state.copy(
                                    terminalState = t.copy(
                                        lines = if (item.clearConsole) emptyList() else t.lines,
                                        currentWorkingDir = item.newWorkingDir,
                                        installedPackages = item.installedPackages,
                                        storageStats = item.storageStats,
                                        aptIndexUpdatedAt = item.aptUpdatedAt ?: t.aptIndexUpdatedAt,
                                        isRunningCommand = false
                                    )
                                )
                            }
                            if (parsedBridgeCmd != null && parsedBridgeCmd.target.isNotBlank()) {
                                syncAfterTerminalExecution(parsedBridgeCmd, rawCmd)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                _uiState.update { state ->
                    val t = state.terminalState
                    state.copy(
                        terminalState = t.copy(
                            lines = (t.lines + nextLine("Erro na execução: ${e.message}", TerminalLineKind.ERROR)).takeLast(400),
                            isRunningCommand = false
                        )
                    )
                }
            } finally {
                _uiState.update { state ->
                    if (state.terminalState.isRunningCommand) {
                        state.copy(terminalState = state.terminalState.copy(isRunningCommand = false))
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun cancelTerminalCommand() {
        terminalJob?.cancel()
        _uiState.update { state ->
            val t = state.terminalState
            state.copy(
                terminalState = t.copy(
                    isRunningCommand = false,
                    lines = (t.lines + nextLine("^C Comando interrompido.", TerminalLineKind.WARNING)).takeLast(400)
                )
            )
        }
    }

    fun clearTerminal() {
        _uiState.update { state ->
            state.copy(terminalState = state.terminalState.copy(lines = emptyList()))
        }
    }

    fun toggleAptManagerSheet(show: Boolean) {
        _uiState.update { state ->
            state.copy(terminalState = state.terminalState.copy(showAptManagerSheet = show))
        }
    }

    fun updateAptIndex() {
        runTerminalCommand("apt-get update")
    }

    fun installAptPackage(pkgName: String) {
        runTerminalCommand("apt-get install -y $pkgName")
    }

    fun removeAptPackage(pkgName: String) {
        runTerminalCommand("apt-get remove -y $pkgName")
    }

    private fun observeTermuxBridgeEvents() {
        viewModelScope.launch {
            TermuxBridgeBus.incomingEvents.collect { payload ->
                handleIncomingTermuxPayload(payload)
            }
        }
    }

    private fun syncSessionEnvToRootFs() {
        val snapshot = _uiState.value
        val destIp = snapshot.dns?.primaryIp.orEmpty()
        viewModelScope.launch(Dispatchers.IO) {
            terminalEngine.writeSessionContextFile(
                target = snapshot.targetInput,
                destIp = destIp,
                gatewayIp = snapshot.telemetry.gatewayIp,
                localIp = snapshot.telemetry.localIp,
                publicIp = snapshot.telemetry.publicIp,
                wifiSsid = snapshot.telemetry.wifiSsid,
                httpStatus = snapshot.transport?.httpStatusCode
            )
        }
        _uiState.update { state ->
            state.copy(
                terminalState = state.terminalState.copy(
                    lastSyncedTarget = snapshot.targetInput,
                    termuxBridgeStatus = "Alvo '${snapshot.targetInput}' pronto no Terminal & Termux"
                )
            )
        }
    }

    private fun syncAfterTerminalExecution(parsed: com.example.model.ParsedTermuxCommand, rawCmd: String) {
        val currentTerminal = _uiState.value.terminalState
        val nowLabel = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
        val extraLines = mutableListOf<TerminalLine>()
        var updatedCompat = currentTerminal.termuxCompatibility

        if (currentTerminal.autoSyncWithApp) {
            extraLines += nextLine(
                "[RotaNet Sync] Sincronizando '${parsed.target}' -> Mapa 3D, Packet Tracer, OSI e Segurança...",
                TerminalLineKind.INFO
            )
            triggerDashboardsForCommand(parsed, forceTrace = true)
        }

        if (currentTerminal.mirrorToExternalTermux) {
            val dispatch = TermuxBridge.dispatchToTermux(
                context = getApplication(),
                rawCommand = rawCmd,
                target = parsed.target,
                background = !currentTerminal.termuxForegroundMode
            )
            extraLines += nextLine(
                "[Termux IPC] ${dispatch.message}",
                if (dispatch.dispatched) TerminalLineKind.SUCCESS else TerminalLineKind.WARNING
            )
            updatedCompat = TermuxBridge.detectCompatibility(
                context = getApplication(),
                externalAppsBlockedHint = dispatch.needsExternalAppsPermission,
                lastLatencyMs = currentTerminal.termuxCompatibility.lastLatencyMs,
                lastDispatchSuccess = if (!dispatch.dispatched) false else currentTerminal.termuxCompatibility.lastDispatchSuccess
            )
        }

        val event = TermuxBridgeEvent(
            id = nextBridgeEventId++,
            sourceLabel = "Terminal Interno",
            commandType = parsed.type,
            rawCommand = rawCmd,
            target = parsed.target,
            outputPreview = if (currentTerminal.autoSyncWithApp) "Painéis atualizados para ${parsed.target}" else "Somente console",
            timestampLabel = nowLabel,
            syncedToAppDashboards = currentTerminal.autoSyncWithApp
        )

        _uiState.update { state ->
            val t = state.terminalState
            state.copy(
                terminalState = t.copy(
                    lines = (t.lines + extraLines).takeLast(400),
                    lastSyncedTarget = parsed.target,
                    termuxBridgeStatus = "Sincronizado: $rawCmd",
                    termuxInstalled = updatedCompat.termuxInstalled,
                    termuxCompatibility = updatedCompat,
                    bridgeEvents = (listOf(event) + t.bridgeEvents).take(20)
                )
            )
        }
    }

    private fun handleIncomingTermuxPayload(payload: TermuxIncomingPayload) {
        val parsed = payload.parsed
        val nowLabel = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
        val incomingLines = mutableListOf<TerminalLine>()
        incomingLines += nextLine(
            "[Termux → RotaNet] (${parsed.source}) $ ${parsed.rawCommand}",
            TerminalLineKind.COMMAND
        )

        val combinedOutput = listOf(payload.stdout, payload.stderr, parsed.outputSnippet)
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        if (combinedOutput.isNotBlank()) {
            combinedOutput.lines().filter { it.isNotBlank() }.take(14).forEach { outLine ->
                incomingLines += nextLine(outLine, TerminalLineKind.OUTPUT)
            }
        }

        val isSetupCallback = parsed.target == "bridge-setup"
        val isIpcTestCallback = parsed.target == "ipc-test"
        val isReturnFromOurDispatch = parsed.source == "Termux RUN_COMMAND"
        val shouldSyncDashboards = !isSetupCallback &&
            !isIpcTestCallback &&
            parsed.target.isNotBlank() &&
            (!isReturnFromOurDispatch || _uiState.value.hops.isEmpty() || _uiState.value.targetInput != parsed.target)

        val callbackSucceeded = (payload.exitCode ?: 0) == 0 && payload.stderr.isBlank()

        if (shouldSyncDashboards) {
            triggerDashboardsForCommand(parsed, forceTrace = true)
            incomingLines += nextLine(
                "[RotaNet Sync] App replicou '${parsed.commandLabel()}' para '${parsed.target}' (Mapa 3D, Packet Tracer, OSI e Segurança prontos).",
                TerminalLineKind.SUCCESS
            )
        } else if (isSetupCallback) {
            incomingLines += nextLine(
                if (callbackSucceeded) "[Termux Bridge] Hook instalado no Termux com sucesso!" else "[Termux Bridge] Retorno: ${payload.stderr.ifBlank { "verifique allow-external-apps=true" }}",
                if (callbackSucceeded) TerminalLineKind.SUCCESS else TerminalLineKind.WARNING
            )
        } else if (isIpcTestCallback) {
            val ipcOk = (payload.exitCode ?: 0) == 0 &&
                (payload.stdout.contains("ROTANET_IPC_OK") || payload.stderr.isBlank())
            val latLabel = payload.latencyMs?.let { "${it} ms" } ?: "OK"
            incomingLines += nextLine(
                if (ipcOk) {
                    "[Termux IPC OK] Ponte bidirecional 100% ativa ($latLabel)!"
                } else {
                    "[Termux IPC Alerta] ${payload.stderr.ifBlank { "Verifique allow-external-apps=true em ~/.termux/termux.properties" }}"
                },
                if (ipcOk) TerminalLineKind.SUCCESS else TerminalLineKind.WARNING
            )
        }

        val bridgeEvent = TermuxBridgeEvent(
            id = nextBridgeEventId++,
            sourceLabel = parsed.source,
            commandType = parsed.type,
            rawCommand = parsed.rawCommand,
            target = parsed.target,
            outputPreview = combinedOutput.lines().firstOrNull { it.isNotBlank() }
                ?: if (isIpcTestCallback) "Teste IPC (${payload.latencyMs ?: 0} ms)" else "Sincronizado nos painéis",
            timestampLabel = nowLabel,
            syncedToAppDashboards = shouldSyncDashboards
        )

        val currentCompat = _uiState.value.terminalState.termuxCompatibility
        val blockedHint = if (callbackSucceeded || payload.stdout.isNotBlank()) {
            false
        } else if (payload.stderr.contains("external", ignoreCase = true) || isSetupCallback || isIpcTestCallback) {
            true
        } else {
            currentCompat.externalAppsLikelyBlocked
        }
        val refreshedCompat = TermuxBridge.detectCompatibility(
            context = getApplication(),
            externalAppsBlockedHint = blockedHint,
            lastLatencyMs = payload.latencyMs ?: currentCompat.lastLatencyMs,
            lastDispatchSuccess = if (isReturnFromOurDispatch || isIpcTestCallback || isSetupCallback) {
                callbackSucceeded || payload.stdout.isNotBlank()
            } else {
                true
            }
        )

        _uiState.update { state ->
            val t = state.terminalState
            state.copy(
                terminalState = t.copy(
                    lines = (t.lines + incomingLines).takeLast(400),
                    lastSyncedTarget = if (parsed.target.isNotBlank() && !isSetupCallback && !isIpcTestCallback) parsed.target else t.lastSyncedTarget,
                    lastTermuxStdout = if (combinedOutput.isNotBlank()) combinedOutput.take(2500) else t.lastTermuxStdout,
                    termuxBridgeStatus = when {
                        isIpcTestCallback -> {
                            val lat = payload.latencyMs?.let { "${it} ms" } ?: "OK"
                            if (callbackSucceeded || payload.stdout.isNotBlank()) "IPC Termux 100% ativo ($lat)" else "IPC Termux com aviso"
                        }
                        isSetupCallback -> if (callbackSucceeded) "Hook Termux instalado ($nowLabel)" else "Verifique allow-external-apps=true"
                        else -> "Sincronizado do Termux: ${parsed.rawCommand}"
                    },
                    termuxInstalled = refreshedCompat.termuxInstalled,
                    termuxCompatibility = refreshedCompat,
                    bridgeEvents = (listOf(bridgeEvent) + t.bridgeEvents).take(20)
                )
            )
        }
    }

    private fun com.example.model.ParsedTermuxCommand.commandLabel(): String = type.label

    private fun triggerDashboardsForCommand(parsed: com.example.model.ParsedTermuxCommand, forceTrace: Boolean) {
        val target = parsed.target.trim()
        if (target.isEmpty()) return
        if (forceTrace) {
            startTrace(target)
        }
        if (parsed.type == TermuxCommandType.NMAP || parsed.type == TermuxCommandType.TLS_OPENSSL) {
            runSecurityScan()
        }
    }

    fun refreshTermuxCompatibility() {
        val currentCompat = _uiState.value.terminalState.termuxCompatibility
        val compat = TermuxBridge.detectCompatibility(
            context = getApplication(),
            externalAppsBlockedHint = currentCompat.externalAppsLikelyBlocked,
            lastLatencyMs = currentCompat.lastLatencyMs,
            lastDispatchSuccess = currentCompat.lastDispatchSuccess
        )
        _uiState.update { state ->
            state.copy(
                terminalState = state.terminalState.copy(
                    termuxInstalled = compat.termuxInstalled,
                    termuxCompatibility = compat
                )
            )
        }
    }

    fun onTermuxPermissionResult(granted: Boolean) {
        val currentCompat = _uiState.value.terminalState.termuxCompatibility
        val compat = TermuxBridge.detectCompatibility(
            context = getApplication(),
            externalAppsBlockedHint = currentCompat.externalAppsLikelyBlocked,
            lastLatencyMs = currentCompat.lastLatencyMs,
            lastDispatchSuccess = currentCompat.lastDispatchSuccess
        )
        val msg = if (granted) {
            "Permissão Android RUN_COMMAND concedida! IPC direto liberado."
        } else {
            "Permissão RUN_COMMAND negada. Você ainda pode usar o modo Compartilhar / Copiar 1-Linha."
        }
        _uiState.update { state ->
            val t = state.terminalState
            state.copy(
                terminalState = t.copy(
                    lines = (t.lines + nextLine("[Permissão Termux] $msg", if (granted) TerminalLineKind.SUCCESS else TerminalLineKind.WARNING)).takeLast(400),
                    termuxInstalled = compat.termuxInstalled,
                    termuxCompatibility = compat,
                    termuxBridgeStatus = msg
                )
            )
        }
    }

    fun toggleTermuxForegroundMode(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(terminalState = state.terminalState.copy(termuxForegroundMode = enabled))
        }
    }

    fun testTermuxIpcConnection() {
        val dispatch = TermuxBridge.dispatchConnectionTest(getApplication())
        val currentCompat = _uiState.value.terminalState.termuxCompatibility
        val compat = TermuxBridge.detectCompatibility(
            context = getApplication(),
            externalAppsBlockedHint = dispatch.needsExternalAppsPermission,
            lastLatencyMs = currentCompat.lastLatencyMs,
            lastDispatchSuccess = if (!dispatch.dispatched) false else currentCompat.lastDispatchSuccess
        )
        _uiState.update { state ->
            val t = state.terminalState
            state.copy(
                terminalState = t.copy(
                    lines = (t.lines + nextLine("[Teste IPC Termux] ${dispatch.message}", if (dispatch.dispatched) TerminalLineKind.INFO else TerminalLineKind.WARNING)).takeLast(400),
                    termuxInstalled = compat.termuxInstalled,
                    termuxCompatibility = compat,
                    termuxBridgeStatus = dispatch.message
                )
            )
        }
    }

    fun toggleTermuxBridgeSheet(show: Boolean) {
        val currentCompat = _uiState.value.terminalState.termuxCompatibility
        val compat = TermuxBridge.detectCompatibility(
            context = getApplication(),
            externalAppsBlockedHint = currentCompat.externalAppsLikelyBlocked,
            lastLatencyMs = currentCompat.lastLatencyMs,
            lastDispatchSuccess = currentCompat.lastDispatchSuccess
        )
        _uiState.update { state ->
            state.copy(
                terminalState = state.terminalState.copy(
                    showTermuxBridgeSheet = show,
                    termuxInstalled = compat.termuxInstalled,
                    termuxCompatibility = compat
                )
            )
        }
    }

    fun toggleAutoSyncWithApp(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(terminalState = state.terminalState.copy(autoSyncWithApp = enabled))
        }
    }

    fun toggleMirrorToExternalTermux(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(terminalState = state.terminalState.copy(mirrorToExternalTermux = enabled))
        }
    }

    fun sendCommandToTermuxAndApp(rawCommand: String) {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) return
        val parsed = TermuxBridge.parseCommandString(trimmed)
        val target = parsed?.target ?: _uiState.value.targetInput
        val currentTerminal = _uiState.value.terminalState

        val dispatch = TermuxBridge.dispatchToTermux(
            context = getApplication(),
            rawCommand = trimmed,
            target = target,
            background = !currentTerminal.termuxForegroundMode
        )
        val compat = TermuxBridge.detectCompatibility(
            context = getApplication(),
            externalAppsBlockedHint = dispatch.needsExternalAppsPermission,
            lastLatencyMs = currentTerminal.termuxCompatibility.lastLatencyMs,
            lastDispatchSuccess = if (!dispatch.dispatched) false else currentTerminal.termuxCompatibility.lastDispatchSuccess
        )
        _uiState.update { state ->
            val t = state.terminalState
            val msgLine = nextLine(
                "[Ponte → Termux] ${dispatch.message}",
                if (dispatch.dispatched) TerminalLineKind.SUCCESS else TerminalLineKind.WARNING
            )
            state.copy(
                terminalState = t.copy(
                    lines = (t.lines + msgLine).takeLast(400),
                    termuxBridgeStatus = dispatch.message,
                    termuxInstalled = compat.termuxInstalled,
                    termuxCompatibility = compat
                )
            )
        }
        // Also run locally inside RotaNet so both Terminal and App dashboards immediately reflect it
        runTerminalCommand(trimmed)
    }

    fun installTermuxHookBridge() {
        val currentTerminal = _uiState.value.terminalState
        val dispatch = TermuxBridge.installBridgeHookInTermux(
            context = getApplication(),
            background = !currentTerminal.termuxForegroundMode
        )
        val compat = TermuxBridge.detectCompatibility(
            context = getApplication(),
            externalAppsBlockedHint = dispatch.needsExternalAppsPermission,
            lastLatencyMs = currentTerminal.termuxCompatibility.lastLatencyMs,
            lastDispatchSuccess = if (!dispatch.dispatched) false else currentTerminal.termuxCompatibility.lastDispatchSuccess
        )
        _uiState.update { state ->
            val t = state.terminalState
            val msgLine = nextLine(
                "[Termux Bridge] ${dispatch.message}",
                if (dispatch.dispatched) TerminalLineKind.SUCCESS else TerminalLineKind.WARNING
            )
            state.copy(
                terminalState = t.copy(
                    lines = (t.lines + msgLine).takeLast(400),
                    termuxBridgeStatus = dispatch.message,
                    termuxInstalled = compat.termuxInstalled,
                    termuxCompatibility = compat
                )
            )
        }
    }

    fun importFromTermuxText(pastedText: String): Boolean {
        val parsed = TermuxBridge.parseSharedOutputOrText(pastedText) ?: return false
        handleIncomingTermuxPayload(
            TermuxIncomingPayload(
                parsed = parsed,
                stdout = pastedText.trim()
            )
        )
        return true
    }

    // 1. Trace History & Baseline (Room)
    private fun observeTraceHistory() {
        viewModelScope.launch {
            historyRepository.allHistory.collect { list ->
                _uiState.update { state ->
                    val currentHost = BaselineComparator.normalizeHost(state.targetInput, state.dns?.host)
                    val baseline = list.firstOrNull { it.normalizedHost == currentHost && it.isPinnedBaseline }
                        ?: list.filter { it.normalizedHost == currentHost }.getOrNull(1)
                    val comparison = baseline?.let { BaselineComparator.compare(state, it) } ?: state.baselineComparison
                    state.copy(
                        traceHistory = list,
                        baselineComparison = comparison
                    )
                }
            }
        }
    }

    private fun persistTraceHistoryAndComputeBaseline() {
        val snapshotState = _uiState.value
        val entity = BaselineComparator.buildSnapshotEntity(snapshotState) ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val existingBaseline = historyRepository.findBaselineForHost(entity.normalizedHost)
            val comparison = existingBaseline?.let { BaselineComparator.compareSnapshots(entity, it) }
            historyRepository.saveSnapshot(entity)
            _uiState.update { it.copy(baselineComparison = comparison) }
        }
    }

    fun pinHistoryAsBaseline(entity: TraceHistoryEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            historyRepository.pinBaseline(entity.id, entity.normalizedHost)
            val currentComparison = BaselineComparator.compare(_uiState.value, entity)
            if (currentComparison != null) {
                _uiState.update { it.copy(baselineComparison = currentComparison) }
            }
        }
    }

    fun deleteHistoryEntry(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            historyRepository.deleteSnapshot(id)
        }
    }

    fun clearAllTraceHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            historyRepository.clearHistory()
            _uiState.update { it.copy(baselineComparison = null) }
        }
    }

    fun rerunFromHistory(entity: TraceHistoryEntity) {
        startTrace(entity.targetInput)
        selectTab(VisualizationTab.HOME)
    }

    // 2. Real-Time Latency Monitor & Bufferbloat Test
    fun toggleLiveChartMonitor(enabled: Boolean) {
        _uiState.update { it.copy(isLiveChartMonitoring = enabled) }
        liveChartJob?.cancel()
        if (enabled) {
            liveChartJob = viewModelScope.launch {
                while (isActive && _uiState.value.isLiveChartMonitoring) {
                    val s = _uiState.value
                    val targetHost = s.dns?.primaryIp?.takeIf { it.isNotBlank() }
                        ?: TermuxBridge.normalizeHostOrIp(s.targetInput).ifBlank { "8.8.8.8" }
                    val port = s.transport?.port ?: s.dns?.port ?: 443
                    val gwIp = s.telemetry.gatewayIp
                    val sample = latencyMonitorEngine.probeSample(
                        index = nextLiveSampleIndex++,
                        targetHost = targetHost,
                        targetPort = port,
                        gatewayIp = gwIp
                    )
                    _uiState.update { curr ->
                        curr.copy(
                            liveLatencySamples = (curr.liveLatencySamples + sample).takeLast(36)
                        )
                    }
                    delay(1200L)
                }
            }
        }
    }

    fun clearLiveChartSamples() {
        nextLiveSampleIndex = 1
        _uiState.update { it.copy(liveLatencySamples = emptyList()) }
    }

    fun runBufferbloatTest() {
        if (_uiState.value.isRunningBufferbloat) return
        bufferbloatJob?.cancel()
        val s = _uiState.value
        val host = s.dns?.host?.takeIf { it.isNotBlank() }
            ?: TermuxBridge.normalizeHostOrIp(s.targetInput).ifBlank { "1.1.1.1" }
        val port = s.transport?.port ?: s.dns?.port ?: 443
        _uiState.update {
            it.copy(
                isRunningBufferbloat = true,
                bufferbloatProgress = 5,
                bufferbloatStatus = "Iniciando teste de Bufferbloat..."
            )
        }
        bufferbloatJob = viewModelScope.launch {
            try {
                val report = latencyMonitorEngine.runBufferbloatTest(host, port) { pct, msg ->
                    _uiState.update {
                        it.copy(
                            bufferbloatProgress = pct,
                            bufferbloatStatus = msg
                        )
                    }
                }
                _uiState.update {
                    it.copy(
                        isRunningBufferbloat = false,
                        bufferbloatProgress = 100,
                        bufferbloatStatus = "Teste concluído: Nota ${report.grade.code}",
                        bufferbloatReport = report
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRunningBufferbloat = false,
                        bufferbloatStatus = "Erro no teste: ${e.message ?: "falha de rede"}"
                    )
                }
            }
        }
    }

    // 3. Advanced DNS Records (DoH) & IPv6 Dual-Stack Audit
    fun runAdvancedDnsAudit(overrideTarget: String? = null) {
        if (_uiState.value.isRunningAdvancedDns) return
        advancedDnsJob?.cancel()
        val rawTarget = overrideTarget?.takeIf { it.isNotBlank() } ?: _uiState.value.targetInput
        val port = _uiState.value.transport?.port ?: _uiState.value.dns?.port ?: 443
        _uiState.update { it.copy(isRunningAdvancedDns = true) }
        advancedDnsJob = viewModelScope.launch {
            try {
                val report = advancedDnsEngine.runAudit(rawTarget, port)
                _uiState.update {
                    it.copy(
                        isRunningAdvancedDns = false,
                        advancedDnsReport = report
                    )
                }
            } catch (e: Exception) {
                DiagnosticLogger.error("DNS", "Falha na auditoria DNS/IPv6", e)
                _uiState.update { it.copy(isRunningAdvancedDns = false) }
            }
        }
    }

    // 4. NetTools Pro, Reports, Security Occurrences & Preferences
    private fun observePreferencesAndStores() {
        viewModelScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                _uiState.update { it.copy(appPreferences = prefs) }
            }
        }
        viewModelScope.launch {
            securityOccurrenceRepository.allOccurrences.collect { list ->
                _uiState.update { it.copy(securityOccurrences = list) }
            }
        }
        viewModelScope.launch {
            savedReportRepository.allReports.collect { list ->
                _uiState.update { it.copy(savedReports = list) }
            }
        }
    }

    fun selectNetToolSection(section: NetToolSection) {
        _uiState.update { it.copy(netToolsState = it.netToolsState.copy(activeSection = section)) }
        if (section == NetToolSection.DHCP && _uiState.value.netToolsState.dhcpResult == null) {
            refreshDhcpDiagnostics()
        }
    }

    fun updateSubnetInput(value: String) {
        _uiState.update { it.copy(netToolsState = it.netToolsState.copy(subnetInput = value, subnetError = null)) }
    }

    fun updateIpv6Input(value: String) {
        _uiState.update { it.copy(netToolsState = it.netToolsState.copy(ipv6Input = value, subnetError = null)) }
    }

    fun calculateSubnetAndIpv6() {
        val current = _uiState.value.netToolsState
        val v4 = SubnetCalculatorEngine.calculateIpv4Subnet(current.subnetInput)
        val v6 = if (current.ipv6Input.isNotBlank()) SubnetCalculatorEngine.analyzeIpv6(current.ipv6Input) else null
        val err = v4.exceptionOrNull()?.message ?: v6?.exceptionOrNull()?.message
        _uiState.update {
            it.copy(
                netToolsState = it.netToolsState.copy(
                    subnetResult = v4.getOrNull(),
                    ipv6Result = v6?.getOrNull(),
                    subnetError = err
                )
            )
        }
    }

    fun updateWhoisQuery(value: String) {
        _uiState.update { it.copy(netToolsState = it.netToolsState.copy(whoisQuery = value)) }
    }

    fun runWhoisLookup() {
        if (!_uiState.value.appPreferences.externalLookupsConsent) {
            _uiState.update {
                it.copy(
                    netToolsState = it.netToolsState.copy(
                        whoisResult = com.example.model.WhoisRdapResult(
                            query = it.netToolsState.whoisQuery.ifBlank { it.targetInput },
                            source = "Privacidade",
                            entityName = "Consulta bloqueada",
                            handle = "",
                            asn = "",
                            country = "",
                            registrar = "",
                            statusList = emptyList(),
                            abuseContact = "",
                            nameservers = emptyList(),
                            registrationDate = "",
                            expirationDate = "",
                            networkRange = "",
                            rawExcerpt = "",
                            fetchedAtLabel = "",
                            errorMessage = "Consultas externas desativadas nas Preferências.",
                            recommendation = "Ative 'Consultas externas (RDAP/Geo/DoH)' em Relatórios & Preferências."
                        )
                    )
                )
            }
            return
        }
        val query = _uiState.value.netToolsState.whoisQuery.ifBlank { _uiState.value.targetInput }
        _uiState.update { it.copy(netToolsState = it.netToolsState.copy(isRunningWhois = true, whoisQuery = query)) }
        viewModelScope.launch {
            val result = netToolsEngine.runWhoisRdap(query)
            _uiState.update { it.copy(netToolsState = it.netToolsState.copy(isRunningWhois = false, whoisResult = result)) }
        }
    }

    fun updateMtuTarget(value: String) {
        _uiState.update { it.copy(netToolsState = it.netToolsState.copy(mtuTarget = value)) }
    }

    fun runMtuTest() {
        val target = _uiState.value.netToolsState.mtuTarget.ifBlank { "1.1.1.1" }
        _uiState.update { it.copy(netToolsState = it.netToolsState.copy(isRunningMtu = true)) }
        viewModelScope.launch {
            val result = netToolsEngine.runMtuTest(target)
            _uiState.update { it.copy(netToolsState = it.netToolsState.copy(isRunningMtu = false, mtuResult = result)) }
        }
    }

    fun updateTcpTarget(value: String) {
        _uiState.update { it.copy(netToolsState = it.netToolsState.copy(tcpTarget = value)) }
    }

    fun updateTcpPorts(value: String) {
        _uiState.update { it.copy(netToolsState = it.netToolsState.copy(tcpPortsInput = value)) }
    }

    fun runTcpDiagnostics() {
        val nt = _uiState.value.netToolsState
        _uiState.update { it.copy(netToolsState = it.netToolsState.copy(isRunningTcp = true)) }
        viewModelScope.launch {
            val result = netToolsEngine.runTcpDiagnostics(nt.tcpTarget, nt.tcpPortsInput)
            _uiState.update { it.copy(netToolsState = it.netToolsState.copy(isRunningTcp = false, tcpResult = result)) }
        }
    }

    fun refreshDhcpDiagnostics() {
        _uiState.update { it.copy(netToolsState = it.netToolsState.copy(isRefreshingDhcp = true)) }
        viewModelScope.launch {
            val result = netToolsEngine.readDhcpAndLinkDiagnostics()
            _uiState.update { it.copy(netToolsState = it.netToolsState.copy(isRefreshingDhcp = false, dhcpResult = result)) }
        }
    }

    fun exportReport(format: ReportFormat) {
        if (_uiState.value.isExportingReport) return
        val snapshot = _uiState.value
        _uiState.update { it.copy(isExportingReport = true, lastReportStatus = "Gerando ${format.label}...") }
        viewModelScope.launch {
            val res = reportExportEngine.exportReport(snapshot, format, snapshot.appPreferences.includeLogsInReports)
            res.onSuccess { summary ->
                withContext(Dispatchers.IO) {
                    savedReportRepository.record(
                        SavedReportEntity(
                            fileName = summary.fileName,
                            absolutePath = summary.absolutePath,
                            formatLabel = summary.format.label,
                            targetHost = summary.targetHost,
                            sizeBytes = summary.sizeBytes,
                            timestampMs = summary.createdAtMs
                        )
                    )
                }
                _uiState.update {
                    it.copy(
                        isExportingReport = false,
                        lastReportStatus = "Relatório ${format.label} salvo: ${summary.fileName}"
                    )
                }
                reportExportEngine.shareReport(summary)
            }.onFailure { err ->
                DiagnosticLogger.error("REPORT", "Falha ao exportar relatório ${format.label}", err)
                _uiState.update {
                    it.copy(
                        isExportingReport = false,
                        lastReportStatus = "Erro ao exportar ${format.label}: ${err.message}"
                    )
                }
            }
        }
    }

    fun shareSavedReport(entity: SavedReportEntity) {
        val format = ReportFormat.entries.firstOrNull { it.label == entity.formatLabel } ?: ReportFormat.PDF
        reportExportEngine.shareReport(
            com.example.model.ExportedReportSummary(
                fileName = entity.fileName,
                absolutePath = entity.absolutePath,
                format = format,
                sizeBytes = entity.sizeBytes,
                createdAtMs = entity.timestampMs,
                targetHost = entity.targetHost
            )
        ).onFailure { err ->
            _uiState.update { it.copy(lastReportStatus = "Arquivo não encontrado ou indisponível: ${err.message}") }
        }
    }

    fun deleteSavedReport(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { savedReportRepository.delete(id) }
    }

    fun clearSecurityOccurrences() {
        viewModelScope.launch(Dispatchers.IO) { securityOccurrenceRepository.clearAll() }
    }

    fun changeThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun toggleExternalLookupsConsent(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setExternalLookupsConsent(enabled) }
    }

    fun toggleIncludeLogsInReports(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setIncludeLogsInReports(enabled) }
    }

    fun clearDiagnosticLogs() {
        DiagnosticLogger.clear()
    }

    // 5. Intrusion Detection, LAN Monitoring & Alert Notifications
    fun toggleNetworkAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setNetworkAlertsEnabled(enabled) }
        if (!enabled) {
            intrusionScanJob?.cancel()
            _uiState.update {
                it.copy(
                    intrusionMonitorState = it.intrusionMonitorState.copy(
                        isScanning = false,
                        statusMessage = "Avisos desativados pelo usuário."
                    )
                )
            }
        } else {
            runIntrusionScan()
        }
    }

    fun toggleNotifyNewDevices(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setNotifyNewDevices(enabled) }
    }

    fun toggleNotifyUnauthorizedRouter(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setNotifyUnauthorizedRouter(enabled) }
    }

    fun toggleNotifyCyberAttacks(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setNotifyCyberAttacks(enabled) }
    }

    fun sendTestSecurityNotification() {
        val posted = alertNotifier.postDeliveryTestNotification()
        _uiState.update {
            it.copy(
                intrusionMonitorState = it.intrusionMonitorState.copy(
                    statusMessage = if (posted) {
                        "Notificação de teste enviada ao sistema."
                    } else {
                        "Permissão de notificações não concedida nas configurações do Android."
                    }
                )
            )
        }
    }

    fun toggleTrustLanDevice(device: com.example.model.DiscoveredLanDevice) {
        viewModelScope.launch {
            val current = _uiState.value.appPreferences.trustedDeviceKeys.toMutableSet()
            val key = device.trustKey
            val nowTrusted = if (current.contains(key) || current.contains(device.ip)) {
                current.remove(key)
                current.remove(device.ip)
                false
            } else {
                current.add(key)
                true
            }
            preferencesRepository.setTrustedDeviceKeys(current)
            _uiState.update { st ->
                val updatedDevices = st.intrusionMonitorState.discoveredDevices.map { d ->
                    if (d.ip == device.ip) d.copy(isTrusted = nowTrusted) else d
                }
                val updatedAlerts = if (nowTrusted) {
                    st.intrusionMonitorState.alerts.filterNot {
                        it.category == com.example.model.NetworkAlertCategory.NEW_DEVICE && it.attackerIp == device.ip
                    }
                } else {
                    st.intrusionMonitorState.alerts
                }
                st.copy(
                    intrusionMonitorState = st.intrusionMonitorState.copy(
                        discoveredDevices = updatedDevices,
                        alerts = updatedAlerts
                    )
                )
            }
        }
    }

    fun resetGatewayBaseline() {
        viewModelScope.launch {
            val currentGwMac = _uiState.value.intrusionMonitorState.discoveredDevices
                .firstOrNull { it.isGateway && it.mac.contains(":") }?.mac.orEmpty()
            preferencesRepository.setGatewayBaselineMac(currentGwMac)
            _uiState.update {
                it.copy(
                    intrusionMonitorState = it.intrusionMonitorState.copy(
                        statusMessage = if (currentGwMac.isNotBlank()) {
                            "Baseline do roteador atualizado para $currentGwMac."
                        } else {
                            "Baseline do roteador limpo."
                        }
                    )
                )
            }
        }
    }

    fun runIntrusionScan() {
        if (_uiState.value.intrusionMonitorState.isScanning) return
        intrusionScanJob?.cancel()
        val snapshot = _uiState.value
        val prefs = snapshot.appPreferences
        _uiState.update {
            it.copy(
                intrusionMonitorState = it.intrusionMonitorState.copy(
                    isScanning = true,
                    statusMessage = "Verificando roteador, tabela ARP/vizinhos e dispositivos LAN..."
                )
            )
        }
        intrusionScanJob = viewModelScope.launch {
            try {
                val result = intrusionEngine.scanNetworkForIntrusions(
                    telemetry = snapshot.telemetry,
                    trustedKeys = prefs.trustedDeviceKeys,
                    gatewayBaselineMac = prefs.gatewayBaselineMac,
                    enableNewDeviceAlerts = prefs.notifyNewDevices,
                    enableRouterAlerts = prefs.notifyUnauthorizedRouter,
                    enableAttackAlerts = prefs.notifyCyberAttacks
                )
                // Save initial gateway MAC baseline automatically if not set yet
                if (prefs.gatewayBaselineMac.isBlank() && result.detectedGatewayMac.isNotBlank()) {
                    preferencesRepository.setGatewayBaselineMac(result.detectedGatewayMac)
                }

                _uiState.update {
                    it.copy(
                        intrusionMonitorState = it.intrusionMonitorState.copy(
                            isScanning = false,
                            lastScanLabel = result.scannedAtLabel,
                            arpReadable = result.arpReadable,
                            arpRestrictionNote = result.arpRestrictionNote,
                            discoveredDevices = result.devices,
                            alerts = result.alerts,
                            statusMessage = result.statusMessage
                        )
                    )
                }

                // Dispatch real system notifications only when master alerts enabled & deduplicated
                if (_uiState.value.appPreferences.networkAlertsEnabled && result.alerts.isNotEmpty()) {
                    val freshAlerts = result.alerts.filter { notifiedAlertIds.add(it.id) }
                    freshAlerts.take(3).forEach { alert ->
                        alertNotifier.postSecurityAlert(alert)
                    }
                    if (_uiState.value.appPreferences.autoSaveSecurityOccurrences && freshAlerts.isNotEmpty()) {
                        val entities = freshAlerts.map { a ->
                            SecurityOccurrenceEntity(
                                targetHost = a.attackerIp,
                                title = a.title,
                                severityLabel = a.severity.label,
                                directionLabel = a.category.label,
                                layerLabel = "Rede Local / IDS",
                                evidence = "Horário: ${a.detectedAtLabel} • IP: ${a.attackerIp} • MAC: ${a.attackerMac} • ${a.evidence}",
                                mitigation = a.recommendation,
                                riskScore = if (a.severity == com.example.model.SecuritySeverity.CRITICAL) 95 else 72
                            )
                        }
                        viewModelScope.launch(Dispatchers.IO) {
                            securityOccurrenceRepository.record(entities)
                        }
                    }
                }
            } catch (e: Exception) {
                DiagnosticLogger.error("IDS", "Erro na verificação de intrusão", e)
                _uiState.update {
                    it.copy(
                        intrusionMonitorState = it.intrusionMonitorState.copy(
                            isScanning = false,
                            statusMessage = "Erro ao verificar rede: ${e.message ?: "tente novamente"}"
                        )
                    )
                }
            }
        }
    }
}
