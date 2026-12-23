package com.example.network

import com.example.data.TraceHistoryEntity
import com.example.model.BaselineComparison
import com.example.model.BaselineDeltaStatus
import com.example.model.TraceSessionState
import java.util.Locale
import kotlin.math.roundToInt

object BaselineComparator {

    fun normalizeHost(targetInput: String, dnsHost: String? = null): String {
        val raw = dnsHost?.takeIf { it.isNotBlank() } ?: targetInput
        return TermuxBridge.normalizeHostOrIp(raw).lowercase(Locale.US)
    }

    fun buildSnapshotEntity(
        state: TraceSessionState,
        isPinnedBaseline: Boolean = false
    ): TraceHistoryEntity? {
        val hops = state.visibleHops
        val destIp = state.dns?.primaryIp?.takeIf { it.isNotBlank() }
            ?: hops.lastOrNull()?.ip?.takeIf { it.isNotBlank() }
            ?: return null

        val destRtt = hops.lastOrNull { it.isDestination }?.rttMs
            ?: hops.mapNotNull { it.rttMs }.lastOrNull()
            ?: state.transport?.tcpHandshakeMs?.toDouble()
            ?: 0.0

        val gatewayHop = hops.firstOrNull { !it.isOrigin && !it.isDestination }
        val gatewayMs = state.securityAudit?.gatewayAvgMs ?: gatewayHop?.rttMs
        val asnPath = hops.mapNotNull { it.geo?.asn?.takeIf { asn -> asn.isNotBlank() } }
            .distinct()
            .joinToString(" → ")
            .ifBlank { "Sem ASN" }
        val hopIpsCsv = hops.joinToString(",") { it.ip }

        return TraceHistoryEntity(
            targetInput = state.targetInput,
            normalizedHost = normalizeHost(state.targetInput, state.dns?.host),
            resolvedIp = destIp,
            hopCount = hops.size.coerceAtLeast(1),
            avgLatencyMs = destRtt,
            gatewayLatencyMs = gatewayMs,
            gatewayIp = state.telemetry.gatewayIp,
            dnsServerIp = state.dns?.dnsServerIp?.ifBlank { state.telemetry.systemDnsIps.firstOrNull().orEmpty() }.orEmpty(),
            httpStatusCode = state.transport?.httpStatusCode,
            riskScore = state.securityAudit?.riskScore ?: 0,
            wifiSsid = state.telemetry.wifiSsid,
            asnPathSummary = asnPath,
            hopIpsCsv = hopIpsCsv,
            isPinnedBaseline = isPinnedBaseline
        )
    }

    fun compare(
        current: TraceSessionState,
        baseline: TraceHistoryEntity
    ): BaselineComparison? {
        val currentSnapshot = buildSnapshotEntity(current) ?: return null
        return compareSnapshots(currentSnapshot, baseline)
    }

    fun compareSnapshots(
        current: TraceHistoryEntity,
        baseline: TraceHistoryEntity
    ): BaselineComparison {
        val deltaMs = current.avgLatencyMs - baseline.avgLatencyMs
        val deltaPct = if (baseline.avgLatencyMs > 0.1) {
            ((deltaMs / baseline.avgLatencyMs) * 100.0).roundToInt()
        } else {
            0
        }
        val ipChanged = baseline.resolvedIp.isNotBlank() &&
            current.resolvedIp.isNotBlank() &&
            baseline.resolvedIp != current.resolvedIp
        val hopsChanged = kotlin.math.abs(current.hopCount - baseline.hopCount) >= 2
        val asnChanged = baseline.asnPathSummary != "Sem ASN" &&
            current.asnPathSummary != "Sem ASN" &&
            baseline.asnPathSummary != current.asnPathSummary

        val status = when {
            ipChanged || asnChanged -> BaselineDeltaStatus.CHANGED
            deltaMs >= 25.0 || deltaPct >= 35 || (current.riskScore - baseline.riskScore >= 20) -> BaselineDeltaStatus.DEGRADED
            deltaMs <= -10.0 || deltaPct <= -20 -> BaselineDeltaStatus.IMPROVED
            else -> BaselineDeltaStatus.STABLE
        }

        val summary = buildString {
            when (status) {
                BaselineDeltaStatus.CHANGED -> {
                    if (ipChanged) append("IP mudou (${baseline.resolvedIp} → ${current.resolvedIp}). ")
                    if (asnChanged) append("Caminho ASN alterado (${baseline.asnPathSummary} → ${current.asnPathSummary}). ")
                }
                BaselineDeltaStatus.DEGRADED -> {
                    append("Latência piorou em +${String.format(Locale.US, "%.1f", deltaMs)} ms (+$deltaPct%) frente à linha de base.")
                }
                BaselineDeltaStatus.IMPROVED -> {
                    append("Latência melhorou ${String.format(Locale.US, "%.1f", kotlin.math.abs(deltaMs))} ms ($deltaPct%) frente à linha de base.")
                }
                BaselineDeltaStatus.STABLE -> {
                    append("Rota e latência consistentes com a linha de base (${String.format(Locale.US, "%+.1f", deltaMs)} ms).")
                }
            }
            if (hopsChanged) {
                append(" Saltos: ${baseline.hopCount} → ${current.hopCount}.")
            }
        }.trim()

        return BaselineComparison(
            baselineTimestampMs = baseline.timestampMs,
            baselineLatencyMs = baseline.avgLatencyMs,
            currentLatencyMs = current.avgLatencyMs,
            latencyDeltaMs = deltaMs,
            latencyDeltaPercent = deltaPct,
            baselineGatewayMs = baseline.gatewayLatencyMs,
            currentGatewayMs = current.gatewayLatencyMs,
            baselineIp = baseline.resolvedIp,
            currentIp = current.resolvedIp,
            ipChanged = ipChanged,
            baselineHopCount = baseline.hopCount,
            currentHopCount = current.hopCount,
            hopsChanged = hopsChanged,
            baselineAsnPath = baseline.asnPathSummary,
            currentAsnPath = current.asnPathSummary,
            asnChanged = asnChanged,
            baselineRiskScore = baseline.riskScore,
            currentRiskScore = current.riskScore,
            status = status,
            summary = summary
        )
    }
}
