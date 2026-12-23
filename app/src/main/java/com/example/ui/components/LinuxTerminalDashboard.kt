package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.AptPackageSpec
import com.example.model.LinuxTerminalState
import com.example.model.TerminalLineKind
import com.example.model.VisualizationTab
import com.example.network.LinuxTerminalEngine
import com.example.network.TermuxBridge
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinuxTerminalDashboard(
    terminalState: LinuxTerminalState,
    activeTargetInput: String,
    onInputChange: (String) -> Unit,
    onRunCommand: (String?) -> Unit,
    onCancelCommand: () -> Unit,
    onClearTerminal: () -> Unit,
    onToggleAptManager: (Boolean) -> Unit,
    onUpdateAptIndex: () -> Unit,
    onInstallPackage: (String) -> Unit,
    onRemovePackage: (String) -> Unit,
    onToggleTermuxBridge: (Boolean) -> Unit,
    onToggleAutoSyncWithApp: (Boolean) -> Unit,
    onToggleMirrorToExternalTermux: (Boolean) -> Unit,
    onToggleTermuxForegroundMode: (Boolean) -> Unit,
    onRefreshTermuxCompatibility: () -> Unit,
    onTermuxPermissionResult: (Boolean) -> Unit,
    onTestTermuxIpc: () -> Unit,
    onSendCommandToTermuxAndApp: (String) -> Unit,
    onInstallTermuxHook: () -> Unit,
    onImportFromTermuxText: (String) -> Boolean,
    onOpenDashboard: (VisualizationTab) -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    val listState = rememberLazyListState()

    val runCommandPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onTermuxPermissionResult(granted)
    }

    val cleanTargetHost = remember(activeTargetInput, terminalState.lastSyncedTarget) {
        val raw = terminalState.lastSyncedTarget.ifBlank { activeTargetInput }.ifBlank { "8.8.8.8" }
        TermuxBridge.normalizeHostOrIp(raw).ifBlank { "8.8.8.8" }
    }

    LaunchedEffect(terminalState.lines.size) {
        if (terminalState.lines.isNotEmpty()) {
            listState.animateScrollToItem(terminalState.lines.lastIndex)
        }
    }

    fun openTermuxOrSite() {
        runCatching {
            val launchIntent = TermuxBridge.getLaunchIntentForDetectedTermux(context)
            if (launchIntent != null) {
                context.startActivity(launchIntent)
            } else {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://termux.dev")))
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DeepSpaceNavy)
            .imePadding()
            .testTag("linux_terminal_dashboard")
    ) {
        // 1. Top Header Bar (48.dp touch targets)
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
                        modifier = Modifier.testTag("terminal_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Voltar ao início",
                            tint = CyberCyan
                        )
                    }
                    Column {
                        Text(
                            text = "Terminal Linux & APT",
                            style = MaterialTheme.typography.titleMedium,
                            color = IceWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${terminalState.username}@${terminalState.hostname}:${terminalState.currentWorkingDir}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = EmeraldLive,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = EmeraldLive.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onToggleAptManager(true) }
                            .testTag("terminal_apt_manager_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Apps,
                                contentDescription = "Abrir gerenciador de pacotes APT",
                                tint = EmeraldLive,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "APT (${terminalState.installedPackages.size})",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldLive
                            )
                        }
                    }

                    IconButton(
                        onClick = onClearTerminal,
                        modifier = Modifier.testTag("terminal_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ClearAll,
                            contentDescription = "Limpar console",
                            tint = MutedSteel
                        )
                    }
                }
            }
        }

        // 2. Real Device Storage & Bidirectional Termux Bridge Banner
        val compat = terminalState.termuxCompatibility
        val bannerAccent = when {
            compat.termuxInstalled && compat.runCommandPermissionGranted && !compat.externalAppsLikelyBlocked -> EmeraldLive
            compat.termuxInstalled -> AmberPacket
            else -> CyberCyan
        }
        Surface(
            color = ElevatedSlate,
            border = BorderStroke(1.dp, bannerAccent.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SdStorage,
                        contentDescription = null,
                        tint = bannerAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Livre: ${terminalState.storageStats.freeStorageMb} MB • Termux ${if (compat.termuxInstalled) (if (compat.runCommandPermissionGranted) "IPC OK" else "Permissão") else "Local"}",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = IceWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = terminalState.termuxBridgeStatus,
                            fontSize = 10.sp,
                            color = if (terminalState.bridgeEvents.isNotEmpty() || compat.lastDispatchSuccess == true) EmeraldLive else MutedSteel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    color = CyberCyan.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.75f)),
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToggleTermuxBridge(true) }
                        .testTag("terminal_termux_bridge_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Sync,
                            contentDescription = "Configurar ponte bidirecional Termux",
                            tint = CyberCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (terminalState.bridgeEvents.isNotEmpty()) {
                                "Ponte (${terminalState.bridgeEvents.size})"
                            } else {
                                "Ponte Termux"
                            },
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = CyberCyan
                        )
                    }
                }
            }
        }

        // 3. Console Output Viewport
        Surface(
            color = DeepSpaceNavy,
            border = BorderStroke(1.dp, CardBorderBlue),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
        ) {
            if (terminalState.lines.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize().padding(16.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            tint = MutedSteel,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Console limpo. Digite 'ping $cleanTargetHost' ou 'tracert $cleanTargetHost'.",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 12.sp,
                            color = MutedSteel
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("terminal_output_list")
                ) {
                    items(terminalState.lines, key = { it.id }) { line ->
                        val lineColor = when (line.kind) {
                            TerminalLineKind.COMMAND -> CyberCyan
                            TerminalLineKind.SUCCESS -> EmeraldLive
                            TerminalLineKind.WARNING -> AmberPacket
                            TerminalLineKind.ERROR -> ElectricCoral
                            TerminalLineKind.INFO -> CyberCyan.copy(alpha = 0.88f)
                            TerminalLineKind.OUTPUT -> IceWhite.copy(alpha = 0.92f)
                        }
                        Text(
                            text = line.text,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.5.sp,
                            lineHeight = 15.5.sp,
                            fontWeight = if (line.kind == TerminalLineKind.COMMAND) FontWeight.Bold else FontWeight.Normal,
                            color = lineColor
                        )
                    }
                }
            }
        }

        // 4. Quick Linux, Synced Trace & APT Command Chips
        val quickCommands = listOf(
            "ping $cleanTargetHost",
            "tracert $cleanTargetHost",
            "cat ~/.rotanet_session.env",
            "apt-get update",
            "apt list",
            "apt-get install nmap-lite",
            "neofetch",
            "ls -la",
            "df -h",
            "ip addr"
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            quickCommands.forEach { cmd ->
                Surface(
                    color = ElevatedSlate,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, CardBorderBlue),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !terminalState.isRunningCommand) {
                            onRunCommand(cmd)
                        }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = cmd,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.5.sp,
                            color = CyberCyan
                        )
                    }
                }
            }
        }

        // 5. Command Prompt Input Row
        Surface(
            color = MidnightSurface,
            border = BorderStroke(1.dp, CardBorderBlue),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                OutlinedTextField(
                    value = terminalState.currentInput,
                    onValueChange = onInputChange,
                    singleLine = true,
                    prefix = {
                        Text(
                            text = "$ ",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldLive
                        )
                    },
                    placeholder = {
                        Text(
                            text = "ping 8.8.8.8, tracert google.com, apt-get install...",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 12.5.sp,
                        color = IceWhite
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            keyboard?.hide()
                            onRunCommand(null)
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = EmeraldLive,
                        unfocusedBorderColor = CardBorderBlue,
                        focusedContainerColor = DeepSpaceNavy,
                        unfocusedContainerColor = DeepSpaceNavy,
                        cursorColor = EmeraldLive
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("terminal_command_input")
                )

                if (terminalState.isRunningCommand) {
                    Button(
                        onClick = onCancelCommand,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCoral,
                            contentColor = DeepSpaceNavy
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .size(50.dp)
                            .testTag("terminal_cancel_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                color = DeepSpaceNavy,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(26.dp)
                            )
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Interromper comando",
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = {
                            keyboard?.hide()
                            onRunCommand(null)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldLive,
                            contentColor = DeepSpaceNavy
                        ),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .size(50.dp)
                            .testTag("terminal_run_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Executar comando Linux",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    // 6. Visual APT Package Manager Bottom Sheet
    if (terminalState.showAptManagerSheet) {
        ModalBottomSheet(
            onDismissRequest = { onToggleAptManager(false) },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MidnightSurface,
            contentColor = IceWhite
        ) {
            AptPackageManagerSheetContent(
                terminalState = terminalState,
                onUpdateIndex = {
                    onUpdateAptIndex()
                    onToggleAptManager(false)
                },
                onInstallPackage = { pkg ->
                    onInstallPackage(pkg)
                    onToggleAptManager(false)
                },
                onRemovePackage = { pkg ->
                    onRemovePackage(pkg)
                    onToggleAptManager(false)
                }
            )
        }
    }

    // 7. Bidirectional Termux <-> RotaNet Bridge Modal Sheet
    if (terminalState.showTermuxBridgeSheet) {
        ModalBottomSheet(
            onDismissRequest = { onToggleTermuxBridge(false) },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MidnightSurface,
            contentColor = IceWhite
        ) {
            TermuxBridgeSheetContent(
                terminalState = terminalState,
                cleanTargetHost = cleanTargetHost,
                onRequestRunCommandPermission = {
                    runCommandPermissionLauncher.launch(TermuxBridge.TERMUX_RUN_COMMAND_PERMISSION)
                },
                onRefreshCompatibility = onRefreshTermuxCompatibility,
                onTestTermuxIpc = onTestTermuxIpc,
                onToggleAutoSyncWithApp = onToggleAutoSyncWithApp,
                onToggleMirrorToExternalTermux = onToggleMirrorToExternalTermux,
                onToggleTermuxForegroundMode = onToggleTermuxForegroundMode,
                onSendCommandToTermuxAndApp = onSendCommandToTermuxAndApp,
                onInstallTermuxHook = onInstallTermuxHook,
                onImportFromTermuxText = onImportFromTermuxText,
                onOpenExternalTermux = { openTermuxOrSite() },
                onOpenDashboard = onOpenDashboard
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TermuxBridgeSheetContent(
    terminalState: LinuxTerminalState,
    cleanTargetHost: String,
    onRequestRunCommandPermission: () -> Unit,
    onRefreshCompatibility: () -> Unit,
    onTestTermuxIpc: () -> Unit,
    onToggleAutoSyncWithApp: (Boolean) -> Unit,
    onToggleMirrorToExternalTermux: (Boolean) -> Unit,
    onToggleTermuxForegroundMode: (Boolean) -> Unit,
    onSendCommandToTermuxAndApp: (String) -> Unit,
    onInstallTermuxHook: () -> Unit,
    onImportFromTermuxText: (String) -> Boolean,
    onOpenExternalTermux: () -> Unit,
    onOpenDashboard: (VisualizationTab) -> Unit
) {
    val context = LocalContext.current
    val compat = terminalState.termuxCompatibility
    var pasteInput by remember { mutableStateOf("") }
    var builderProto by remember { mutableStateOf("ping") }
    var builderTarget by remember(cleanTargetHost) { mutableStateOf(cleanTargetHost) }
    var feedbackBanner by remember { mutableStateOf<String?>(null) }
    var showHookScript by remember { mutableStateOf(false) }

    fun copyToClipboard(label: String, text: String, bannerMsg: String = "Copiado! Cole no Termux e pressione Enter.") {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        feedbackBanner = bannerMsg
    }

    fun pasteFromClipboardAndImport() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        if (clipText.isBlank()) {
            feedbackBanner = "Área de transferência vazia."
        } else {
            pasteInput = clipText
            val ok = onImportFromTermuxText(clipText)
            feedbackBanner = if (ok) {
                "Comando/saída do Termux importado e sincronizado nos painéis!"
            } else {
                "Não foi identificado IP/domínio ou comando de rede no texto."
            }
        }
    }

    fun buildInteractiveCommand(proto: String, rawTarget: String): String {
        val t = rawTarget.trim().ifBlank { cleanTargetHost }
        val hostOnly = TermuxBridge.normalizeHostOrIp(t).ifBlank { cleanTargetHost }
        return when (proto) {
            "ping" -> "ping -c 4 $hostOnly"
            "tracert" -> "tracert $hostOnly"
            "nmap" -> "nmap $hostOnly"
            "dig" -> "dig $hostOnly"
            "curl" -> if (t.contains("://")) "curl -I $t" else "curl -I https://$hostOnly"
            "openssl" -> "openssl s_client -connect $hostOnly:443 -servername $hostOnly"
            else -> "ping -c 4 $hostOnly"
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .padding(bottom = 28.dp)
            .testTag("termux_bridge_sheet")
    ) {
        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Ponte Bidirecional Termux ↔ RotaNet",
                    style = MaterialTheme.typography.titleMedium,
                    color = IceWhite
                )
                Text(
                    text = compat.diagnosticNote,
                    fontSize = 11.sp,
                    color = when {
                        compat.termuxInstalled && compat.runCommandPermissionGranted && !compat.externalAppsLikelyBlocked -> EmeraldLive
                        compat.termuxInstalled -> AmberPacket
                        else -> ElectricCoral
                    }
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(
                onClick = onRefreshCompatibility,
                modifier = Modifier.testTag("termux_refresh_compat_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Reverificar compatibilidade do Termux",
                    tint = CyberCyan
                )
            }
            OutlinedButton(
                onClick = onOpenExternalTermux,
                border = BorderStroke(1.dp, CyberCyan),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("termux_launch_external_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Abrir Termux externo",
                    tint = CyberCyan,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (compat.termuxInstalled) "Termux" else "termux.dev",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    color = CyberCyan
                )
            }
        }

        feedbackBanner?.let { msg ->
            Surface(
                color = EmeraldLive.copy(alpha = 0.16f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.6f))
            ) {
                Text(
                    text = msg,
                    fontSize = 11.5.sp,
                    color = EmeraldLive,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }

        // Live 3-Item Compatibility Matrix + Test IPC + 1-Tap Permission
        Card(
            colors = CardDefaults.cardColors(containerColor = ElevatedSlate),
            border = BorderStroke(
                1.dp,
                if (compat.termuxInstalled && compat.runCommandPermissionGranted && !compat.externalAppsLikelyBlocked) {
                    EmeraldLive.copy(alpha = 0.55f)
                } else {
                    AmberPacket.copy(alpha = 0.65f)
                }
            ),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = CyberCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "COMPATIBILIDADE EM TEMPO REAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberCyan
                        )
                    }
                    compat.lastLatencyMs?.let { lat ->
                        Surface(
                            color = EmeraldLive.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "IPC ${lat} ms",
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldLive,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                CompatibilityRow(
                    title = if (compat.termuxInstalled) {
                        "App Termux: ${compat.detectedPackage}${if (compat.versionName.isNotBlank()) " v${compat.versionName}" else ""}"
                    } else {
                        "App Termux não encontrado"
                    },
                    subtitle = if (compat.runCommandServiceAvailable) {
                        "Serviço RunCommandService visível via <queries> (Android 11+)"
                    } else {
                        "Instale o Termux via F-Droid/GitHub para IPC direto"
                    },
                    ok = compat.termuxInstalled && compat.runCommandServiceAvailable
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        CompatibilityRow(
                            title = "Permissão RUN_COMMAND",
                            subtitle = if (compat.runCommandPermissionGranted) {
                                "Autorizada pelo Android para envio direto"
                            } else {
                                "Obrigatória para executar comandos no Termux sem erro"
                            },
                            ok = compat.runCommandPermissionGranted
                        )
                    }
                    if (!compat.runCommandPermissionGranted) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onRequestRunCommandPermission,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AmberPacket,
                                contentColor = DeepSpaceNavy
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("termux_grant_permission_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = "Conceder permissão RUN_COMMAND",
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Conceder", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        CompatibilityRow(
                            title = "Ponte IPC & allow-external-apps",
                            subtitle = when {
                                compat.externalAppsLikelyBlocked -> "Bloqueado no Termux: cole o comando 1-linha no Termux"
                                compat.lastDispatchSuccess == true -> "Último envio bidirecional confirmado com sucesso"
                                else -> "Toque em 'Testar IPC' para medir ida e volta real"
                            },
                            ok = !compat.externalAppsLikelyBlocked && compat.lastDispatchSuccess != false,
                            warning = compat.externalAppsLikelyBlocked
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            if (!compat.runCommandPermissionGranted) {
                                onRequestRunCommandPermission()
                            } else {
                                onTestTermuxIpc()
                                feedbackBanner = "Enviando ping IPC de verificação para o Termux..."
                            }
                        },
                        border = BorderStroke(1.dp, EmeraldLive),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("termux_test_ipc_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "Testar conexão IPC com Termux",
                            tint = EmeraldLive,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Testar IPC", fontSize = 11.sp, color = EmeraldLive)
                    }
                }
            }
        }

        // Sync & Mode Switches
        Card(
            colors = CardDefaults.cardColors(containerColor = ElevatedSlate),
            border = BorderStroke(1.dp, CardBorderBlue),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-sincronizar Terminal → App",
                            style = MaterialTheme.typography.labelLarge,
                            color = IceWhite
                        )
                        Text(
                            text = "Ao rodar ping, tracert, nmap ou curl aqui, Mapa 3D, Packet Tracer, OSI e Segurança preparam os dados automaticamente.",
                            fontSize = 11.sp,
                            color = MutedSteel
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = terminalState.autoSyncWithApp,
                        onCheckedChange = onToggleAutoSyncWithApp,
                        colors = SwitchDefaults.colors(checkedThumbColor = DeepSpaceNavy, checkedTrackColor = EmeraldLive),
                        modifier = Modifier.testTag("switch_auto_sync_app")
                    )
                }

                HorizontalDivider(color = CardBorderBlue)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Espelhar comandos no Termux externo",
                            style = MaterialTheme.typography.labelLarge,
                            color = IceWhite
                        )
                        Text(
                            text = "Envia comandos via RUN_COMMAND IPC para o app Termux e traz a saída de volta.",
                            fontSize = 11.sp,
                            color = MutedSteel
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = terminalState.mirrorToExternalTermux,
                        onCheckedChange = { wantEnable ->
                            if (wantEnable && !compat.runCommandPermissionGranted && compat.termuxInstalled) {
                                onRequestRunCommandPermission()
                            }
                            onToggleMirrorToExternalTermux(wantEnable)
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = DeepSpaceNavy, checkedTrackColor = CyberCyan),
                        modifier = Modifier.testTag("switch_mirror_termux")
                    )
                }

                HorizontalDivider(color = CardBorderBlue)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Abrir janela do Termux ao executar",
                            style = MaterialTheme.typography.labelLarge,
                            color = IceWhite
                        )
                        Text(
                            text = if (terminalState.termuxForegroundMode) {
                                "Modo Interativo (1º plano): abre a sessão visual no Termux ao despachar."
                            } else {
                                "Modo 2º Plano (IPC): executa em background sem sair do RotaNet."
                            },
                            fontSize = 11.sp,
                            color = MutedSteel
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = terminalState.termuxForegroundMode,
                        onCheckedChange = onToggleTermuxForegroundMode,
                        colors = SwitchDefaults.colors(checkedThumbColor = DeepSpaceNavy, checkedTrackColor = IndigoNode),
                        modifier = Modifier.testTag("switch_termux_foreground")
                    )
                }
            }
        }

        // Interactive Command Builder & Simultaneous Dispatch
        Card(
            colors = CardDefaults.cardColors(containerColor = ElevatedSlate),
            border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "CONSTRUTOR INTERATIVO (TERMUX + APP)",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("ping", "tracert", "nmap", "dig", "curl", "openssl").forEach { proto ->
                        val selected = builderProto == proto
                        Surface(
                            color = if (selected) CyberCyan.copy(alpha = 0.22f) else DeepSpaceNavy,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (selected) CyberCyan else CardBorderBlue),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { builderProto = proto }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = proto,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) CyberCyan else MutedSteel
                                )
                            }
                        }
                    }
                }

                val builtCommand = buildInteractiveCommand(builderProto, builderTarget)
                OutlinedTextField(
                    value = builderTarget,
                    onValueChange = { builderTarget = it },
                    singleLine = true,
                    label = { Text("IP ou Domínio alvo", fontSize = 11.sp) },
                    supportingText = {
                        Text(
                            text = "Comando: $builtCommand",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            color = EmeraldLive,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        color = IceWhite
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CyberCyan,
                        unfocusedBorderColor = CardBorderBlue,
                        focusedContainerColor = DeepSpaceNavy,
                        unfocusedContainerColor = DeepSpaceNavy
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("termux_builder_target_input")
                )

                Button(
                    onClick = {
                        if (!compat.runCommandPermissionGranted && compat.termuxInstalled) {
                            onRequestRunCommandPermission()
                            feedbackBanner = "Conceda RUN_COMMAND para espelhar no Termux; executando no App..."
                        } else {
                            feedbackBanner = "Executado nos painéis e enviado ao Termux: $builtCommand"
                        }
                        onSendCommandToTermuxAndApp(builtCommand)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberCyan,
                        contentColor = DeepSpaceNavy
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("termux_builder_run_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Executar no Termux e no App",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Rodar Termux + Painéis RotaNet",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Live Termux Output Preview (when available)
        if (terminalState.lastTermuxStdout.isNotBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = ElevatedSlate),
                border = BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "ÚLTIMA SAÍDA RECEBIDA DO TERMUX",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldLive
                        )
                        OutlinedButton(
                            onClick = {
                                copyToClipboard(
                                    label = "Saída Termux",
                                    text = terminalState.lastTermuxStdout,
                                    bannerMsg = "Saída do Termux copiada!"
                                )
                            },
                            border = BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.65f)),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copiar saída do Termux",
                                tint = EmeraldLive,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Copiar", fontSize = 10.5.sp, color = EmeraldLive)
                        }
                    }
                    Surface(
                        color = DeepSpaceNavy,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, CardBorderBlue)
                    ) {
                        Text(
                            text = terminalState.lastTermuxStdout.take(700),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            color = IceWhite.copy(alpha = 0.9f),
                            maxLines = 8,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp)
                        )
                    }
                }
            }
        }

        // Termux Hook Setup + 1-Tap Recovery
        Card(
            colors = CardDefaults.cardColors(containerColor = ElevatedSlate),
            border = BorderStroke(1.dp, AmberPacket.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "LIGAR TERMUX → ROTANET (HOOK AUTOMÁTICO)",
                    style = MaterialTheme.typography.labelSmall,
                    color = AmberPacket
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Instale ~/.rotanet_bridge.sh no Termux (bash & zsh). Toda vez que rodar ping, tracert, nmap, dig, curl ou 'rotanet <alvo>' no Termux, este app sincroniza Mapa 3D, Packet Tracer, OSI e Segurança.",
                    fontSize = 11.sp,
                    color = IceWhite.copy(alpha = 0.9f)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            if (!compat.runCommandPermissionGranted && compat.termuxInstalled) {
                                onRequestRunCommandPermission()
                            } else {
                                onInstallTermuxHook()
                                feedbackBanner = "Instalando ~/.rotanet_bridge.sh via IPC RUN_COMMAND..."
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldLive,
                            contentColor = DeepSpaceNavy
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("termux_install_hook_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = "Instalar hook via IPC",
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Instalar via IPC", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            copyToClipboard("RotaNet Bridge Setup", TermuxBridge.buildOneLineSetupCommand())
                            onOpenExternalTermux()
                        },
                        border = BorderStroke(1.dp, AmberPacket),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("termux_copy_setup_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copiar comando 1-linha e abrir Termux",
                            tint = AmberPacket,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copiar & Abrir", fontSize = 11.sp, color = AmberPacket)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { showHookScript = !showHookScript }
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                ) {
                    Text(
                        text = if (showHookScript) "Ocultar script ~/.rotanet_bridge.sh" else "Ver script ~/.rotanet_bridge.sh",
                        fontSize = 11.sp,
                        color = CyberCyan
                    )
                }
                AnimatedVisibility(visible = showHookScript) {
                    Surface(
                        color = DeepSpaceNavy,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, CardBorderBlue)
                    ) {
                        Text(
                            text = TermuxBridge.buildTermuxHookScript(),
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.5.sp,
                            color = MutedSteel,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
        }

        // Clipboard / Shared Output Importer
        Card(
            colors = CardDefaults.cardColors(containerColor = ElevatedSlate),
            border = BorderStroke(1.dp, CardBorderBlue),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "IMPORTAR SAÍDA OU COMANDO DO TERMUX",
                    style = MaterialTheme.typography.labelSmall,
                    color = IndigoNode
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Selecione o texto no Termux e use 'Compartilhar → RotaNet' ou cole abaixo:",
                    fontSize = 11.sp,
                    color = MutedSteel
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = pasteInput,
                    onValueChange = { pasteInput = it },
                    placeholder = {
                        Text("Ex.: PING 8.8.8.8 ... ou tracert google.com", fontSize = 11.sp)
                    },
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = JetBrainsMonoFamily,
                        color = IceWhite
                    ),
                    maxLines = 3,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = IndigoNode,
                        unfocusedBorderColor = CardBorderBlue,
                        focusedContainerColor = DeepSpaceNavy,
                        unfocusedContainerColor = DeepSpaceNavy
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { pasteFromClipboardAndImport() },
                        border = BorderStroke(1.dp, CyberCyan),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("termux_paste_clipboard_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = "Colar da área de transferência",
                            tint = CyberCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Colar & Sincronizar", fontSize = 11.sp, color = CyberCyan)
                    }
                    Button(
                        onClick = {
                            val ok = onImportFromTermuxText(pasteInput)
                            feedbackBanner = if (ok) {
                                "Sincronizado com sucesso!"
                            } else {
                                "Cole um comando (ping/tracert/nmap) ou saída do Termux válida."
                            }
                        },
                        enabled = pasteInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoNode, contentColor = DeepSpaceNavy),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("termux_import_text_button")
                    ) {
                        Text("Executar no App", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Jump straight to synced dashboards
        Card(
            colors = CardDefaults.cardColors(containerColor = ElevatedSlate),
            border = BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "ABRIR PAINÉIS JÁ PREPARADOS PARA '$cleanTargetHost'",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldLive
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "Packet Tracer" to VisualizationTab.PACKET_TRACER,
                        "Mapa 3D" to VisualizationTab.MAP_GEO,
                        "Camadas OSI" to VisualizationTab.DETAILS,
                        "Segurança" to VisualizationTab.SECURITY
                    ).forEach { (label, tab) ->
                        Surface(
                            color = EmeraldLive.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenDashboard(tab) }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp)) {
                                Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldLive)
                            }
                        }
                    }
                }
            }
        }

        // Synced Bridge Event History
        if (terminalState.bridgeEvents.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = ElevatedSlate),
                border = BorderStroke(1.dp, CardBorderBlue),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "EVENTOS SINCRONIZADOS (${terminalState.bridgeEvents.size})",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyberCyan
                    )
                    terminalState.bridgeEvents.take(6).forEach { evt ->
                        Surface(
                            color = DeepSpaceNavy,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, CardBorderBlue)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "${evt.sourceLabel} • ${evt.commandType.label}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = EmeraldLive
                                    )
                                    Text(
                                        text = evt.timestampLabel,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.sp,
                                        color = MutedSteel
                                    )
                                }
                                Text(
                                    text = "$ ${evt.rawCommand}",
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    color = CyberCyan
                                )
                                Text(
                                    text = evt.outputPreview,
                                    fontSize = 10.sp,
                                    color = MutedSteel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
private fun CompatibilityRow(
    title: String,
    subtitle: String,
    ok: Boolean,
    warning: Boolean = false
) {
    val icon = when {
        ok -> Icons.Rounded.CheckCircle
        warning -> Icons.Rounded.WarningAmber
        else -> Icons.Rounded.ErrorOutline
    }
    val tint: Color = when {
        ok -> EmeraldLive
        warning -> AmberPacket
        else -> ElectricCoral
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = title,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = IceWhite
            )
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = MutedSteel
            )
        }
    }
}

