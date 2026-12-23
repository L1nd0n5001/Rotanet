package com.example.network

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.ParsedTermuxCommand
import com.example.model.TermuxCommandType
import com.example.model.TermuxCompatibilityReport
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicInteger

data class TermuxIncomingPayload(
    val parsed: ParsedTermuxCommand,
    val stdout: String = "",
    val stderr: String = "",
    val exitCode: Int? = null,
    val latencyMs: Long? = null
)

data class TermuxDispatchResult(
    val dispatched: Boolean,
    val message: String,
    val needsRuntimePermission: Boolean = false,
    val needsExternalAppsPermission: Boolean = false,
    val detectedPackage: String = "com.termux"
)

object TermuxBridgeBus {
    private val _incomingEvents = MutableSharedFlow<TermuxIncomingPayload>(extraBufferCapacity = 32)
    val incomingEvents: SharedFlow<TermuxIncomingPayload> = _incomingEvents.asSharedFlow()

    fun emitIncoming(payload: TermuxIncomingPayload) {
        _incomingEvents.tryEmit(payload)
    }
}

class TermuxSyncReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val rawCommand = intent.getStringExtra(EXTRA_ORIG_CMD).orEmpty()
        val target = intent.getStringExtra(EXTRA_ORIG_TARGET).orEmpty()
        val sentAtMs = intent.getLongExtra(EXTRA_SENT_AT_MS, 0L)
        val latencyMs = if (sentAtMs > 0L) (System.currentTimeMillis() - sentAtMs).coerceAtLeast(1L) else null

        val resultBundle = intent.getBundleExtra("result")
        val stdout = resultBundle?.getString("stdout").orEmpty()
        val stderr = resultBundle?.getString("stderr").orEmpty()
        val exitCode = if (resultBundle?.containsKey("exitCode") == true) {
            resultBundle.getInt("exitCode", 0)
        } else {
            null
        }
        val errMsg = resultBundle?.getString("errmsg").orEmpty()

        val combinedSnippet = listOf(stdout, stderr, errMsg)
            .filter { it.isNotBlank() }
            .joinToString("\n")

        val parsed = TermuxBridge.parseCommandString(rawCommand)?.copy(
            source = "Termux RUN_COMMAND",
            outputSnippet = combinedSnippet
        ) ?: ParsedTermuxCommand(
            type = TermuxCommandType.CUSTOM,
            rawCommand = rawCommand.ifBlank { "termux-callback" },
            target = target,
            outputSnippet = combinedSnippet,
            source = "Termux RUN_COMMAND"
        )

        TermuxBridgeBus.emitIncoming(
            TermuxIncomingPayload(
                parsed = parsed,
                stdout = stdout,
                stderr = listOf(stderr, errMsg).filter { it.isNotBlank() }.joinToString("\n"),
                exitCode = exitCode,
                latencyMs = latencyMs
            )
        )
    }

    companion object {
        const val EXTRA_ORIG_CMD = "rotanet_orig_cmd"
        const val EXTRA_ORIG_TARGET = "rotanet_orig_target"
        const val EXTRA_SENT_AT_MS = "rotanet_sent_at_ms"
    }
}

object TermuxBridge {

    const val TERMUX_PACKAGE = "com.termux"
    const val TERMUX_NIGHTLY_PACKAGE = "com.termux.nightly"
    const val TERMUX_RUN_COMMAND_PERMISSION = "com.termux.permission.RUN_COMMAND"
    private const val TERMUX_RUN_COMMAND_ACTION = "com.termux.RUN_COMMAND"
    private const val TERMUX_RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService"

    private val requestCodeSeq = AtomicInteger(1000)

    private val VALUE_FLAGS = setOf(
        "-c", "-i", "-w", "-W", "-t", "-s", "-m", "-n", "-p", "-q",
        "-H", "-A", "-X", "-d", "-o", "-O", "-u", "-connect", "-servername"
    )

