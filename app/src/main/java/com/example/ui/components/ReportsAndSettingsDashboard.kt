package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.DiagnosticLogger
import com.example.data.AppThemeMode
import com.example.data.SavedReportEntity
import com.example.model.ReportFormat
import com.example.model.TraceSessionState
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
import com.example.ui.theme.SubtleDivider
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ReportsAndSettingsDashboard(
    state: TraceSessionState,
    onExportReport: (ReportFormat) -> Unit,
    onShareSavedReport: (SavedReportEntity) -> Unit,
    onDeleteSavedReport: (Long) -> Unit,
    onClearSecurityOccurrences: () -> Unit,
    onChangeThemeMode: (AppThemeMode) -> Unit,
    onToggleExternalConsent: (Boolean) -> Unit,
    onToggleIncludeLogs: (Boolean) -> Unit,
    onClearLogs: () -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateFmt = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }
    val logs by DiagnosticLogger.entries.collectAsState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceNavy)
            .testTag("reports_dashboard")
    ) {
        Surface(
            color = MidnightSurface,
            border = BorderStroke(1.dp, CardBorderBlue),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                IconButton(
                    onClick = onBackHome,
                    modifier = Modifier.testTag("reports_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Voltar ao início",
                        tint = CyberCyan
                    )
                }
                Column {
                    Text(
                        text = "Relatórios, Alertas & Preferências",
                        style = MaterialTheme.typography.titleMedium,
                        color = IceWhite
                    )
                    Text(
                        text = "Exportação PDF/CSV/JSON, histórico de segurança e tema",
                        fontSize = 10.sp,
                        color = MutedSteel
                    )
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. Export section
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                    border = BorderStroke(1.dp, CardBorderBlue),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Exportar Relatório Técnico", style = MaterialTheme.typography.titleSmall, color = IceWhite, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Alvo atual: ${state.targetInput} • ${state.visibleHops.size} saltos • ${state.securityAudit?.findings?.size ?: 0} achados",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.5.sp,
                            color = MutedSteel
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { onExportReport(ReportFormat.PDF) },
                                enabled = !state.isExportingReport,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricCoral, contentColor = DeepSpaceNavy),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f).testTag("export_pdf_button")
                            ) {
                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { onExportReport(ReportFormat.CSV) },
                                enabled = !state.isExportingReport,
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive, contentColor = DeepSpaceNavy),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f).testTag("export_csv_button")
                            ) {
                                Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("CSV", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { onExportReport(ReportFormat.JSON) },
                                enabled = !state.isExportingReport,
                                colors = ButtonDefaults.buttonColors(containerColor = IndigoNode, contentColor = DeepSpaceNavy),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f).testTag("export_json_button")
                            ) {
                                Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("JSON", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        state.lastReportStatus?.let { msg ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(msg, fontSize = 11.sp, color = EmeraldLive)
                        }
                    }
                }
            }

            // 2. Saved Reports History
            if (state.savedReports.isNotEmpty()) {
                item {
                    Text("RELATÓRIOS GERADOS (${state.savedReports.size})", style = MaterialTheme.typography.labelSmall, color = MutedSteel)
                }
                items(state.savedReports, key = { it.id }) { report ->
                    Surface(
                        color = ElevatedSlate,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.8.dp, CardBorderBlue),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = report.fileName,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.5.sp,
                                    color = IceWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${report.formatLabel} • ${report.sizeBytes / 1024 + 1} KB • ${dateFmt.format(Date(report.timestampMs))}",
                                    fontSize = 10.sp,
                                    color = MutedSteel
                                )
                            }
                            IconButton(onClick = { onShareSavedReport(report) }) {
                                Icon(Icons.Rounded.Share, contentDescription = "Compartilhar relatório", tint = CyberCyan, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { onDeleteSavedReport(report.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Excluir relatório", tint = ElectricCoral, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // 3. Persistent Security Occurrences
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                    border = BorderStroke(1.dp, CardBorderBlue),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Security, contentDescription = null, tint = AmberPacket, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Ocorrências Salvas (${state.securityOccurrences.size})", style = MaterialTheme.typography.titleSmall, color = IceWhite, fontWeight = FontWeight.Bold)
                            }
                            if (state.securityOccurrences.isNotEmpty()) {
                                IconButton(onClick = onClearSecurityOccurrences) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Limpar ocorrências", tint = ElectricCoral, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        if (state.securityOccurrences.isEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Nenhuma ocorrência registrada ainda. Rode uma auditoria na Central de Segurança.", fontSize = 11.sp, color = MutedSteel)
                        } else {
                            state.securityOccurrences.take(8).forEach { occ ->
                                HorizontalDivider(color = SubtleDivider, modifier = Modifier.padding(vertical = 6.dp))
                                Text("[${occ.severityLabel}] ${occ.title}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = IceWhite)
                                Text("${occ.targetHost} • ${dateFmt.format(Date(occ.timestampMs))} • Risco ${occ.riskScore}", fontFamily = JetBrainsMonoFamily, fontSize = 9.5.sp, color = AmberPacket)
                                Text(occ.mitigation, fontSize = 10.sp, color = MutedSteel)
                            }
                        }
                    }
                }
            }

            // 4. Preferences & Privacy (DataStore)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                    border = BorderStroke(1.dp, CardBorderBlue),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Preferências & Privacidade", style = MaterialTheme.typography.titleSmall, color = IceWhite, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Tema da interface", fontSize = 11.sp, color = MutedSteel)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            AppThemeMode.entries.forEach { mode ->
                                val selected = state.appPreferences.themeMode == mode
                                Surface(
                                    color = if (selected) CyberCyan.copy(alpha = 0.2f) else ElevatedSlate,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.8.dp, if (selected) CyberCyan else CardBorderBlue),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onChangeThemeMode(mode) }
                                        .testTag("theme_mode_${mode.name.lowercase()}")
                                ) {
                                    Text(
                                        text = mode.label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) CyberCyan else MutedSteel,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = SubtleDivider, modifier = Modifier.padding(vertical = 10.dp))
                        PrefToggleRow(
                            title = "Consultas externas (RDAP/Geo/DoH)",
                            subtitle = "Permite enriquecer rotas com PTR, WHOIS e geolocalização",
                            checked = state.appPreferences.externalLookupsConsent,
                            onCheckedChange = onToggleExternalConsent
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        PrefToggleRow(
                            title = "Incluir logs técnicos nos relatórios",
                            subtitle = "Anexa eventos estruturados recentes ao PDF/JSON",
                            checked = state.appPreferences.includeLogsInReports,
                            onCheckedChange = onToggleIncludeLogs
                        )
                    }
                }
            }

            // 5. Structured Logs Viewer
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                    border = BorderStroke(1.dp, CardBorderBlue),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Logs Estruturados (${logs.size})", style = MaterialTheme.typography.titleSmall, color = IceWhite, fontWeight = FontWeight.Bold)
                            if (logs.isNotEmpty()) {
                                IconButton(onClick = onClearLogs) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Limpar logs", tint = MutedSteel, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        if (logs.isEmpty()) {
                            Text("Nenhum evento registrado nesta sessão.", fontSize = 11.sp, color = MutedSteel)
                        } else {
                            logs.take(15).forEach { entry ->
                                Text(
                                    text = entry.toPlainLine(),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 9.sp,
                                    color = when (entry.level) {
                                        com.example.core.LogLevel.ERROR -> ElectricCoral
                                        com.example.core.LogLevel.WARN -> AmberPacket
                                        com.example.core.LogLevel.INFO -> MutedSteel
                                    },
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrefToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontSize = 12.sp, color = IceWhite, fontWeight = FontWeight.Medium)
            Text(subtitle, fontSize = 10.sp, color = MutedSteel)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = DeepSpaceNavy, checkedTrackColor = CyberCyan)
        )
    }
}
