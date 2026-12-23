package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppPreferences
import com.example.model.AttackPathNode
import com.example.model.DiscoveredLanDevice
import com.example.model.IntrusionMonitorState
import com.example.model.NetworkSecurityAlert
import com.example.model.SecuritySeverity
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
import com.example.ui.theme.NocGlowBlue

@Composable
fun SecurityAlertsCenterCard(
    preferences: AppPreferences,
    monitorState: IntrusionMonitorState,
    onToggleMasterAlerts: (Boolean) -> Unit,
    onToggleNewDevices: (Boolean) -> Unit,
    onToggleRouterAccess: (Boolean) -> Unit,
    onToggleCyberAttacks: (Boolean) -> Unit,
    onRunIntrusionScan: () -> Unit,
    onSendTestNotification: () -> Unit,
    onToggleTrustDevice: (DiscoveredLanDevice) -> Unit,
    onResetGatewayBaseline: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingEnableAction by remember { mutableStateOf(false) }
    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted || pendingEnableAction) {
            onToggleMasterAlerts(true)
            if (granted) {
                onSendTestNotification()
            }
        }
        pendingEnableAction = false
    }

    val masterEnabled = preferences.networkAlertsEnabled
    val accent = if (masterEnabled) EmeraldLive else MutedSteel

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("security_alerts_center")
    ) {
        // 1. Controls & Notification Switches Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MidnightSurface),
            border = BorderStroke(1.dp, if (masterEnabled) EmeraldLive.copy(alpha = 0.4f) else CardBorderBlue),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(accent.copy(alpha = 0.14f))
                        ) {
                            Icon(
                                imageVector = if (masterEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                                contentDescription = "Sistema de avisos",
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "AVISOS & NOTIFICAÇÕES",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp,
                                color = IceWhite
                            )
                            Text(
                                text = if (masterEnabled) "Ativo • Alertas em tempo real" else "Desativado pelo usuário",
                                fontSize = 10.5.sp,
                                color = accent
                            )
                        }
                    }

                    Switch(
                        checked = masterEnabled,
                        onCheckedChange = { wantOn ->
                            if (wantOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                pendingEnableAction = true
                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onToggleMasterAlerts(wantOn)
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = DeepSpaceNavy,
                            checkedTrackColor = EmeraldLive
                        ),
                        modifier = Modifier.testTag("alerts_master_switch")
                    )
                }

                AnimatedVisibility(visible = masterEnabled) {
                    Column(modifier = Modifier.padding(top = 10.dp)) {
                        HorizontalDivider(color = CardBorderBlue.copy(alpha = 0.6f))
                        Spacer(modifier = Modifier.height(6.dp))

                        AlertToggleRow(
                            label = "Novos usuários na rede",
                            sub = "Alerta quando um IP/MAC desconhecido aparecer",
                            checked = preferences.notifyNewDevices,
                            onCheckedChange = onToggleNewDevices,
                            testTag = "alerts_toggle_new_devices"
                        )
                        AlertToggleRow(
                            label = "Acesso sem permissão ao roteador",
                            sub = "Troca de MAC do gateway ou portas inseguras (Telnet/FTP)",
                            checked = preferences.notifyUnauthorizedRouter,
                            onCheckedChange = onToggleRouterAccess,
                            testTag = "alerts_toggle_router"
                        )
                        AlertToggleRow(
                            label = "Ataques cibernéticos / anomalias",
                            sub = "ARP Spoofing (MITM) e picos reais de conexões TCP",
                            checked = preferences.notifyCyberAttacks,
                            onCheckedChange = onToggleCyberAttacks,
                            testTag = "alerts_toggle_attacks"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = onRunIntrusionScan,
                        enabled = !monitorState.isScanning,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NocGlowBlue,
                            contentColor = IceWhite
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("run_intrusion_scan_button")
                    ) {
                        if (monitorState.isScanning) {
                            CircularProgressIndicator(
                                color = IceWhite,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Verificando...", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Verificar Rede", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                pendingEnableAction = true
                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onSendTestNotification()
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(0.9.dp, CyberCyan.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("test_notification_button")
                    ) {
                        Text(
                            text = "Testar",
                            color = CyberCyan,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = monitorState.statusMessage,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 9.5.sp,
                    color = if (monitorState.alerts.any { it.severity == SecuritySeverity.CRITICAL }) ElectricCoral else MutedSteel
                )

                if (monitorState.arpRestrictionNote.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = monitorState.arpRestrictionNote,
                        fontSize = 9.5.sp,
                        color = AmberPacket.copy(alpha = 0.9f)
                    )
                }

                if (preferences.gatewayBaselineMac.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Roteador base: ${preferences.gatewayBaselineMac}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.sp,
                            color = EmeraldLive
                        )
                        Text(
                            text = "Redefinir",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = CyberCyan,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable(onClick = onResetGatewayBaseline)
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // 2. Detected Alerts with Time, Attacker IP, MAC & Attack Path Visualizer
        if (monitorState.alerts.isNotEmpty()) {
            monitorState.alerts.forEach { alert ->
                SecurityAlertDetailCard(alert = alert)
            }
        }

        // 3. Discovered LAN Devices (Trust / Untrust toggle)
        if (monitorState.discoveredDevices.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                border = BorderStroke(1.dp, CardBorderBlue),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "DISPOSITIVOS NA REDE (${monitorState.discoveredDevices.size})",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                            color = IceWhite
                        )
                        if (monitorState.lastScanLabel.isNotBlank()) {
                            Text(
                                text = monitorState.lastScanLabel,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 8.5.sp,
                                color = MutedSteel
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    monitorState.discoveredDevices.forEachIndexed { idx, dev ->
                        LanDeviceRow(
                            device = dev,
                            onToggleTrust = { onToggleTrustDevice(dev) }
                        )
                        if (idx < monitorState.discoveredDevices.lastIndex) {
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertToggleRow(
    label: String,
    sub: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(text = label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = IceWhite)
            Text(text = sub, fontSize = 9.5.sp, color = MutedSteel)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = DeepSpaceNavy,
                checkedTrackColor = CyberCyan
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SecurityAlertDetailCard(alert: NetworkSecurityAlert) {
    val sevColor = when (alert.severity) {
        SecuritySeverity.CRITICAL -> ElectricCoral
        SecuritySeverity.HIGH -> AmberPacket
        SecuritySeverity.MEDIUM -> CyberCyan
        else -> EmeraldLive
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0A0F1E)),
        border = BorderStroke(1.dp, sevColor.copy(alpha = 0.65f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("security_alert_card_${alert.category.name.lowercase()}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (alert.severity == SecuritySeverity.CRITICAL) Icons.Rounded.WarningAmber else Icons.Rounded.Security,
                        contentDescription = null,
                        tint = sevColor,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = alert.title,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = IceWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    color = sevColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = alert.category.code,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = sevColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(text = alert.summary, fontSize = 11.sp, color = IceWhite.copy(alpha = 0.9f))

            Spacer(modifier = Modifier.height(8.dp))
            // Exact time, attacker IP & MAC telemetry grid
            Surface(
                color = ElevatedSlate,
                shape = RoundedCornerShape(9.dp),
                border = BorderStroke(0.7.dp, CardBorderBlue),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = CyberCyan, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "HORÁRIO: ${alert.detectedAtLabel}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CyberCyan
                        )
                    }
                    Text(
                        text = "IP: ${alert.attackerIp.ifBlank { "Indisponível" }}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.5.sp,
                        color = sevColor
                    )
                    Text(
                        text = "MAC: ${alert.attackerMac.ifBlank { "Indisponível" }}",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.5.sp,
                        color = IceWhite
                    )
                }
            }

            // Visual Attack Path
            if (alert.attackPath.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "CAMINHO DO ATAQUE // ROTA DETECTADA",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    color = sevColor
                )
                Spacer(modifier = Modifier.height(5.dp))
                AttackPathDiagram(nodes = alert.attackPath, accentColor = sevColor)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Evidência: ${alert.evidence}",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 9.sp,
                color = MutedSteel
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "Ação recomendada: ${alert.recommendation}",
                fontSize = 10.sp,
                color = EmeraldLive.copy(alpha = 0.92f)
            )
        }
    }
}

@Composable
private fun AttackPathDiagram(
    nodes: List<AttackPathNode>,
    accentColor: Color
) {
    val infinite = rememberInfiniteTransition(label = "attack_path_flow")
    val progress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "attack_pulse"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(9.dp))
            .background(Color(0xFF030812))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
        ) {
            val startX = 16.dp.toPx()
            val endX = size.width - 16.dp.toPx()
            val cy = size.height / 2f
            val span = (endX - startX).coerceAtLeast(1f)

            drawLine(
                color = accentColor.copy(alpha = 0.35f),
                start = Offset(startX, cy),
                end = Offset(endX, cy),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            // Moving threat pulse along path
            val pulseX = startX + span * progress
            drawCircle(color = accentColor.copy(alpha = 0.3f), radius = 7.dp.toPx(), center = Offset(pulseX, cy))
            drawCircle(color = IceWhite, radius = 2.8.dp.toPx(), center = Offset(pulseX, cy))

            nodes.forEachIndexed { idx, node ->
                val frac = if (nodes.size > 1) idx.toFloat() / (nodes.size - 1) else 0.5f
                val nx = startX + span * frac
                val col = when {
                    node.isThreat -> ElectricCoral
                    node.isGateway -> AmberPacket
                    node.isTargetSelf -> EmeraldLive
                    else -> CyberCyan
                }
                drawCircle(Color(0xFF030812), radius = 6.dp.toPx(), center = Offset(nx, cy))
                drawCircle(col, radius = 6.dp.toPx(), center = Offset(nx, cy), style = Stroke(width = 2.dp.toPx()))
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            nodes.forEach { node ->
                val col = when {
                    node.isThreat -> ElectricCoral
                    node.isGateway -> AmberPacket
                    node.isTargetSelf -> EmeraldLive
                    else -> CyberCyan
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f).padding(horizontal = 2.dp)
                ) {
                    Text(
                        text = node.roleCode,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = col,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = node.ip,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 7.5.sp,
                        color = IceWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun LanDeviceRow(
    device: DiscoveredLanDevice,
    onToggleTrust: () -> Unit
) {
    val accent = when {
        device.isGateway -> AmberPacket
        device.isLocalSelf -> EmeraldLive
        device.isTrusted -> CyberCyan
        else -> ElectricCoral
    }
    Surface(
        color = ElevatedSlate,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = when {
                    device.isGateway -> Icons.Rounded.Router
                    device.isLocalSelf -> Icons.Rounded.Smartphone
                    else -> Icons.Rounded.VerifiedUser
                },
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildString {
                        append(device.ip)
                        if (device.isGateway) append(" • ROTEADOR")
                        else if (device.isLocalSelf) append(" • ESTE APARELHO")
                    },
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = IceWhite
                )
                Text(
                    text = buildString {
                        append(device.mac)
                        if (device.vendor.isNotBlank()) append(" • ${device.vendor}")
                        if (device.openPorts.isNotEmpty()) append(" • Portas: ${device.openPorts.joinToString(",")}")
                    },
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.8.sp,
                    color = MutedSteel,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!device.isLocalSelf) {
                Surface(
                    color = if (device.isTrusted) EmeraldLive.copy(alpha = 0.14f) else ElectricCoral.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.7.dp, if (device.isTrusted) EmeraldLive.copy(alpha = 0.5f) else ElectricCoral.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleTrust)
                ) {
                    Text(
                        text = if (device.isTrusted) "Confiável" else "Autorizar",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (device.isTrusted) EmeraldLive else ElectricCoral,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}