    fun detectCompatibility(
        context: Context,
        externalAppsBlockedHint: Boolean = false,
        lastLatencyMs: Long? = null,
        lastDispatchSuccess: Boolean? = null
    ): TermuxCompatibilityReport {
        val pm = context.packageManager
        val resolvedService = runCatching {
            @Suppress("DEPRECATION")
            pm.resolveService(Intent(TERMUX_RUN_COMMAND_ACTION), 0)
        }.getOrNull()

        val candidatePackages = listOfNotNull(
            resolvedService?.serviceInfo?.packageName,
            TERMUX_PACKAGE,
            TERMUX_NIGHTLY_PACKAGE
        ).distinct()

        var detectedPkg = ""
        var versionName = ""
        for (pkg in candidatePackages) {
            val info = runCatching {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }.getOrNull()
            if (info != null) {
                detectedPkg = pkg
                versionName = info.versionName.orEmpty()
                break
            }
        }

        if (detectedPkg.isBlank()) {
            val fallbackLaunchPkg = candidatePackages.firstOrNull { pkg ->
                runCatching { pm.getLaunchIntentForPackage(pkg) != null }.getOrDefault(false)
            }
            if (!fallbackLaunchPkg.isNullOrBlank()) {
                detectedPkg = fallbackLaunchPkg
            }
        }

        val installed = detectedPkg.isNotBlank()
        val serviceFound = resolvedService != null || (installed && runCatching {
            val svcIntent = Intent(TERMUX_RUN_COMMAND_ACTION).apply {
                component = ComponentName(detectedPkg, TERMUX_RUN_COMMAND_SERVICE)
            }
            @Suppress("DEPRECATION")
            pm.resolveService(svcIntent, 0) != null
        }.getOrDefault(false))

        val permGranted = ContextCompat.checkSelfPermission(
            context,
            TERMUX_RUN_COMMAND_PERMISSION
        ) == PackageManager.PERMISSION_GRANTED

        val note = when {
            !installed -> "Termux não detectado neste aparelho. Instale via F-Droid ou GitHub."
            !permGranted -> "Permissão Android RUN_COMMAND pendente — toque em 'Conceder Permissão'."
            externalAppsBlockedHint -> "Habilite 'allow-external-apps=true' em ~/.termux/termux.properties (copie o comando 1-linha)."
            !serviceFound -> "Serviço RUN_COMMAND não exposto pela versão instalada do Termux."
            else -> "100% compatível ($detectedPkg${if (versionName.isNotBlank()) " v$versionName" else ""}) • IPC pronto."
        }

        return TermuxCompatibilityReport(
            termuxInstalled = installed,
            detectedPackage = detectedPkg,
            versionName = versionName,
            runCommandServiceAvailable = serviceFound,
            runCommandPermissionGranted = permGranted,
            externalAppsLikelyBlocked = externalAppsBlockedHint,
            lastLatencyMs = lastLatencyMs,
            lastDispatchSuccess = lastDispatchSuccess,
            diagnosticNote = note
        )
    }

    fun getLaunchIntentForDetectedTermux(context: Context): Intent? {
        val compat = detectCompatibility(context)
        val pkg = compat.detectedPackage.ifBlank { TERMUX_PACKAGE }
        return runCatching { context.packageManager.getLaunchIntentForPackage(pkg) }.getOrNull()
    }

    fun parseCommandString(raw: String): ParsedTermuxCommand? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val tokens = LinuxTerminalEngine.tokenizeShellArgs(trimmed)
        if (tokens.isEmpty()) return null

        val cmd = tokens.first().lowercase()
        val args = tokens.drop(1)

        val type = when (cmd) {
            "ping", "ping6" -> TermuxCommandType.PING
            "traceroute", "tracert", "tracepath", "mtr" -> TermuxCommandType.TRACEROUTE
            "dig", "nslookup", "host" -> TermuxCommandType.DNS_LOOKUP
            "nmap" -> TermuxCommandType.NMAP
            "curl", "wget" -> TermuxCommandType.HTTP_CURL
            "openssl" -> TermuxCommandType.TLS_OPENSSL
            "rotanet" -> TermuxCommandType.TRACEROUTE
            else -> return null
        }

