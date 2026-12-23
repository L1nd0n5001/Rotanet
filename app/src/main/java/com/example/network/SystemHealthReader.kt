package com.example.network

import android.app.ActivityManager
import android.content.Context
import android.os.Environment
import android.os.StatFs
import com.example.model.TraceSessionState
import kotlin.math.roundToInt

data class SystemHealthSnapshot(
    val networkHealthPercent: Int,
    val ramUsagePercent: Int,
    val storageUsagePercent: Int,
    val linkSignalPercent: Int,
    val activeAlertCount: Int,
    val criticalAlertCount: Int,
    val nodesUpCount: Int,
    val nodesTotalCount: Int,
    val nodesDegradedCount: Int,
    val forecastHeadline: String,
    val forecastSummary: String,
    val isAtRisk: Boolean
)

object SystemHealthReader {

    fun capture(context: Context, state: TraceSessionState): SystemHealthSnapshot {
        val ramPct = readRamUsagePercent(context)
        val diskPct = readStorageUsagePercent()

        val hops = state.visibleHops
        val totalNodes = if (hops.isNotEmpty()) hops.size else 1
        val estimatedNodes = hops.count { !it.isRealIcmp }
        val activeNodes = if (hops.isNotEmpty()) hops.count { it.isOrigin || it.isDestination || it.isRealIcmp } else {
            if (state.telemetry.localIp != "127.0.0.1") 1 else 0
        }

        val audit = state.securityAudit
        val activeAlerts = audit?.findings?.size ?: 0
        val criticalAlerts = audit?.findings?.count {
            it.severity == com.example.model.SecuritySeverity.CRITICAL ||
                it.severity == com.example.model.SecuritySeverity.HIGH
        } ?: 0

        val linkPct = computeLinkPercent(state)
        val lossPenalty = (audit?.packetLossPercent ?: 0) * 2
        val riskPenalty = ((audit?.riskScore ?: 0) * 0.65).roundToInt()
        val offlinePenalty = if (state.telemetry.connectionType.equals("Offline", true) ||
            state.telemetry.connectionType.equals("Desconhecida", true)
        ) 55 else 0
        val networkHealth = (100 - lossPenalty - riskPenalty - offlinePenalty).coerceIn(5, 100)

        val isAtRisk = criticalAlerts > 0 || networkHealth < 65 || (audit?.willBreakAnySystem == true)
        val headline = when {
            isAtRisk -> "$networkHealth% EM RISCO"
            activeAlerts > 0 -> "$networkHealth% ATENÇÃO"
            else -> "$networkHealth% OPERACIONAL"
        }
        val summary = when {
            state.isTracing -> "Coletando saltos em tempo real (${state.phase.label})."
            isAtRisk -> "Detectados $activeAlerts alerta(s) ($criticalAlerts crítico/alto). Revise a Central de Segurança."
            activeAlerts > 0 -> "Rede estável com $activeAlerts ponto(s) de atenção e ${hops.size} nó(s) mapeado(s)."
            hops.isNotEmpty() -> "Rota saudável com ${hops.size} componente(s) mapeado(s) e sem falhas críticas."
            else -> "Conectado via ${state.telemetry.connectionType}. Inicie um rastreamento para mapear a rota."
        }

        return SystemHealthSnapshot(
            networkHealthPercent = networkHealth,
            ramUsagePercent = ramPct,
            storageUsagePercent = diskPct,
            linkSignalPercent = linkPct,
            activeAlertCount = activeAlerts,
            criticalAlertCount = criticalAlerts,
            nodesUpCount = activeNodes,
            nodesTotalCount = totalNodes,
            nodesDegradedCount = estimatedNodes,
            forecastHeadline = headline,
            forecastSummary = summary,
            isAtRisk = isAtRisk
        )
    }

    private fun readRamUsagePercent(context: Context): Int {
        return runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return 0
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            if (info.totalMem <= 0L) 0
            else (((info.totalMem - info.availMem).toDouble() / info.totalMem) * 100.0).roundToInt().coerceIn(0, 100)
        }.getOrDefault(0)
    }

    private fun readStorageUsagePercent(): Int {
        return runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val total = stat.totalBytes
            val avail = stat.availableBytes
            if (total <= 0L) 0
            else (((total - avail).toDouble() / total) * 100.0).roundToInt().coerceIn(0, 100)
        }.getOrDefault(0)
    }

    private fun computeLinkPercent(state: TraceSessionState): Int {
        val rssi = state.wifiReport?.bestSignalNetwork?.rssiDbm
            ?: state.netToolsState.dhcpResult?.wifiRssiDbm
        if (rssi != null) {
            return ((rssi + 100) * 2).coerceIn(10, 100)
        }
        return when {
            state.telemetry.connectionType.contains("Wi-Fi", true) -> 85
            state.telemetry.connectionType.contains("Ethernet", true) -> 100
            state.telemetry.connectionType.contains("5G", true) || state.telemetry.connectionType.contains("4G", true) -> 76
            state.telemetry.connectionType.equals("Offline", true) -> 0
            else -> 65
        }
    }
}