@Composable
private fun AptPackageManagerSheetContent(
    terminalState: LinuxTerminalState,
    onUpdateIndex: () -> Unit,
    onInstallPackage: (String) -> Unit,
    onRemovePackage: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .testTag("apt_manager_sheet")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Gerenciador APT (Armazenamento Interno)",
                    style = MaterialTheme.typography.titleMedium,
                    color = IceWhite
                )
                Text(
                    text = "Índice: ${terminalState.aptIndexUpdatedAt} • Livre: ${terminalState.storageStats.freeStorageMb} MB",
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedSteel
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = onUpdateIndex,
                border = BorderStroke(1.dp, CyberCyan),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("apt_sheet_update_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Atualizar índice APT",
                    tint = CyberCyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("apt update", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, color = CyberCyan)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = CardBorderBlue)
        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(420.dp)
        ) {
            items(LinuxTerminalEngine.APT_CATALOG, key = { it.name }) { pkg ->
                val isInstalled = pkg.name in terminalState.installedPackages
                AptPackageRow(
                    pkg = pkg,
                    isInstalled = isInstalled,
                    onInstall = { onInstallPackage(pkg.name) },
                    onRemove = { onRemovePackage(pkg.name) }
                )
            }
        }
    }
}

@Composable
private fun AptPackageRow(
    pkg: AptPackageSpec,
    isInstalled: Boolean,
    onInstall: () -> Unit,
    onRemove: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = ElevatedSlate),
        border = BorderStroke(1.dp, if (isInstalled) EmeraldLive.copy(alpha = 0.5f) else CardBorderBlue),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = pkg.name,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = IceWhite
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        color = DeepSpaceNavy,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "${pkg.sizeKb} KB",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.5.sp,
                            color = CyberCyan,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = pkg.summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSteel,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Comandos: ${pkg.commandsProvided.joinToString(", ")}",
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    color = EmeraldLive
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            when {
                pkg.isPreinstalled -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Pacote base instalado",
                            tint = EmeraldLive,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Base",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = EmeraldLive
                        )
                    }
                }
                isInstalled -> {
                    OutlinedButton(
                        onClick = onRemove,
                        border = BorderStroke(1.dp, ElectricCoral.copy(alpha = 0.8f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("apt_remove_${pkg.name}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remover ${pkg.name}",
                            tint = ElectricCoral,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Remover", fontSize = 11.sp, color = ElectricCoral)
                    }
                }
                else -> {
                    Button(
                        onClick = onInstall,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberCyan,
                            contentColor = DeepSpaceNavy
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("apt_install_${pkg.name}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Instalar ${pkg.name}",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Instalar", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