        val target = extractTargetFromArgs(type, args) ?: return null
        return ParsedTermuxCommand(
            type = type,
            rawCommand = trimmed,
            target = target,
            source = "Terminal"
        )
    }

    private fun extractTargetFromArgs(type: TermuxCommandType, args: List<String>): String? {
        if (args.isEmpty()) return null
        val candidates = mutableListOf<String>()
        var skipNext = false
        for (arg in args) {
            if (skipNext) {
                if (type == TermuxCommandType.TLS_OPENSSL && arg.contains(":")) {
                    candidates.add(arg.substringBefore(":"))
                }
                skipNext = false
                continue
            }
            if (arg in VALUE_FLAGS) {
                skipNext = true
                continue
            }
            if (arg.startsWith("-")) continue
            if (type == TermuxCommandType.TLS_OPENSSL && arg == "s_client") continue
            candidates.add(arg)
        }
        val rawTarget = candidates.lastOrNull { it.isNotBlank() } ?: return null
        return if (type == TermuxCommandType.HTTP_CURL) {
            if (rawTarget.contains("://")) rawTarget else "https://$rawTarget"
        } else {
            normalizeHostOrIp(rawTarget)
        }
    }

    fun normalizeHostOrIp(raw: String): String {
        return raw.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore(":")
            .trim()
    }

    fun parseDeepLinkUri(uriString: String, extraOutput: String? = null): ParsedTermuxCommand? {
        val uri = runCatching { URI(uriString.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals("rotanet", ignoreCase = true)) return null

        val params = parseQueryParams(uri.rawQuery.orEmpty())
        val rawCmd = params["raw"].orEmpty().trim()
        val cmdName = params["cmd"].orEmpty().ifBlank { params["exec"].orEmpty() }.trim()
        val targetParam = params["target"].orEmpty().ifBlank { params["host"].orEmpty() }.trim()
        val source = params["source"].orEmpty().ifBlank { "Termux Link" }
        val output = extraOutput?.takeIf { it.isNotBlank() } ?: params["output"].orEmpty()

        if (rawCmd.isNotBlank()) {
            parseCommandString(rawCmd)?.let { parsed ->
                return parsed.copy(source = source, outputSnippet = output)
            }
        }

        val combined = listOf(cmdName, targetParam).filter { it.isNotBlank() }.joinToString(" ")
        if (combined.isNotBlank()) {
            parseCommandString(combined)?.let { parsed ->
                return parsed.copy(source = source, outputSnippet = output)
            }
        }

        if (targetParam.isNotBlank()) {
            return ParsedTermuxCommand(
                type = TermuxCommandType.TRACEROUTE,
                rawCommand = "tracert $targetParam",
                target = normalizeHostOrIp(targetParam),
                outputSnippet = output,
                source = source
            )
        }
        return null
    }

    fun parseSharedOutputOrText(text: String): ParsedTermuxCommand? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null

        if (trimmed.startsWith("rotanet://", ignoreCase = true)) {
            return parseDeepLinkUri(trimmed)
        }

        Regex("PING\\s+([^\\s(]+).*?(?:bytes\\s+of\\s+data|data\\s+bytes)", RegexOption.IGNORE_CASE).find(trimmed)?.let { m ->
            val host = normalizeHostOrIp(m.groupValues[1])
            return ParsedTermuxCommand(
                type = TermuxCommandType.PING,
                rawCommand = "ping $host",
                target = host,
                outputSnippet = trimmed.take(1500),
                source = "Termux Output"
            )
        }

        Regex("(?:traceroute|tracepath)\\s+to\\s+([^\\s(,]+)", RegexOption.IGNORE_CASE).find(trimmed)?.let { m ->
            val host = normalizeHostOrIp(m.groupValues[1])
            return ParsedTermuxCommand(
                type = TermuxCommandType.TRACEROUTE,
                rawCommand = "traceroute $host",
                target = host,
                outputSnippet = trimmed.take(1500),
                source = "Termux Output"
            )
        }

        Regex("Nmap\\s+scan\\s+report\\s+for\\s+([^\\s(]+)", RegexOption.IGNORE_CASE).find(trimmed)?.let { m ->
            val host = normalizeHostOrIp(m.groupValues[1])
            return ParsedTermuxCommand(
                type = TermuxCommandType.NMAP,
                rawCommand = "nmap $host",
                target = host,
                outputSnippet = trimmed.take(1500),
                source = "Termux Output"
            )
        }

        Regex(";+\\s*<<>>.*?<<>>\\s+([^\\s]+)", RegexOption.IGNORE_CASE).find(trimmed)?.let { m ->
            val host = normalizeHostOrIp(m.groupValues[1])
            return ParsedTermuxCommand(
                type = TermuxCommandType.DNS_LOOKUP,
                rawCommand = "dig $host",
                target = host,
                outputSnippet = trimmed.take(1500),
                source = "Termux Output"
            )
        }

        val firstLine = trimmed.lineSequence().firstOrNull()?.trim().orEmpty()
        parseCommandString(firstLine)?.let {
            return it.copy(source = "Termux Share/Cola", outputSnippet = trimmed.take(1500))
        }

        val singleHost = Regex("\\b((?:\\d{1,3}\\.){3}\\d{1,3}|[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,})\\b").find(trimmed)?.groupValues?.get(1)
        if (!singleHost.isNullOrBlank()) {
            return ParsedTermuxCommand(
                type = TermuxCommandType.TRACEROUTE,
                rawCommand = "tracert $singleHost",
                target = singleHost,
                outputSnippet = trimmed.take(1500),
                source = "Termux Texto"
            )
        }

        return null
    }

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        rawQuery.split("&").forEach { pair ->
            if (pair.isBlank()) return@forEach
            val idx = pair.indexOf('=')
            val key = if (idx >= 0) pair.substring(0, idx) else pair
            val value = if (idx >= 0) pair.substring(idx + 1) else ""
            runCatching {
                result[URLDecoder.decode(key, "UTF-8")] = URLDecoder.decode(value, "UTF-8")
            }
        }
        return result
    }

    fun dispatchToTermux(
        context: Context,
        rawCommand: String,
        target: String,
        background: Boolean = true
    ): TermuxDispatchResult {
        val compat = detectCompatibility(context)
        if (!compat.termuxInstalled) {
            return TermuxDispatchResult(
                dispatched = false,
                message = "Termux não detectado neste aparelho. Instale via F-Droid ou GitHub."
            )
        }

        if (!compat.runCommandPermissionGranted) {
            return TermuxDispatchResult(
                dispatched = false,
                needsRuntimePermission = true,
                detectedPackage = compat.detectedPackage,
                message = "Conceda a permissão Android RUN_COMMAND para enviar comandos direto ao Termux."
            )
        }

        val pkg = compat.detectedPackage.ifBlank { TERMUX_PACKAGE }
        val callbackIntent = Intent(context, TermuxSyncReceiver::class.java).apply {
            action = "${context.packageName}.TERMUX_SYNC_RESULT"
            putExtra(TermuxSyncReceiver.EXTRA_ORIG_CMD, rawCommand)
            putExtra(TermuxSyncReceiver.EXTRA_ORIG_TARGET, target)
            putExtra(TermuxSyncReceiver.EXTRA_SENT_AT_MS, System.currentTimeMillis())
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCodeSeq.incrementAndGet(),
            callbackIntent,
            flags
        )

        val bashPath = "/data/data/$pkg/files/usr/bin/bash"
        val homeDir = "/data/data/$pkg/files/home"
        val shellCmd = buildTermuxRunnableShellCommand(rawCommand, pkg)

        val serviceIntent = Intent(TERMUX_RUN_COMMAND_ACTION).apply {
            component = ComponentName(pkg, TERMUX_RUN_COMMAND_SERVICE)
            putExtra("com.termux.RUN_COMMAND_PATH", bashPath)
            putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-lc", shellCmd))
            putExtra("com.termux.RUN_COMMAND_WORKDIR", homeDir)
            putExtra("com.termux.RUN_COMMAND_BACKGROUND", background)
            putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0")
            putExtra("com.termux.RUN_COMMAND_PENDING_INTENT", pendingIntent)
        }

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    context.startForegroundService(serviceIntent)
                } catch (_: IllegalStateException) {
                    // Fallback when OS restricts background FGS start
                    context.startService(serviceIntent)
                }
            } else {
                context.startService(serviceIntent)
            }
            TermuxDispatchResult(
                dispatched = true,
                detectedPackage = pkg,
                message = if (background) {
                    "Enviado para $pkg via IPC em 2º plano (aguardando retorno)."
                } else {
                    "Aberto no console interativo do $pkg."
                }
            )
        } catch (se: SecurityException) {
            val detail = se.message.orEmpty()
            val missingPerm = detail.contains("RUN_COMMAND", ignoreCase = true)
            TermuxDispatchResult(
                dispatched = false,
                needsRuntimePermission = missingPerm,
                needsExternalAppsPermission = !missingPerm,
                detectedPackage = pkg,
                message = if (missingPerm) {
                    "Permissão RUN_COMMAND recusada pelo Android — toque em 'Conceder Permissão'."
                } else {
                    "Termux bloqueou IPC externo: habilite 'allow-external-apps=true' em ~/.termux/termux.properties."
                }
            )
        } catch (e: Exception) {
            TermuxDispatchResult(
                dispatched = false,
                detectedPackage = pkg,
                message = "Falha ao contatar $pkg (${e.message ?: "serviço indisponível"})."
            )
        }
    }

    fun dispatchConnectionTest(context: Context): TermuxDispatchResult {
        return dispatchToTermux(
            context = context,
            rawCommand = "echo \"ROTANET_IPC_OK\" && uname -sm && whoami",
            target = "ipc-test",
            background = true
        )
    }

    fun buildTermuxRunnableShellCommand(
        rawCommand: String,
        termuxPackage: String = TERMUX_PACKAGE
    ): String {
        val prefix = "/data/data/$termuxPackage/files/usr"
        val envSetup = "export PREFIX=\"$prefix\"; export PATH=\"$prefix/bin:\$PATH\"; "
        val tokens = LinuxTerminalEngine.tokenizeShellArgs(rawCommand)
        val first = tokens.firstOrNull()?.lowercase().orEmpty()
        val args = tokens.drop(1).joinToString(" ")
        val body = when (first) {
            "tracert" -> "if command -v traceroute >/dev/null 2>&1; then traceroute $args; elif command -v tracepath >/dev/null 2>&1; then tracepath $args; else ping -c 4 $args; fi"
            "ping" -> if (tokens.any { it == "-c" }) rawCommand else "ping -c 4 $args"
            else -> rawCommand
        }
        return envSetup + body
    }

    fun installBridgeHookInTermux(context: Context, background: Boolean = true): TermuxDispatchResult {
        val oneLiner = buildOneLineSetupCommand()
        return dispatchToTermux(
            context = context,
            rawCommand = oneLiner,
            target = "bridge-setup",
            background = background
        )
    }

    fun extractIntentPayload(intent: Intent?): TermuxIncomingPayload? {
        if (intent == null) return null
        val extraOut = intent.getStringExtra("termux_output").orEmpty()
        val extraCmd = intent.getStringExtra("termux_cmd").orEmpty().trim()
        val extraTarget = intent.getStringExtra("termux_target").orEmpty().trim()
        val extraRaw = intent.getStringExtra("termux_raw").orEmpty().trim()

        if (extraRaw.isNotBlank() || (extraCmd.isNotBlank() && extraTarget.isNotBlank())) {
            val candidateRaw = extraRaw.ifBlank { "$extraCmd $extraTarget" }
            val parsed = parseCommandString(candidateRaw)?.copy(
                source = "Termux Hook",
                outputSnippet = extraOut
            ) ?: ParsedTermuxCommand(
                type = TermuxCommandType.TRACEROUTE,
                rawCommand = candidateRaw,
                target = normalizeHostOrIp(extraTarget.ifBlank { candidateRaw }),
                outputSnippet = extraOut,
                source = "Termux Hook"
            )
            return TermuxIncomingPayload(parsed = parsed, stdout = extraOut)
        }

        return when (intent.action) {
            Intent.ACTION_VIEW -> {
                val uriStr = intent.dataString ?: return null
                val parsed = parseDeepLinkUri(uriStr, extraOut) ?: return null
                TermuxIncomingPayload(parsed = parsed, stdout = extraOut)
            }
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                val parsed = parseSharedOutputOrText(text) ?: return null
                TermuxIncomingPayload(parsed = parsed, stdout = text)
            }
            else -> null
        }
    }

    fun buildTermuxHookScript(): String {
        return """
            # Ponte Bidirecional Termux <-> RotaNet (v2 - 100% compatível bash/zsh)
            _rotanet_extract_target() {
              local last=""
              local skip_next=0
              for arg in "${'$'}@"; do
                if [ "${'$'}skip_next" -eq 1 ]; then
                  skip_next=0
                  case "${'$'}arg" in
                    *:*) last="${'$'}{arg%%:*}" ;;
                  esac
                  continue
                fi
                case "${'$'}arg" in
                  -c|-i|-w|-W|-t|-s|-m|-n|-p|-q|-H|-A|-X|-d|-o|-O|-u|-connect|-servername)
                    skip_next=1
                    ;;
                  -*) ;;
                  s_client) ;;
                  *) last="${'$'}arg" ;;
                esac
              done
              echo "${'$'}last"
            }

            _rotanet_notify() {
              local cmd="${'$'}1"
              local target="${'$'}2"
              local out_file="${'$'}3"
              local raw_line="${'$'}4"
              [ -z "${'$'}target" ] && return 0
              local snippet=""
              [ -f "${'$'}out_file" ] && snippet="${'$'}(head -c 900 "${'$'}out_file" 2>/dev/null)"
              am start --activity-single-top -a android.intent.action.VIEW \
                -d "rotanet://sync?source=Termux" \
                --es "termux_cmd" "${'$'}cmd" \
                --es "termux_target" "${'$'}target" \
                --es "termux_raw" "${'$'}raw_line" \
                --es "termux_output" "${'$'}snippet" >/dev/null 2>&1 &
            }

            _rotanet_wrap() {
              local fn="${'$'}1"; shift
              local bin="${'$'}1"; shift
              local tmp="${'$'}(mktemp 2>/dev/null || echo /data/data/com.termux/files/usr/tmp/rotanet_${'$'}$.log)"
              local target="${'$'}(_rotanet_extract_target "${'$'}@")"
              command "${'$'}bin" "${'$'}@" 2>&1 | tee "${'$'}tmp"
              local rc=${'$'}?
              _rotanet_notify "${'$'}fn" "${'$'}target" "${'$'}tmp" "${'$'}fn ${'$'}*"
              rm -f "${'$'}tmp"
              return ${'$'}rc
            }

            rotanet() {
              local target="${'$'}(_rotanet_extract_target "${'$'}@")"
              [ -z "${'$'}target" ] && { echo "Uso: rotanet <dominio-ou-ip>"; return 1; }
              _rotanet_notify "tracert" "${'$'}target" "" "tracert ${'$'}target"
              echo "[RotaNet] Sincronizado: ${'$'}target"
            }

            ping() { _rotanet_wrap ping ping "${'$'}@"; }
            ping6() { _rotanet_wrap ping6 ping6 "${'$'}@"; }
            traceroute() { _rotanet_wrap traceroute traceroute "${'$'}@"; }
            tracepath() { _rotanet_wrap tracepath tracepath "${'$'}@"; }
            mtr() { _rotanet_wrap mtr mtr "${'$'}@"; }
            tracert() {
              local tmp="${'$'}(mktemp 2>/dev/null || echo /data/data/com.termux/files/usr/tmp/rotanet_${'$'}$.log)"
              local target="${'$'}(_rotanet_extract_target "${'$'}@")"
              if command -v traceroute >/dev/null 2>&1; then
                command traceroute "${'$'}@" 2>&1 | tee "${'$'}tmp"
              elif command -v tracepath >/dev/null 2>&1; then
                command tracepath "${'$'}@" 2>&1 | tee "${'$'}tmp"
              else
                command ping -c 4 "${'$'}@" 2>&1 | tee "${'$'}tmp"
              fi
              _rotanet_notify "tracert" "${'$'}target" "${'$'}tmp" "tracert ${'$'}*"
              rm -f "${'$'}tmp"
            }
            nmap() { _rotanet_wrap nmap nmap "${'$'}@"; }
            dig() { _rotanet_wrap dig dig "${'$'}@"; }
            nslookup() { _rotanet_wrap nslookup nslookup "${'$'}@"; }
            host() { _rotanet_wrap host host "${'$'}@"; }
            curl() { _rotanet_wrap curl curl "${'$'}@"; }
            wget() { _rotanet_wrap wget wget "${'$'}@"; }
            openssl() { _rotanet_wrap openssl openssl "${'$'}@"; }
        """.trimIndent()
    }

    fun buildOneLineSetupCommand(): String {
        val b64 = encodeBase64((buildTermuxHookScript() + "\n").toByteArray(Charsets.UTF_8))
        return "mkdir -p ~/.termux && (grep -q 'allow-external-apps=true' ~/.termux/termux.properties 2>/dev/null || echo 'allow-external-apps=true' >> ~/.termux/termux.properties) && echo '$b64' | base64 -d > ~/.rotanet_bridge.sh && (grep -q 'rotanet_bridge.sh' ~/.bashrc 2>/dev/null || echo 'source ~/.rotanet_bridge.sh' >> ~/.bashrc) && ( [ -f ~/.zshrc ] && (grep -q 'rotanet_bridge.sh' ~/.zshrc 2>/dev/null || echo 'source ~/.rotanet_bridge.sh' >> ~/.zshrc) || true ) && . ~/.rotanet_bridge.sh && (command -v termux-reload-settings >/dev/null 2>&1 && termux-reload-settings || true) && echo 'Ponte Termux <-> RotaNet instalada!'"
    }

    private fun encodeBase64(bytes: ByteArray): String {
        val table = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val sb = StringBuilder(((bytes.size + 2) / 3) * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val hasB1 = i + 1 < bytes.size
            val hasB2 = i + 2 < bytes.size
            val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            sb.append(table[(triple shr 18) and 0x3F])
            sb.append(table[(triple shr 12) and 0x3F])
            sb.append(if (hasB1) table[(triple shr 6) and 0x3F] else '=')
            sb.append(if (hasB2) table[triple and 0x3F] else '=')
            i += 3
        }
        return sb.toString()
    }
}
