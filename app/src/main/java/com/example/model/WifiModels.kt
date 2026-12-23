package com.example.model

enum class WifiBand(val label: String) {
    BAND_2_4_GHZ("2.4 GHz"),
    BAND_5_GHZ("5 GHz"),
    BAND_6_GHZ("6 GHz")
}

enum class WifiDashboardSubTab(val label: String) {
    OVERVIEW_CHANNELS("Canais & Resumo"),
    NEARBY_SIGNALS("Sinais Wi-Fi"),
    CONNECTED_DEVICES("Conectados")
}

data class ScannedWifiNetwork(
    val ssid: String,
    val bssid: String,
    val vendor: String,
    val rssiDbm: Int,
    val signalPercent: Int,
    val frequencyMhz: Int,
    val channel: Int,
    val band: WifiBand,
    val channelWidthMhz: Int,
    val security: String,
    val isConnected: Boolean = false,
    val qualityLabel: String = "Bom"
)

data class WifiChannelScore(
    val channel: Int,
    val frequencyMhz: Int,
    val band: WifiBand,
    val directNetworkCount: Int,
    val interferenceScore: Int,
    val strongestRssiDbm: Int?,
    val isCurrentChannel: Boolean = false,
    val isRecommended: Boolean = false
)

data class ConnectedWifiSummary(
    val ssid: String,
    val bssid: String,
    val rssiDbm: Int,
    val signalPercent: Int,
    val qualityLabel: String,
    val frequencyMhz: Int,
    val channel: Int,
    val band: WifiBand,
    val linkSpeedMbps: Int,
    val wifiStandardLabel: String,
    val localIp: String,
    val gatewayIp: String,
    val subnetCidr: String
)

data class LanConnectedDevice(
    val ip: String,
    val mac: String = "",
    val vendor: String = "",
    val hostname: String = "",
    val deviceRoleGuess: String = "Dispositivo Conectado",
    val latencyMs: Long? = null,
    val discoverySource: String = "LAN",
    val isThisDevice: Boolean = false,
    val isGateway: Boolean = false
)

data class WifiAnalysisReport(
    val wifiEnabled: Boolean = true,
    val isConnectedToWifi: Boolean = false,
    val locationPermissionGranted: Boolean = false,
    val connectedWifi: ConnectedWifiSummary? = null,
    val nearbyNetworks: List<ScannedWifiNetwork> = emptyList(),
    val bestSignalNetwork: ScannedWifiNetwork? = null,
    val channelScores24: List<WifiChannelScore> = emptyList(),
    val channelScores5: List<WifiChannelScore> = emptyList(),
    val bestChannel24: WifiChannelScore? = null,
    val bestChannel5: WifiChannelScore? = null,
    val lanDevices: List<LanConnectedDevice> = emptyList(),
    val estimatedPeopleCount: Int = 0,
    val totalActiveDevicesCount: Int = 0,
    val channelRecommendationText: String = "",
    val scanTimestampLabel: String = "",
    val discoveryNote: String = ""
)
