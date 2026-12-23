package com.example.network

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.core.DiagnosticLogger
import com.example.model.ExportedReportSummary
import com.example.model.ReportFormat
import com.example.model.TraceSessionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ReportExportEngine(private val context: Context) {

    suspend fun exportReport(
        state: TraceSessionState,
        format: ReportFormat,
        includeLogs: Boolean
    ): Result<ExportedReportSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val safeHost = TermuxBridge.normalizeHostOrIp(state.targetInput)
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "diagnostico" }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "RotaNet_${safeHost}_$stamp.${format.extension}"
            val outFile = File(reportsDir, fileName)

            when (format) {
                ReportFormat.JSON -> outFile.writeText(buildJsonReport(state, includeLogs), Charsets.UTF_8)
                ReportFormat.CSV -> outFile.writeText(buildCsvReport(state), Charsets.UTF_8)
                ReportFormat.PDF -> writePdfReport(outFile, state, includeLogs)
            }

            DiagnosticLogger.info("REPORT", "Relatório ${format.label} exportado: $fileName (${outFile.length()} B)")
            ExportedReportSummary(
                fileName = fileName,
                absolutePath = outFile.absolutePath,
                format = format,
                sizeBytes = outFile.length(),
                createdAtMs = System.currentTimeMillis(),
                targetHost = safeHost
            )
        }
    }

    fun shareReport(summary: ExportedReportSummary): Result<Unit> {
        return runCatching {
            val file = File(summary.absolutePath)
            require(file.exists()) { "Arquivo do relatório não encontrado." }
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = summary.format.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Relatório Técnico RotaNet — ${summary.targetHost}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "Compartilhar Relatório ${summary.format.label}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }

    fun buildJsonReport(state: TraceSessionState, includeLogs: Boolean): String {
        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date())
        val root = JSONObject()
        root.put("suite", "RotaNet Professional")
        root.put("generatedAt", nowIso)
        root.put("targetInput", state.targetInput)
        root.put("effectiveService", state.effectiveDestinationServiceName)

        root.put("telemetry", JSONObject().apply {
            put("device", state.telemetry.realDeviceName)
            put("connectionType", state.telemetry.connectionType)
            put("interface", state.telemetry.networkInterface)
            put("localIp", state.telemetry.localIp)
            put("publicIp", state.telemetry.publicIp)
            put("gatewayIp", state.telemetry.gatewayIp)
            put("gatewayDevice", state.telemetry.gatewayDeviceName)
            put("wifiSsid", state.telemetry.wifiSsid)
            put("dnsServers", JSONArray(state.telemetry.systemDnsIps))
        })

        state.dns?.let { dns ->
            root.put("dns", JSONObject().apply {
                put("host", dns.host)
                put("primaryIp", dns.primaryIp)
                put("durationMs", dns.durationMs)
                put("dnsServer", dns.dnsServerName)
                put("resolvedIps", JSONArray(dns.resolvedIps))
            })
        }

        state.transport?.let { tr ->
            root.put("transport", JSONObject().apply {
                put("protocol", tr.protocolLabel)
                put("port", tr.port)
                put("tcpHandshakeMs", tr.tcpHandshakeMs)
                put("tlsVersion", tr.tlsVersion)
                put("cipherSuite", tr.cipherSuite)
                put("certIssuer", tr.certIssuer)
                put("httpStatusCode", tr.httpStatusCode)
                put("serverHeader", tr.serverHeader)
            })
        }

        val hopsArr = JSONArray()
        state.visibleHops.forEach { hop ->
            hopsArr.put(JSONObject().apply {
                put("hopNumber", hop.hopNumber)
                put("ip", hop.ip)
                put("hostname", hop.hostname)
                put("realDeviceName", hop.realDeviceName)
                put("rttMs", hop.rttMs)
                put("isRealIcmp", hop.isRealIcmp)
                put("city", hop.geo?.city.orEmpty())
                put("country", hop.geo?.country.orEmpty())
                put("isp", hop.geo?.isp.orEmpty())
                put("asn", hop.geo?.asn.orEmpty())
            })
        }
        root.put("hops", hopsArr)

        state.securityAudit?.let { sec ->
            val findingsArr = JSONArray()
            sec.findings.forEach { f ->
                findingsArr.put(JSONObject().apply {
                    put("title", f.title)
                    put("severity", f.severity.label)
                    put("direction", f.direction.label)
                    put("layer", f.affectedLayer.label)
                    put("evidence", f.evidence)
                    put("mitigation", f.mitigation)
                })
            }
            root.put("security", JSONObject().apply {
                put("riskScore", sec.riskScore)
                put("status", sec.overallStatusLabel)
                put("packetLossPercent", sec.packetLossPercent)
                put("jitterMs", sec.jitterMs)
                put("dnsMatchesDoH", sec.dnsMatchesDoH)
                put("findings", findingsArr)
            })
        }

        state.bufferbloatReport?.let { bb ->
            root.put("bufferbloat", JSONObject().apply {
                put("grade", bb.grade.code)
                put("idleAvgMs", bb.idleAvgMs)
                put("loadedAvgMs", bb.loadedAvgMs)
                put("deltaMs", bb.bloatDeltaMs)
                put("throughputMbps", bb.estimatedThroughputMbps)
            })
        }

        val recs = buildRecommendations(state)
        root.put("recommendations", JSONArray(recs))

        if (includeLogs) {
            val logArr = JSONArray()
            DiagnosticLogger.entries.value.take(60).forEach { logArr.put(it.toPlainLine()) }
            root.put("diagnosticLogs", logArr)
        }
        return root.toString(2)
    }

    fun buildCsvReport(state: TraceSessionState): String {
        val sb = StringBuilder()
        sb.appendLine("section,index,ip,hostname,component,rtt_ms,real_icmp,isp,asn,location,detail")
        state.visibleHops.forEachIndexed { idx, hop ->
            sb.appendLine(
                listOf(
                    "HOP",
                    idx.toString(),
                    csvCell(hop.ip),
                    csvCell(hop.hostname),
                    csvCell(hop.realDeviceName),
                    hop.rttMs?.let { String.format(Locale.US, "%.2f", it) }.orEmpty(),
                    hop.isRealIcmp.toString(),
                    csvCell(hop.geo?.isp.orEmpty()),
                    csvCell(hop.geo?.asn.orEmpty()),
                    csvCell(hop.geo?.displayLocation.orEmpty()),
                    csvCell(hop.protocolUsed)
                ).joinToString(",")
            )
        }
        state.securityAudit?.findings?.forEachIndexed { idx, f ->
            sb.appendLine(
                listOf(
                    "SECURITY",
                    idx.toString(),
                    csvCell(f.targetDevice),
                    csvCell(f.severity.label),
                    csvCell(f.title),
                    "",
                    "",
                    csvCell(f.affectedLayer.label),
                    "",
                    csvCell(f.direction.label),
                    csvCell(f.mitigation)
                ).joinToString(",")
            )
        }
        buildRecommendations(state).forEachIndexed { idx, r ->
            sb.appendLine("RECOMMENDATION,$idx,,,,,,,,," + csvCell(r))
        }
        return sb.toString()
    }

    private fun writePdfReport(outFile: File, state: TraceSessionState, includeLogs: Boolean) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 48f

        val titlePaint = Paint().apply {
            color = Color.parseColor("#0B1324")
            textSize = 18f
            isFakeBoldText = true
        }
        val sectionPaint = Paint().apply {
            color = Color.parseColor("#0891B2")
            textSize = 12f
            isFakeBoldText = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#1E293B")
            textSize = 9.5f
        }
        val mutedPaint = Paint().apply {
            color = Color.parseColor("#64748B")
            textSize = 8.5f
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 1f
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > pageHeight - 40f) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 48f
            }
        }

        fun drawLine(text: String, paint: Paint = bodyPaint, step: Float = 13f) {
            val chunks = wrapText(text, 88)
            for (c in chunks) {
                ensureSpace(step)
                canvas.drawText(c, margin, y, paint)
                y += step
            }
        }

        val generatedAt = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        drawLine("RotaNet Professional — Relatório Técnico", titlePaint, 22f)
        drawLine("Gerado em: $generatedAt  |  Alvo: ${state.targetInput}  |  Serviço: ${state.effectiveDestinationServiceName}", mutedPaint, 14f)
        canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
        y += 16f

        drawLine("1. IDENTIFICAÇÃO & INTERFACE DE REDE", sectionPaint, 16f)
        drawLine("Dispositivo: ${state.telemetry.realDeviceName.ifBlank { state.deviceDisplayName }}")
        drawLine("Conexão: ${state.telemetry.connectionType}  |  Interface: ${state.telemetry.networkInterface}")
        drawLine("IP Local: ${state.telemetry.localIp}  |  IP Público: ${state.telemetry.publicIp.ifBlank { "—" }}")
        drawLine("Gateway: ${state.telemetry.gatewayIp.ifBlank { "—" }} (${state.telemetry.gatewayDeviceName.ifBlank { "Roteador" }})")
        drawLine("DNS Sistema: ${state.telemetry.systemDnsIps.joinToString(", ").ifBlank { "—" }}")
        y += 8f

        drawLine("2. ROTA TRACEROUTE (${state.visibleHops.size} saltos)", sectionPaint, 16f)
        state.visibleHops.forEachIndexed { idx, hop ->
            val rtt = hop.rttMs?.let { String.format(Locale.US, "%.1f ms", it) } ?: "Filtrado"
            val comp = hop.realDeviceName.ifBlank { hop.hostname }.ifBlank { hop.ip }
            val loc = hop.geo?.displayLocation?.takeIf { it != "Localização Desconhecida" }.orEmpty()
            drawLine("#$idx  ${hop.ip}  |  $comp  |  $rtt  |  ${hop.geo?.asn.orEmpty()} $loc")
        }
        y += 8f

        state.transport?.let { tr ->
            drawLine("3. TRANSPORTE, TLS & HTTP", sectionPaint, 16f)
            drawLine("Protocolo: ${tr.protocolLabel} (porta ${tr.port})  |  TCP Handshake: ${tr.tcpHandshakeMs ?: "—"} ms")
            drawLine("TLS: ${tr.tlsVersion ?: "—"}  |  Cipher: ${tr.cipherSuite ?: "—"}")
            drawLine("HTTP Status: ${tr.httpStatusCode ?: "—"} ${tr.httpStatusMessage.orEmpty()}  |  Server: ${tr.serverHeader ?: "—"}")
            y += 8f
        }

        state.securityAudit?.let { sec ->
            drawLine("4. CENTRAL DE SEGURANÇA (Risco: ${sec.riskScore}/100 — ${sec.overallStatusLabel})", sectionPaint, 16f)
            drawLine("Perda de pacotes: ${sec.packetLossPercent}%  |  Jitter: ${String.format(Locale.US, "%.1f", sec.jitterMs)} ms  |  DoH OK: ${sec.dnsMatchesDoH ?: "N/D"}")
            if (sec.findings.isEmpty()) {
                drawLine("Nenhuma vulnerabilidade crítica identificada nesta verificação.")
            } else {
                sec.findings.take(12).forEach { f ->
                    drawLine("[${f.severity.label}] ${f.title} — ${f.evidence}")
                    drawLine("   Mitigação: ${f.mitigation}", mutedPaint, 12f)
                }
            }
            y += 8f
        }

        drawLine("5. RECOMENDAÇÕES TÉCNICAS", sectionPaint, 16f)
        buildRecommendations(state).forEach { rec ->
            drawLine("• $rec")
        }

        if (includeLogs) {
            y += 8f
            drawLine("6. LOGS ESTRUTURADOS", sectionPaint, 16f)
            DiagnosticLogger.entries.value.take(20).forEach { entry ->
                drawLine(entry.toPlainLine(), mutedPaint, 11f)
            }
        }

        doc.finishPage(page)
        FileOutputStream(outFile).use { fos -> doc.writeTo(fos) }
        doc.close()
    }

    fun buildRecommendations(state: TraceSessionState): List<String> {
        val recs = mutableListOf<String>()
        state.securityAudit?.let { sec ->
            if (sec.riskScore >= 50) recs.add("Priorize corrigir os achados Críticos/Altos exibidos na Central de Segurança.")
            if (sec.packetLossPercent >= 5) recs.add("Investigue perda de pacotes (${sec.packetLossPercent}%) no trecho Wi-Fi ou operadora.")
            if (sec.dnsMatchesDoH == false) recs.add("Divergência DNS vs DoH detectada: ative DNS Privado (DoT/DoH).")
        }
        state.bufferbloatReport?.let { bb ->
            if (bb.grade.code in listOf("C", "D", "F")) {
                recs.add("Bufferbloat ${bb.grade.code}: ative QoS/SQM (CAKE ou fq_codel) no roteador.")
            }
        }
        if (state.transport?.isTls == false && (state.transport.port == 80)) {
            recs.add("Serviço responde em HTTP sem criptografia; migre para HTTPS (TLS 1.3).")
        }
        if (recs.isEmpty()) {
            recs.add("Diagnóstico dentro dos parâmetros normais. Mantenha uma linha de base salva para comparações futuras.")
        }
        return recs
    }

    private fun csvCell(raw: String): String {
        val clean = raw.replace("\"", "\"\"").replace("\n", " ").replace("\r", " ")
        return "\"$clean\""
    }

    private fun wrapText(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val out = mutableListOf<String>()
        var remaining = text
        while (remaining.length > maxChars) {
            val splitAt = remaining.lastIndexOf(' ', maxChars).takeIf { it > maxChars / 2 } ?: maxChars
            out.add(remaining.substring(0, splitAt).trim())
            remaining = remaining.substring(splitAt).trim()
        }
        if (remaining.isNotEmpty()) out.add(remaining)
        return out
    }
}
