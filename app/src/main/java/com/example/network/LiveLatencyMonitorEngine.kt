package com.example.network

import com.example.model.BufferbloatGrade
import com.example.model.BufferbloatReport
import com.example.model.LiveLatencySample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

class LiveLatencyMonitorEngine {

    private val loadClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun probeSample(
        index: Int,
        targetHost: String,
        targetPort: Int,
        gatewayIp: String
    ): LiveLatencySample = withContext(Dispatchers.IO) {
        coroutineScope {
            val gwDeferred = async {
                if (gatewayIp.isBlank()) null else probeGatewayLatencyMs(gatewayIp)
            }
            val targetDeferred = async {
                probeTcpLatencyMs(targetHost, targetPort, timeoutMs = 1500)
            }
            val gwMs = gwDeferred.await()
            val tMs = targetDeferred.await()
            val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            LiveLatencySample(
                index = index,
                timestampLabel = ts,
                gatewayMs = gwMs,
                targetMs = tMs,
                targetLost = (tMs == null)
            )
        }
    }

    suspend fun runBufferbloatTest(
        targetHost: String,
        targetPort: Int,
        onProgress: suspend (Int, String) -> Unit
    ): BufferbloatReport = withContext(Dispatchers.IO) {
        val cleanHost = TermuxBridge.normalizeHostOrIp(targetHost).ifBlank { "1.1.1.1" }
        val resolvedIp = runCatching { InetAddress.getByName(cleanHost).hostAddress }.getOrNull() ?: cleanHost

        // Phase 1: Idle baseline latency
        onProgress(15, "Medindo latência em repouso (sem carga)...")
        val idleSamples = mutableListOf<Double>()
        repeat(6) {
            probeTcpLatencyMs(resolvedIp, targetPort, timeoutMs = 1400)?.let { idleSamples.add(it) }
            delay(160L)
        }
        val idleAvg = if (idleSamples.isNotEmpty()) idleSamples.average() else 25.0
        val idleJitter = computeJitterMs(idleSamples)

        // Phase 2: Generate real concurrent download load while measuring RTT probes
        onProgress(45, "Gerando carga HTTP controlada e medindo fila do roteador...")
        val loadedSamples = mutableListOf<Double>()
        var totalBytesDownloaded = 0L
        val loadStartNs = System.nanoTime()

        coroutineScope {
            val loader1 = async { downloadLoadBurst("https://speed.cloudflare.com/__down?bytes=1800000", maxMs = 3500L) }
            val loader2 = async {
                val fallbackUrl = "https://$cleanHost/"
                downloadLoadBurst("https://speed.cloudflare.com/__down?bytes=1200000", fallbackUrl = fallbackUrl, maxMs = 3500L)
            }

            repeat(9) { step ->
                delay(320L)
                onProgress(45 + ((step + 1) * 5), "Sondando latência sob carga (${step + 1}/9)...")
                probeTcpLatencyMs(resolvedIp, targetPort, timeoutMs = 1800)?.let {
                    loadedSamples.add(it)
                }
            }

            totalBytesDownloaded = loader1.await() + loader2.await()
        }

        val elapsedSec = ((System.nanoTime() - loadStartNs) / 1_000_000_000.0).coerceAtLeast(0.4)
        val mbps = (totalBytesDownloaded * 8.0) / (elapsedSec * 1_000_000.0)

        val effectiveLoaded = if (loadedSamples.isNotEmpty()) loadedSamples else idleSamples
        val loadedAvg = if (effectiveLoaded.isNotEmpty()) effectiveLoaded.average() else idleAvg
        val loadedMax = effectiveLoaded.maxOrNull() ?: loadedAvg
        val bloatDelta = (loadedAvg - idleAvg).coerceAtLeast(0.0)
        val grade = classifyBufferbloatGrade(bloatDelta)
        val nowLabel = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

        onProgress(100, "Teste de Bufferbloat concluído (${grade.code}).")
        BufferbloatReport(
            targetHost = cleanHost,
            idleAvgMs = idleAvg,
            idleJitterMs = idleJitter,
            loadedAvgMs = loadedAvg,
            loadedMaxMs = loadedMax,
            bloatDeltaMs = bloatDelta,
            estimatedThroughputMbps = mbps,
            grade = grade,
            idleSamplesMs = idleSamples,
            loadedSamplesMs = effectiveLoaded,
            measuredAtLabel = nowLabel
        )
    }

    private fun downloadLoadBurst(
        primaryUrl: String,
        fallbackUrl: String? = null,
        maxMs: Long
    ): Long {
        val urls = listOfNotNull(primaryUrl, fallbackUrl)
        val deadline = System.currentTimeMillis() + maxMs
        var totalBytes = 0L
        for (url in urls) {
            if (System.currentTimeMillis() >= deadline) break
            val bytes = runCatching {
                val req = Request.Builder().url(url).header("Cache-Control", "no-store").build()
                loadClient.newCall(req).execute().use { resp ->
                    val stream = resp.body?.byteStream() ?: return@use 0L
                    val buf = ByteArray(16 * 1024)
                    var readSum = 0L
                    while (System.currentTimeMillis() < deadline) {
                        val n = stream.read(buf)
                        if (n <= 0) break
                        readSum += n
                    }
                    readSum
                }
            }.getOrDefault(0L)
            totalBytes += bytes
            if (bytes > 0L) break
        }
        return totalBytes
    }

    private fun probeTcpLatencyMs(hostOrIp: String, port: Int, timeoutMs: Int): Double? {
        val targetPort = if (port in 1..65535) port else 443
        return runCatching {
            val start = System.nanoTime()
            Socket().use { socket ->
                socket.connect(InetSocketAddress(hostOrIp, targetPort), timeoutMs)
            }
            (System.nanoTime() - start) / 1_000_000.0
        }.getOrNull()
    }

    private fun probeGatewayLatencyMs(gatewayIp: String): Double? {
        val pingMs = runCatching {
            val proc = ProcessBuilder("ping", "-c", "1", "-W", "1", gatewayIp)
                .redirectErrorStream(true)
                .start()
            val out = BufferedReader(InputStreamReader(proc.inputStream)).use { it.readText() }
            proc.waitFor(1200, TimeUnit.MILLISECONDS)
            Regex("time=([0-9.]+)\\s*ms", RegexOption.IGNORE_CASE)
                .find(out)?.groupValues?.get(1)?.toDoubleOrNull()
        }.getOrNull()
        if (pingMs != null) return pingMs

        for (port in listOf(80, 443, 53)) {
            val tcp = probeTcpLatencyMs(gatewayIp, port, timeoutMs = 450)
            if (tcp != null) return tcp
        }
        return null
    }

    companion object {
        fun computeJitterMs(samples: List<Double>): Double {
            if (samples.size < 2) return 0.0
            var diffSum = 0.0
            for (i in 1 until samples.size) {
                diffSum += abs(samples[i] - samples[i - 1])
            }
            return diffSum / (samples.size - 1).toDouble()
        }

        fun classifyBufferbloatGrade(bloatDeltaMs: Double): BufferbloatGrade {
            return when {
                bloatDeltaMs < 5.0 -> BufferbloatGrade.A_PLUS
                bloatDeltaMs < 30.0 -> BufferbloatGrade.A
                bloatDeltaMs < 60.0 -> BufferbloatGrade.B
                bloatDeltaMs < 200.0 -> BufferbloatGrade.C
                bloatDeltaMs < 400.0 -> BufferbloatGrade.D
                else -> BufferbloatGrade.F
            }
        }
    }
}
