package com.example.network

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import android.os.StatFs
import com.example.model.AptPackageSpec
import com.example.model.DeviceStorageStats
import com.example.model.TerminalLineKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class TerminalOutputChunk(
    val text: String,
    val kind: TerminalLineKind = TerminalLineKind.OUTPUT
)

data class TerminalExecutionSummary(
    val newWorkingDir: String,
    val installedPackages: Set<String>,
    val storageStats: DeviceStorageStats,
    val aptUpdatedAt: String? = null,
    val clearConsole: Boolean = false
)

class LinuxTerminalEngine(private val context: Context) {

    private val rootFsDir: File by lazy { File(context.filesDir, "linux_rootfs") }
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    val hostLabel: String by lazy {
        Build.MODEL.orEmpty()
            .trim()
            .lowercase()
            .replace(Regex("[^a-z0-9-]"), "-")
            .trim('-')
            .ifBlank { "android-linux" }
    }

    fun isTermuxInstalled(): Boolean {
        return TermuxBridge.detectCompatibility(context).termuxInstalled
    }

    fun ensureRootFsInitialized(): Pair<Set<String>, DeviceStorageStats> {
        val dirs = listOf(
            "home/aluno",
            "etc/apt",
            "var/lib/apt/lists",
            "var/lib/dpkg",
            "usr/bin",
            "usr/share/doc",
            "tmp"
        )
        dirs.forEach { rel ->
            File(rootFsDir, rel).mkdirs()
        }

        val osRelease = File(rootFsDir, "etc/os-release")
        if (!osRelease.exists()) {
            osRelease.writeText(
                """
                NAME="RotaNet Linux (Android Kernel)"
                VERSION="12.0 (Android API ${Build.VERSION.SDK_INT})"
                ID=android-linux
                PRETTY_NAME="RotaNet Android-Linux (${Build.MODEL})"
                HOME_URL="https://termux.dev"
                """.trimIndent() + "\n"
            )
        }

        val hostnameFile = File(rootFsDir, "etc/hostname")
        if (!hostnameFile.exists()) {
            hostnameFile.writeText("$hostLabel\n")
        }

        val sourcesList = File(rootFsDir, "etc/apt/sources.list")
        if (!sourcesList.exists()) {
            sourcesList.writeText(
                """
                # Repositório local + espelhos de verificação APT
                deb https://packages.termux.dev/apt/termux-main stable main
                deb https://deb.debian.org/debian bookworm main
                """.trimIndent() + "\n"
            )
        }

        val readmeFile = File(rootFsDir, "home/aluno/README.txt")
        if (!readmeFile.exists()) {
            readmeFile.writeText(
                """
                Bem-vindo ao Terminal Linux do RotaNet!
                Diretório raiz no armazenamento do celular: ${rootFsDir.absolutePath}

                Comandos úteis:
                  apt-get update              Atualiza índice de pacotes no armazenamento
                  apt-get install curl        Instala pacotes reais na pasta /usr/bin
                  apt-get install nmap-lite   Instala scanner TCP
                  apt list                    Lista pacotes disponíveis e instalados
                  ls -la / df -h / free -m    Inspeciona arquivos, disco e memória RAM
                  uname -a / neofetch         Mostra kernel Linux e hardware do aparelho
                """.trimIndent() + "\n"
            )
        }

        syncResolvConf()

        val dpkgStatus = File(rootFsDir, "var/lib/dpkg/status")
        if (!dpkgStatus.exists()) {
            val baseInstalled = APT_CATALOG.filter { it.isPreinstalled }
            dpkgStatus.writeText(renderDpkgStatus(baseInstalled.map { it.name }.toSet()))
        }

        val installed = readInstalledPackages()
        installed.forEach { pkgName ->
            APT_CATALOG.firstOrNull { it.name == pkgName }?.let { writePackageFiles(it) }
        }

        return installed to readStorageStats(installed.size)
    }

    fun writeSessionContextFile(
        target: String,
        destIp: String,
        gatewayIp: String,
        localIp: String,
        publicIp: String,
        wifiSsid: String,
        httpStatus: Int?
    ) {
        runCatching {
            ensureRootFsBaseExistsOnly()
            val envFile = File(rootFsDir, "home/aluno/.rotanet_session.env")
            envFile.parentFile?.mkdirs()
            envFile.writeText(
                """
                # Variáveis sincronizadas automaticamente com o RotaNet
                ROTANET_TARGET="$target"
                ROTANET_DEST_IP="$destIp"
                ROTANET_GATEWAY_IP="$gatewayIp"
                ROTANET_LOCAL_IP="$localIp"
                ROTANET_PUBLIC_IP="$publicIp"
                ROTANET_WIFI_SSID="$wifiSsid"
                ROTANET_HTTP_STATUS="${httpStatus ?: 0}"
                """.trimIndent() + "\n"
            )
        }
    }

    private fun syncResolvConf() {
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val lp = cm?.activeNetwork?.let { cm.getLinkProperties(it) }
            val dnsList = lp?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
            val content = if (dnsList.isNotEmpty()) {
                dnsList.joinToString("\n") { "nameserver $it" } + "\n"
            } else {
                "nameserver 8.8.8.8\nnameserver 1.1.1.1\n"
            }
            File(rootFsDir, "etc/resolv.conf").writeText(content)
        }
    }

    fun readInstalledPackages(): Set<String> {
        val statusFile = File(rootFsDir, "var/lib/dpkg/status")
        if (!statusFile.exists()) return APT_CATALOG.filter { it.isPreinstalled }.map { it.name }.toSet()
        val installed = linkedSetOf<String>()
        var currentPkg: String? = null
        statusFile.forEachLine { line ->
            when {
                line.startsWith("Package:") -> currentPkg = line.substringAfter("Package:").trim()
                line.startsWith("Status:") && line.contains("installed") -> {
                    currentPkg?.let { installed.add(it) }
                }
            }
        }
        if (installed.isEmpty()) {
            APT_CATALOG.filter { it.isPreinstalled }.forEach { installed.add(it.name) }
        }
        return installed
    }

    fun readStorageStats(installedCount: Int = readInstalledPackages().size): DeviceStorageStats {
        ensureRootFsBaseExistsOnly()
        val stat = runCatching { StatFs(rootFsDir.absolutePath) }.getOrNull()
        val freeMb = stat?.let { (it.availableBytes / (1024L * 1024L)) } ?: 0L
        val totalMb = stat?.let { (it.totalBytes / (1024L * 1024L)) } ?: 0L
        val usedBytes = dirSizeBytes(rootFsDir)
        val usedKb = (usedBytes / 1024L).coerceAtLeast(1L)

        return DeviceStorageStats(
            rootFsPath = rootFsDir.absolutePath,
            freeStorageMb = freeMb,
            totalStorageMb = totalMb,
            rootFsUsedKb = usedKb,
            installedPackageCount = installedCount
        )
    }

    private fun ensureRootFsBaseExistsOnly() {
        if (!rootFsDir.exists()) rootFsDir.mkdirs()
    }

    private fun dirSizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return dir.listFiles()?.sumOf { dirSizeBytes(it) } ?: 0L
    }

    private fun resolveVirtualFile(cwdVirtual: String, arg: String): Pair<File, String> {
        val rawPath = when {
            arg.isBlank() || arg == "~" -> "/home/aluno"
            arg.startsWith("~/") -> "/home/aluno/" + arg.removePrefix("~/")
            arg.startsWith("/") -> arg
            else -> "$cwdVirtual/$arg"
        }

        // System proc/sys/etc read-only pass-through when explicitly referencing OS /proc or /system
        if (rawPath.startsWith("/proc/") || rawPath == "/proc" || rawPath.startsWith("/system/")) {
            return File(rawPath) to rawPath
        }

        val segments = mutableListOf<String>()
        rawPath.split("/").forEach { seg ->
            when (seg) {
                "", "." -> Unit
                ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)
                else -> segments.add(seg)
            }
        }
        val normalizedVirtual = "/" + segments.joinToString("/")
        val realFile = if (segments.isEmpty()) {
            rootFsDir
        } else {
            File(rootFsDir, segments.joinToString("/"))
        }
        return realFile to normalizedVirtual
    }

    fun executeCommand(
        rawCommand: String,
        currentWorkingDir: String,
        commandHistory: List<String>
    ): Flow<Any> = flow {
        val installed = readInstalledPackages().toMutableSet()
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) {
            emit(TerminalExecutionSummary(currentWorkingDir, installed, readStorageStats(installed.size)))
            return@flow
        }

        // Support output redirection (> or >>) for Linux file creation
        val appendSplit = trimmed.split(">>", limit = 2)
        val overwriteSplit = if (appendSplit.size == 1) trimmed.split(">", limit = 2) else emptyList()

        if (appendSplit.size == 2 || overwriteSplit.size == 2) {
            val isAppend = appendSplit.size == 2
            val cmdPart = (if (isAppend) appendSplit[0] else overwriteSplit[0]).trim()
            val filePart = (if (isAppend) appendSplit[1] else overwriteSplit[1]).trim().removeSurrounding("\"")
            val (targetFile, targetVirtual) = resolveVirtualFile(currentWorkingDir, filePart)
            if (targetVirtual.startsWith("/proc")) {
                emit(TerminalOutputChunk("bash: $targetVirtual: Permissão negada (somente leitura)", TerminalLineKind.ERROR))
                emit(TerminalExecutionSummary(currentWorkingDir, installed, readStorageStats(installed.size)))
                return@flow
            }
            val collected = StringBuilder()
            runSingleCommand(cmdPart, currentWorkingDir, installed, commandHistory) { chunk ->
                collected.appendLine(chunk.text)
            }
            runCatching {
                targetFile.parentFile?.mkdirs()
                if (isAppend) {
                    targetFile.appendText(collected.toString())
                } else {
                    targetFile.writeText(collected.toString())
                }
                emit(TerminalOutputChunk("Gravado em $targetVirtual (${targetFile.length()} bytes)", TerminalLineKind.SUCCESS))
            }.onFailure {
                emit(TerminalOutputChunk("Erro ao gravar arquivo: ${it.message}", TerminalLineKind.ERROR))
            }
            emit(TerminalExecutionSummary(currentWorkingDir, installed, readStorageStats(installed.size)))
            return@flow
        }

        val summary = runSingleCommand(trimmed, currentWorkingDir, installed, commandHistory) { chunk ->
            emit(chunk)
        }
        emit(summary)
    }.flowOn(Dispatchers.IO)

    private suspend fun runSingleCommand(
        cmdLine: String,
        cwd: String,
        installed: MutableSet<String>,
        commandHistory: List<String>,
        emitOut: suspend (TerminalOutputChunk) -> Unit
    ): TerminalExecutionSummary {
        val tokens = tokenizeShellArgs(cmdLine)
        if (tokens.isEmpty()) {
            return TerminalExecutionSummary(cwd, installed, readStorageStats(installed.size))
        }

        var workingDir = cwd
        var aptUpdatedAt: String? = null
        var clearConsole = false

        val cmd = tokens[0]
        val args = tokens.drop(1)

        when (cmd) {
            "clear" -> {
                clearConsole = true
            }

            "help" -> {
                emitOut(TerminalOutputChunk("=== RotaNet Linux Shell (Armazenamento Interno + APT) ===", TerminalLineKind.INFO))
                emitOut(TerminalOutputChunk("Gerenciador de Pacotes (ARM/Android RootFS):"))
                emitOut(TerminalOutputChunk("  apt-get update               Atualiza catálogo no armazenamento"))
                emitOut(TerminalOutputChunk("  apt-get install <pacote>     Instala programa em /usr/bin"))
                emitOut(TerminalOutputChunk("  apt-get remove <pacote>      Remove programa do armazenamento"))
                emitOut(TerminalOutputChunk("  apt list | search <termo>    Lista / busca pacotes"))
                emitOut(TerminalOutputChunk("Sistema & Arquivos Linux:"))
                emitOut(TerminalOutputChunk("  ls, cd, pwd, cat, mkdir, touch, rm, cp, mv, echo, df, free, uname, ps, ip, env"))
                emitOut(TerminalOutputChunk("Ferramentas instaláveis via apt-get:"))
                emitOut(TerminalOutputChunk("  curl, wget, ping, traceroute, dig, nslookup, nc, nmap, openssl, neofetch, tree, htop, bc"))
            }

            "apt", "apt-get" -> {
                val res = handleAptCommand(args, installed, emitOut)
                aptUpdatedAt = res
            }

            "dpkg" -> {
                if (args.contains("-l") || args.contains("--list")) {
                    emitOut(TerminalOutputChunk("Desired=Unknown/Install/Remove | Status=Not/Inst", TerminalLineKind.INFO))
                    emitOut(TerminalOutputChunk("||/ Nome                 Versão       Descrição"))
                    emitOut(TerminalOutputChunk("+++-====================-============-================================="))
                    APT_CATALOG.filter { it.name in installed }.forEach { pkg ->
                        emitOut(
                            TerminalOutputChunk(
                                "ii  %-20s %-12s %s".format(pkg.name, pkg.version, pkg.summary.take(36)),
                                TerminalLineKind.SUCCESS
                            )
                        )
                    }
                } else {
                    emitOut(TerminalOutputChunk("Uso: dpkg -l  (ou use apt-get install/remove)", TerminalLineKind.INFO))
                }
            }

            "pwd" -> emitOut(TerminalOutputChunk(workingDir))

            "cd" -> {
                val targetArg = args.firstOrNull() ?: "~"
                val (file, virtual) = resolveVirtualFile(workingDir, targetArg)
                if (file.exists() && file.isDirectory) {
                    workingDir = virtual
                } else {
                    emitOut(TerminalOutputChunk("bash: cd: $targetArg: Arquivo ou diretório inexistente", TerminalLineKind.ERROR))
                }
            }

            "ls" -> {
                val showLong = args.any { it.startsWith("-") && (it.contains("l") || it.contains("a")) }
                val pathArg = args.firstOrNull { !it.startsWith("-") }.orEmpty()
                val (dirFile, virtual) = resolveVirtualFile(workingDir, pathArg)
                if (!dirFile.exists()) {
                    emitOut(TerminalOutputChunk("ls: não foi possível acessar '$pathArg': Arquivo ou diretório inexistente", TerminalLineKind.ERROR))
                } else if (dirFile.isFile) {
                    emitOut(TerminalOutputChunk("${dirFile.name} (${dirFile.length()} bytes)"))
                } else {
                    val entries = dirFile.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name })).orEmpty()
                    if (entries.isEmpty()) {
                        emitOut(TerminalOutputChunk("(diretório $virtual vazio)", TerminalLineKind.INFO))
                    } else if (showLong) {
                        val sdf = SimpleDateFormat("MMM dd HH:mm", Locale.getDefault())
                        emitOut(TerminalOutputChunk("total ${entries.size} ($virtual)", TerminalLineKind.INFO))
                        entries.forEach { f ->
                            val perms = if (f.isDirectory) "drwxr-xr-x" else if (f.parentFile?.name == "bin") "-rwxr-xr-x" else "-rw-r--r--"
                            val dateStr = sdf.format(Date(f.lastModified()))
                            emitOut(
                                TerminalOutputChunk(
                                    "$perms aluno aluno %8d %s %s%s".format(
                                        f.length(),
                                        dateStr,
                                        f.name,
                                        if (f.isDirectory) "/" else ""
                                    )
                                )
                            )
                        }
                    } else {
                        val line = entries.joinToString("  ") { if (it.isDirectory) "${it.name}/" else it.name }
                        emitOut(TerminalOutputChunk(line))
                    }
                }
            }

            "mkdir" -> {
                val targets = args.filter { !it.startsWith("-") }
                if (targets.isEmpty()) {
                    emitOut(TerminalOutputChunk("mkdir: falta operando", TerminalLineKind.ERROR))
                } else {
                    targets.forEach { t ->
                        val (file, virt) = resolveVirtualFile(workingDir, t)
                        if (file.mkdirs() || file.exists()) {
                            emitOut(TerminalOutputChunk("Diretório criado: $virt", TerminalLineKind.SUCCESS))
                        } else {
                            emitOut(TerminalOutputChunk("mkdir: erro ao criar '$t'", TerminalLineKind.ERROR))
                        }
                    }
                }
            }

            "touch" -> {
                val targets = args.filter { !it.startsWith("-") }
                targets.forEach { t ->
                    val (file, virt) = resolveVirtualFile(workingDir, t)
                    runCatching {
                        file.parentFile?.mkdirs()
                        if (!file.exists()) file.createNewFile() else file.setLastModified(System.currentTimeMillis())
                        emitOut(TerminalOutputChunk("Arquivo atualizado: $virt", TerminalLineKind.SUCCESS))
                    }.onFailure {
                        emitOut(TerminalOutputChunk("touch: ${it.message}", TerminalLineKind.ERROR))
                    }
                }
            }

            "cat", "head" -> {
                val pathArg = args.firstOrNull { !it.startsWith("-") }
                if (pathArg == null) {
                    emitOut(TerminalOutputChunk("Uso: $cmd <arquivo>", TerminalLineKind.ERROR))
                } else {
                    val (file, _) = resolveVirtualFile(workingDir, pathArg)
                    if (!file.exists() || !file.isFile) {
                        emitOut(TerminalOutputChunk("$cmd: $pathArg: Arquivo inexistente", TerminalLineKind.ERROR))
                    } else {
                        runCatching {
                            val lines = file.readLines()
                            val sliced = if (cmd == "head") lines.take(15) else lines.take(120)
                            sliced.forEach { emitOut(TerminalOutputChunk(it)) }
                            if (lines.size > sliced.size) {
                                emitOut(TerminalOutputChunk("... (${lines.size - sliced.size} linhas adicionais)", TerminalLineKind.INFO))
                            }
                        }.onFailure {
                            emitOut(TerminalOutputChunk("$cmd: sem permissão de leitura (${it.message})", TerminalLineKind.ERROR))
                        }
                    }
                }
            }

            "rm" -> {
                val recursive = args.any { it.startsWith("-") && (it.contains("r") || it.contains("R")) }
                val targets = args.filter { !it.startsWith("-") }
                targets.forEach { t ->
                    val (file, virt) = resolveVirtualFile(workingDir, t)
                    when {
                        virt == "/" || virt == "/home" || virt == "/home/aluno" ->
                            emitOut(TerminalOutputChunk("rm: protegido contra remoção da raiz '$virt'", TerminalLineKind.ERROR))
                        !file.exists() ->
                            emitOut(TerminalOutputChunk("rm: não foi possível remover '$t': Inexistente", TerminalLineKind.ERROR))
                        file.isDirectory && !recursive ->
                            emitOut(TerminalOutputChunk("rm: '$t' é um diretório (use rm -r)", TerminalLineKind.ERROR))
                        else -> {
                            val ok = if (file.isDirectory) file.deleteRecursively() else file.delete()
                            emitOut(
                                TerminalOutputChunk(
                                    if (ok) "Removido: $virt" else "Falha ao remover $virt",
                                    if (ok) TerminalLineKind.SUCCESS else TerminalLineKind.ERROR
                                )
                            )
                        }
                    }
                }
            }

            "cp", "mv" -> {
                val paths = args.filter { !it.startsWith("-") }
                if (paths.size < 2) {
                    emitOut(TerminalOutputChunk("$cmd: faltam argumentos (<origem> <destino>)", TerminalLineKind.ERROR))
                } else {
                    val (src, _) = resolveVirtualFile(workingDir, paths[0])
                    val (dstRaw, _) = resolveVirtualFile(workingDir, paths[1])
                    val dst = if (dstRaw.isDirectory) File(dstRaw, src.name) else dstRaw
                    if (!src.exists()) {
                        emitOut(TerminalOutputChunk("$cmd: '${paths[0]}' não encontrado", TerminalLineKind.ERROR))
                    } else {
                        runCatching {
                            dst.parentFile?.mkdirs()
                            src.copyRecursively(dst, overwrite = true)
                            if (cmd == "mv") src.deleteRecursively()
                            emitOut(TerminalOutputChunk("$cmd concluído: ${src.name} -> ${dst.name}", TerminalLineKind.SUCCESS))
                        }.onFailure {
                            emitOut(TerminalOutputChunk("$cmd erro: ${it.message}", TerminalLineKind.ERROR))
                        }
                    }
                }
            }

            "echo" -> {
                emitOut(TerminalOutputChunk(args.joinToString(" ")))
            }

            "whoami" -> emitOut(TerminalOutputChunk("aluno"))

            "hostname" -> emitOut(TerminalOutputChunk(hostLabel))

            "id" -> {
                val sysId = runSystemBinary(listOf("id")) ?: "uid=1000(aluno) gid=1000(aluno)"
                emitOut(TerminalOutputChunk(sysId))
            }

            "uname" -> {
                val sysUname = runSystemBinary(listOf("uname", "-a"))
                    ?: "Linux $hostLabel ${System.getProperty("os.version") ?: "kernel"} ${Build.SUPPORTED_ABIS.firstOrNull() ?: "aarch64"} Android"
                emitOut(TerminalOutputChunk(sysUname))
            }

            "date" -> {
                val now = SimpleDateFormat("EEE MMM dd HH:mm:ss zzz yyyy", Locale.getDefault()).format(Date())
                emitOut(TerminalOutputChunk(now))
            }

            "df" -> {
                val stats = readStorageStats(installed.size)
                val usedMb = (stats.totalStorageMb - stats.freeStorageMb).coerceAtLeast(0L)
                val pct = if (stats.totalStorageMb > 0) ((usedMb * 100) / stats.totalStorageMb) else 0L
                emitOut(TerminalOutputChunk("Sist. Arq.           Tam    Usado   Disp.  Uso% Montado em", TerminalLineKind.INFO))
                emitOut(
                    TerminalOutputChunk(
                        "/dev/block/data  %5dM  %5dM  %5dM  %3d%% /home/aluno (armazenamento celular)".format(
                            stats.totalStorageMb,
                            usedMb,
                            stats.freeStorageMb,
                            pct
                        )
                    )
                )
                emitOut(
                    TerminalOutputChunk(
                        "rootfs-apt       %5dK  %5dK      -    -  ${stats.rootFsPath}".format(
                            stats.rootFsUsedKb,
                            stats.rootFsUsedKb
                        )
                    )
                )
            }

            "free" -> {
                val memInfo = readProcMemInfo()
                emitOut(TerminalOutputChunk("              total        usada        livre   disponível", TerminalLineKind.INFO))
                emitOut(
                    TerminalOutputChunk(
                        "Mem:       %7dM     %7dM     %7dM     %7dM".format(
                            memInfo.totalMb,
                            memInfo.usedMb,
                            memInfo.freeMb,
                            memInfo.availMb
                        )
                    )
                )
            }

            "env", "printenv" -> {
                emitOut(TerminalOutputChunk("USER=aluno"))
                emitOut(TerminalOutputChunk("HOME=/home/aluno"))
                emitOut(TerminalOutputChunk("PWD=$workingDir"))
                emitOut(TerminalOutputChunk("HOSTNAME=$hostLabel"))
                emitOut(TerminalOutputChunk("SHELL=/system/bin/sh"))
                emitOut(TerminalOutputChunk("PATH=/usr/bin:/system/bin"))
                emitOut(TerminalOutputChunk("ROOTFS=${rootFsDir.absolutePath}"))
                emitOut(TerminalOutputChunk("TERM=xterm-256color"))
            }

            "history" -> {
                if (commandHistory.isEmpty()) {
                    emitOut(TerminalOutputChunk("(histórico vazio)", TerminalLineKind.INFO))
                } else {
                    commandHistory.takeLast(20).forEachIndexed { idx, h ->
                        emitOut(TerminalOutputChunk(" %3d  $h".format(idx + 1)))
                    }
                }
            }

            "ip" -> {
                val output = runSystemBinary(listOf("ip", "addr")) ?: formatJavaNetworkInterfaces()
                output.lines().take(30).forEach { emitOut(TerminalOutputChunk(it)) }
            }

            "ps" -> {
                val psOut = runSystemBinary(listOf("ps", "-A")) ?: runSystemBinary(listOf("ps"))
                if (psOut != null) {
                    psOut.lines().take(25).forEach { emitOut(TerminalOutputChunk(it)) }
                } else {
                    emitOut(TerminalOutputChunk("PID   TTY     CMD\n${android.os.Process.myPid()}  pts/0   rotanet-linux-shell"))
                }
            }

            // APT-installable tools
            "ping" -> requirePackage("iputils-ping", installed, emitOut) {
                val host = args.lastOrNull { !it.startsWith("-") }
                if (host.isNullOrBlank()) {
                    emitOut(TerminalOutputChunk("Uso: ping <ip_ou_dominio>", TerminalLineKind.ERROR))
                } else {
                    val out = runSystemBinary(listOf("ping", "-c", "4", "-W", "2", host))
                    if (out != null) {
                        out.lines().forEach { emitOut(TerminalOutputChunk(it)) }
                    } else {
                        emitOut(TerminalOutputChunk("ping: sem resposta ICMP de $host", TerminalLineKind.ERROR))
                    }
                }
            }

            "traceroute", "tracert" -> requirePackage("traceroute", installed, emitOut) {
                val host = args.lastOrNull { !it.startsWith("-") }
                if (host.isNullOrBlank()) {
                    emitOut(TerminalOutputChunk("Uso: $cmd <ip_ou_dominio>", TerminalLineKind.ERROR))
                } else {
                    val ip = runCatching { InetAddress.getByName(host).hostAddress }.getOrNull() ?: host
                    emitOut(TerminalOutputChunk("$cmd para $host ($ip), máximo 10 saltos:", TerminalLineKind.INFO))
                    for (ttl in 1..10) {
                        val out = runSystemBinary(listOf("ping", "-c", "1", "-t", ttl.toString(), "-W", "1", ip)).orEmpty()
                        val fromMatch = Regex("From\\s+([0-9.]+).*?(?:ttl exceeded|time to live exceeded)", RegexOption.IGNORE_CASE).find(out)
                        val replyMatch = Regex("bytes from\\s+([0-9.]+).*?time=([0-9.]+)\\s*ms", RegexOption.IGNORE_CASE).find(out)
                        when {
                            replyMatch != null -> {
                                emitOut(TerminalOutputChunk("%2d  %s  %s ms [DESTINO]".format(ttl, replyMatch.groupValues[1], replyMatch.groupValues[2]), TerminalLineKind.SUCCESS))
                                break
                            }
                            fromMatch != null -> {
                                val rtt = Regex("time=([0-9.]+)\\s*ms", RegexOption.IGNORE_CASE).find(out)?.groupValues?.get(1) ?: "-"
                                emitOut(TerminalOutputChunk("%2d  %s  %s ms".format(ttl, fromMatch.groupValues[1], rtt)))
                            }
                            else -> emitOut(TerminalOutputChunk("%2d  * * * (filtrado por NAT/firewall)".format(ttl), TerminalLineKind.WARNING))
                        }
                    }
                }
            }

            "nslookup", "dig" -> requirePackage("dnsutils", installed, emitOut) {
                val host = args.lastOrNull { !it.startsWith("-") }
                if (host.isNullOrBlank()) {
                    emitOut(TerminalOutputChunk("Uso: $cmd <dominio>", TerminalLineKind.ERROR))
                } else {
                    runCatching {
                        val start = System.nanoTime()
                        val addrs = InetAddress.getAllByName(host)
                        val ms = (System.nanoTime() - start) / 1_000_000L
                        emitOut(TerminalOutputChunk(";; Consulta DNS para '$host' (${ms}ms):", TerminalLineKind.INFO))
                        addrs.forEach { a ->
                            val type = if (a is Inet4Address) "A" else "AAAA"
                            emitOut(TerminalOutputChunk("$host.\tIN\t$type\t${a.hostAddress}", TerminalLineKind.SUCCESS))
                        }
                    }.onFailure {
                        emitOut(TerminalOutputChunk("$cmd: erro ao resolver '$host': ${it.message}", TerminalLineKind.ERROR))
                    }
                }
            }

            "curl" -> requirePackage("curl", installed, emitOut) {
                val headOnly = args.contains("-I") || args.contains("--head")
                val urlRaw = args.lastOrNull { !it.startsWith("-") }
                if (urlRaw.isNullOrBlank()) {
                    emitOut(TerminalOutputChunk("Uso: curl [-I] <url>", TerminalLineKind.ERROR))
                } else {
                    val url = if (urlRaw.contains("://")) urlRaw else "https://$urlRaw"
                    runCatching {
                        val builder = Request.Builder().url(url).header("User-Agent", "curl-rotanet/8.4.0")
                        if (headOnly) builder.head() else builder.get()
                        httpClient.newCall(builder.build()).execute().use { resp ->
                            emitOut(TerminalOutputChunk("< ${resp.protocol.toString().uppercase()} ${resp.code} ${resp.message}", TerminalLineKind.SUCCESS))
                            resp.headers.take(12).forEach { (k, v) ->
                                emitOut(TerminalOutputChunk("< $k: $v", TerminalLineKind.INFO))
                            }
                            if (!headOnly) {
                                val body = resp.body?.string().orEmpty()
                                val snippet = body.take(900)
                                snippet.lines().take(20).forEach { emitOut(TerminalOutputChunk(it)) }
                                if (body.length > snippet.length) {
                                    emitOut(TerminalOutputChunk("... (${body.length} bytes recebidos)", TerminalLineKind.INFO))
                                }
                            }
                        }
                    }.onFailure {
                        emitOut(TerminalOutputChunk("curl: (falha) ${it.message}", TerminalLineKind.ERROR))
                    }
                }
            }

            "wget" -> requirePackage("wget", installed, emitOut) {
                val urlRaw = args.lastOrNull { !it.startsWith("-") }
                if (urlRaw.isNullOrBlank()) {
                    emitOut(TerminalOutputChunk("Uso: wget <url>", TerminalLineKind.ERROR))
                } else {
                    val url = if (urlRaw.contains("://")) urlRaw else "https://$urlRaw"
                    val fileName = url.substringAfterLast("/").substringBefore("?").ifBlank { "index.html" }
                    val (outFile, outVirt) = resolveVirtualFile(workingDir, fileName)
                    emitOut(TerminalOutputChunk("-- Conectando em $url...", TerminalLineKind.INFO))
                    runCatching {
                        val req = Request.Builder().url(url).header("User-Agent", "Wget/1.21.4 (linux-android)").build()
                        httpClient.newCall(req).execute().use { resp ->
                            val bytes = resp.body?.bytes() ?: ByteArray(0)
                            outFile.parentFile?.mkdirs()
                            outFile.writeBytes(bytes)
                            emitOut(
                                TerminalOutputChunk(
                                    "HTTP ${resp.code} OK — '${outFile.name}' salvo em $outVirt (${bytes.size} bytes no celular)",
                                    TerminalLineKind.SUCCESS
                                )
                            )
                        }
                    }.onFailure {
                        emitOut(TerminalOutputChunk("wget erro: ${it.message}", TerminalLineKind.ERROR))
                    }
                }
            }

            "nc" -> requirePackage("netcat-openbsd", installed, emitOut) {
                val cleanArgs = args.filter { !it.startsWith("-") }
                val host = cleanArgs.getOrNull(0)
                val port = cleanArgs.getOrNull(1)?.toIntOrNull()
                if (host.isNullOrBlank() || port == null) {
                    emitOut(TerminalOutputChunk("Uso: nc -zv <host> <porta>", TerminalLineKind.ERROR))
                } else {
                    runCatching {
                        val start = System.nanoTime()
                        Socket().use { it.connect(InetSocketAddress(host, port), 1800) }
                        val ms = (System.nanoTime() - start) / 1_000_000L
                        emitOut(TerminalOutputChunk("Conexão para $host porta $port [tcp/*] succeeded! (${ms}ms)", TerminalLineKind.SUCCESS))
                    }.onFailure {
                        emitOut(TerminalOutputChunk("nc: conexão para $host:$port falhou (${it.message})", TerminalLineKind.ERROR))
                    }
                }
            }

            "nmap" -> requirePackage("nmap-lite", installed, emitOut) {
                val host = args.lastOrNull { !it.startsWith("-") }
                if (host.isNullOrBlank()) {
                    emitOut(TerminalOutputChunk("Uso: nmap <ip_ou_dominio>", TerminalLineKind.ERROR))
                } else {
                    val ports = listOf(21 to "ftp", 22 to "ssh", 23 to "telnet", 53 to "domain", 80 to "http", 443 to "https", 445 to "microsoft-ds", 3389 to "ms-wbt-server", 8080 to "http-proxy")
                    emitOut(TerminalOutputChunk("Iniciando Nmap-Lite em $host...", TerminalLineKind.INFO))
                    emitOut(TerminalOutputChunk("PORTA     ESTADO    SERVIÇO"))
                    ports.forEach { (p, svc) ->
                        val open = runCatching {
                            Socket().use { it.connect(InetSocketAddress(host, p), 650) }
                            true
                        }.getOrDefault(false)
                        if (open) {
                            emitOut(TerminalOutputChunk("%-9s %-9s %s".format("$p/tcp", "open", svc), TerminalLineKind.SUCCESS))
                        } else {
                            emitOut(TerminalOutputChunk("%-9s %-9s %s".format("$p/tcp", "filtered", svc)))
                        }
                    }
                }
            }

            "openssl" -> requirePackage("openssl-client", installed, emitOut) {
                val host = args.lastOrNull { !it.startsWith("-") && it != "s_client" }
                    ?.substringBefore(":")
                if (host.isNullOrBlank()) {
                    emitOut(TerminalOutputChunk("Uso: openssl s_client <dominio>", TerminalLineKind.ERROR))
                } else {
                    runCatching {
                        val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                        (factory.createSocket() as SSLSocket).use { ssl ->
                            val params = ssl.sslParameters
                            params.serverNames = listOf(SNIHostName(host))
                            ssl.sslParameters = params
                            ssl.connect(InetSocketAddress(host, 443), 3000)
                            ssl.startHandshake()
                            val x509 = ssl.session.peerCertificates.firstOrNull() as? X509Certificate
                            emitOut(TerminalOutputChunk("Protocolo : ${ssl.session.protocol}", TerminalLineKind.SUCCESS))
                            emitOut(TerminalOutputChunk("Cifra     : ${ssl.session.cipherSuite}"))
                            x509?.let {
                                emitOut(TerminalOutputChunk("Emissor   : ${it.issuerX500Principal.name}"))
                                emitOut(TerminalOutputChunk("Válido até: ${it.notAfter}"))
                            }
                        }
                    }.onFailure {
                        emitOut(TerminalOutputChunk("openssl erro: ${it.message}", TerminalLineKind.ERROR))
                    }
                }
            }

            "neofetch" -> requirePackage("neofetch", installed, emitOut) {
                val mem = readProcMemInfo()
                val stats = readStorageStats(installed.size)
                val kernel = System.getProperty("os.version") ?: "Linux"
                val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64"
                emitOut(TerminalOutputChunk("       _,met\$\$\$\$\$gg.          aluno@$hostLabel", TerminalLineKind.INFO))
                emitOut(TerminalOutputChunk("    ,g\$\$\$\$\$\$\$\$\$\$\$\$\$\$\$P.       -------------------------", TerminalLineKind.INFO))
                emitOut(TerminalOutputChunk("  ,g\$\$P\"     \"\"\"Y\$\$.\".        OS: Android-Linux (API ${Build.VERSION.SDK_INT})"))
                emitOut(TerminalOutputChunk(" ,\$\$P'              `\$\$\$.     Host: ${Build.MANUFACTURER} ${Build.MODEL}"))
                emitOut(TerminalOutputChunk("',\$\$P       ,ggs.     `\$\$b:   Kernel: $kernel ($abi)"))
                emitOut(TerminalOutputChunk("`d\$\$'     ,\$P\"'   .    \$\$\$    Pacotes APT: ${installed.size} instalados"))
                emitOut(TerminalOutputChunk(" \$\$P      d\$'     ,    \$\$P    RAM: ${mem.usedMb}MB / ${mem.totalMb}MB"))
                emitOut(TerminalOutputChunk(" \$\$:      \$\$.   -    ,d\$\$'    Disco Livre: ${stats.freeStorageMb} MB"))
                emitOut(TerminalOutputChunk(" `;Y\$.    `\$\$\$\$gg,.gg\$\$P'      RootFS: ${stats.rootFsUsedKb} KB em /files/linux_rootfs"))
            }

            "tree" -> requirePackage("tree", installed, emitOut) {
                val pathArg = args.firstOrNull { !it.startsWith("-") }.orEmpty()
                val (dir, virt) = resolveVirtualFile(workingDir, pathArg)
                emitOut(TerminalOutputChunk(virt, TerminalLineKind.INFO))
                renderTreeLines(dir, "", 0).take(60).forEach { emitOut(TerminalOutputChunk(it)) }
            }

            "htop", "top" -> requirePackage("htop-lite", installed, emitOut) {
                val mem = readProcMemInfo()
                val uptime = runCatching { File("/proc/uptime").readText().trim().substringBefore(" ").toDoubleOrNull()?.toLong() }.getOrNull()
                val load = runCatching { File("/proc/loadavg").readText().trim() }.getOrDefault("n/d")
                emitOut(TerminalOutputChunk("CPU ABI: ${Build.SUPPORTED_ABIS.joinToString()} • Load: $load", TerminalLineKind.INFO))
                emitOut(TerminalOutputChunk("Mem: ${mem.usedMb}M/${mem.totalMb}M • Uptime: ${uptime?.let { "${it / 60} min" } ?: "n/d"}"))
                val psOut = runSystemBinary(listOf("ps")) ?: "PID ${android.os.Process.myPid()} rotanet-shell"
                psOut.lines().take(15).forEach { emitOut(TerminalOutputChunk(it)) }
            }

            "bc" -> requirePackage("bc", installed, emitOut) {
                val expr = args.joinToString("")
                if (expr.isBlank()) {
                    emitOut(TerminalOutputChunk("Uso: bc 2+2*10", TerminalLineKind.ERROR))
                } else {
                    val result = evalSimpleMath(expr)
                    if (result != null) {
                        emitOut(TerminalOutputChunk(result.toString(), TerminalLineKind.SUCCESS))
                    } else {
                        emitOut(TerminalOutputChunk("bc: expressão inválida '$expr'", TerminalLineKind.ERROR))
                    }
                }
            }

            else -> {
                // Execute genuine Android /system/bin/sh command inside real storage directory
                val shellOut = runSystemShell(cmdLine, workingDir)
                if (shellOut != null) {
                    val (exitCode, lines) = shellOut
                    lines.take(80).forEach { line ->
                        emitOut(
                            TerminalOutputChunk(
                                line,
                                if (exitCode == 0) TerminalLineKind.OUTPUT else TerminalLineKind.ERROR
                            )
                        )
                    }
                } else {
                    emitOut(TerminalOutputChunk("bash: $cmd: comando não encontrado (digite 'help' ou 'apt list')", TerminalLineKind.ERROR))
                }
            }
        }

        return TerminalExecutionSummary(
            newWorkingDir = workingDir,
            installedPackages = installed,
            storageStats = readStorageStats(installed.size),
            aptUpdatedAt = aptUpdatedAt,
            clearConsole = clearConsole
        )
    }

    private suspend fun requirePackage(
        packageName: String,
        installed: Set<String>,
        emitOut: suspend (TerminalOutputChunk) -> Unit,
        block: suspend () -> Unit
    ) {
        if (packageName in installed) {
            block()
        } else {
            emitOut(TerminalOutputChunk("bash: comando requer pacote '$packageName' não instalado.", TerminalLineKind.WARNING))
            emitOut(TerminalOutputChunk("Execute: apt-get install $packageName", TerminalLineKind.INFO))
        }
    }

    private suspend fun handleAptCommand(
        args: List<String>,
        installed: MutableSet<String>,
        emitOut: suspend (TerminalOutputChunk) -> Unit
    ): String? {
        val cleanArgs = args.filter { it != "-y" && it != "--yes" }
        val sub = cleanArgs.firstOrNull()?.lowercase() ?: "help"
        val rest = cleanArgs.drop(1)

        when (sub) {
            "update" -> {
                emitOut(TerminalOutputChunk("Atingido:1 https://packages.termux.dev/apt/termux-main stable InRelease", TerminalLineKind.INFO))
                val online = runCatching {
                    val req = Request.Builder().url("https://deb.debian.org/").head().build()
                    httpClient.newCall(req).execute().use { it.code in 200..499 }
                }.getOrDefault(false)
                if (online) {
                    emitOut(TerminalOutputChunk("Baixado índice APT em ${rootFsDir.absolutePath}/var/lib/apt/lists (${APT_CATALOG.size} pacotes)", TerminalLineKind.INFO))
                } else {
                    emitOut(TerminalOutputChunk("Usando catálogo local sincronizado (sem resposta direta do espelho remoto)", TerminalLineKind.WARNING))
                }
                val idxFile = File(rootFsDir, "var/lib/apt/lists/packages.idx")
                idxFile.parentFile?.mkdirs()
                idxFile.writeText(
                    APT_CATALOG.joinToString("\n") { "${it.name}|${it.version}|${it.sizeKb}|${it.summary}" } + "\n"
                )
                val ts = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(Date())
                emitOut(TerminalOutputChunk("Lendo listas de pacotes... Pronto! (${APT_CATALOG.size} pacotes indexados no celular)", TerminalLineKind.SUCCESS))
                return "Atualizado em $ts"
            }

            "install" -> {
                if (rest.isEmpty()) {
                    emitOut(TerminalOutputChunk("Uso: apt-get install <nome_do_pacote>", TerminalLineKind.ERROR))
                    return null
                }
                emitOut(TerminalOutputChunk("Lendo listas de pacotes... Pronto", TerminalLineKind.INFO))
                emitOut(TerminalOutputChunk("Construindo árvore de dependências... Pronto", TerminalLineKind.INFO))

                val toInstall = mutableListOf<AptPackageSpec>()
                rest.forEach { targetName ->
                    val found = APT_CATALOG.firstOrNull {
                        it.name.equals(targetName, ignoreCase = true) ||
                            it.commandsProvided.any { c -> c.equals(targetName, ignoreCase = true) }
                    }
                    when {
                        found == null -> emitOut(TerminalOutputChunk("E: Impossível encontrar o pacote '$targetName'", TerminalLineKind.ERROR))
                        found.name in installed -> emitOut(TerminalOutputChunk("${found.name} já é a versão mais nova (${found.version}).", TerminalLineKind.INFO))
                        else -> toInstall.add(found)
                    }
                }

                if (toInstall.isEmpty()) return null

                val totalKb = toInstall.sumOf { it.sizeKb }
                emitOut(TerminalOutputChunk("Os NOVOS pacotes a seguir serão instalados no armazenamento do celular:", TerminalLineKind.INFO))
                emitOut(TerminalOutputChunk("  " + toInstall.joinToString(" ") { it.name }))
                emitOut(TerminalOutputChunk("Serão utilizados $totalKb KB de espaço em ${rootFsDir.absolutePath}/usr/bin."))

                toInstall.forEachIndexed { idx, pkg ->
                    emitOut(TerminalOutputChunk("Obter:${idx + 1} ${pkg.name} ${pkg.version} [${pkg.sizeKb} kB]", TerminalLineKind.INFO))
                    writePackageFiles(pkg)
                    installed.add(pkg.name)
                    emitOut(TerminalOutputChunk("Desempacotando ${pkg.name} (${pkg.version}) em /usr/bin...", TerminalLineKind.OUTPUT))
                    emitOut(
                        TerminalOutputChunk(
                            "Configurando ${pkg.name} — comandos habilitados: ${pkg.commandsProvided.joinToString(", ")}",
                            TerminalLineKind.SUCCESS
                        )
                    )
                }

                File(rootFsDir, "var/lib/dpkg/status").writeText(renderDpkgStatus(installed))
            }

            "remove", "purge" -> {
                if (rest.isEmpty()) {
                    emitOut(TerminalOutputChunk("Uso: apt-get remove <pacote>", TerminalLineKind.ERROR))
                    return null
                }
                rest.forEach { targetName ->
                    val pkg = APT_CATALOG.firstOrNull { it.name.equals(targetName, ignoreCase = true) }
                    when {
                        pkg == null -> emitOut(TerminalOutputChunk("E: Pacote '$targetName' desconhecido", TerminalLineKind.ERROR))
                        pkg.isPreinstalled -> emitOut(TerminalOutputChunk("E: '${pkg.name}' é essencial do sistema base e não pode ser removido.", TerminalLineKind.ERROR))
                        pkg.name !in installed -> emitOut(TerminalOutputChunk("Pacote '${pkg.name}' não está instalado.", TerminalLineKind.WARNING))
                        else -> {
                            removePackageFiles(pkg)
                            installed.remove(pkg.name)
                            emitOut(TerminalOutputChunk("Removido ${pkg.name} do armazenamento do celular.", TerminalLineKind.SUCCESS))
                        }
                    }
                }
                File(rootFsDir, "var/lib/dpkg/status").writeText(renderDpkgStatus(installed))
            }

            "list" -> {
                val onlyInstalled = rest.contains("--installed")
                val list = if (onlyInstalled) APT_CATALOG.filter { it.name in installed } else APT_CATALOG
                list.forEach { pkg ->
                    val tag = if (pkg.name in installed) "[instalado]" else "[disponível]"
                    emitOut(
                        TerminalOutputChunk(
                            "${pkg.name}/${pkg.category} ${pkg.version} $tag (${pkg.commandsProvided.joinToString(",")})",
                            if (pkg.name in installed) TerminalLineKind.SUCCESS else TerminalLineKind.OUTPUT
                        )
                    )
                }
            }

            "search" -> {
                val q = rest.joinToString(" ").trim()
                val matches = APT_CATALOG.filter {
                    q.isBlank() || it.name.contains(q, true) || it.summary.contains(q, true) ||
                        it.commandsProvided.any { c -> c.contains(q, true) }
                }
                if (matches.isEmpty()) {
                    emitOut(TerminalOutputChunk("Nenhum pacote encontrado para '$q'.", TerminalLineKind.WARNING))
                } else {
                    matches.forEach { pkg ->
                        val mark = if (pkg.name in installed) " [instalado]" else ""
                        emitOut(TerminalOutputChunk("${pkg.name} - ${pkg.summary}$mark", TerminalLineKind.INFO))
                    }
                }
            }

            "show" -> {
                val name = rest.firstOrNull()
                val pkg = APT_CATALOG.firstOrNull { it.name.equals(name, ignoreCase = true) }
                if (pkg == null) {
                    emitOut(TerminalOutputChunk("E: Nenhum pacote '$name' encontrado.", TerminalLineKind.ERROR))
                } else {
                    emitOut(TerminalOutputChunk("Package: ${pkg.name}", TerminalLineKind.INFO))
                    emitOut(TerminalOutputChunk("Version: ${pkg.version}"))
                    emitOut(TerminalOutputChunk("Installed-Size: ${pkg.sizeKb} kB"))
                    emitOut(TerminalOutputChunk("Status: ${if (pkg.name in installed) "instalado em /usr/bin" else "não instalado"}"))
                    emitOut(TerminalOutputChunk("Commands: ${pkg.commandsProvided.joinToString(", ")}"))
                    emitOut(TerminalOutputChunk("Description: ${pkg.summary}"))
                }
            }

            else -> {
                emitOut(TerminalOutputChunk("Uso: apt-get [update | install <pkg> | remove <pkg> | list | search <termo> | show <pkg>]", TerminalLineKind.INFO))
            }
        }
        return null
    }

    private fun writePackageFiles(pkg: AptPackageSpec) {
        val binDir = File(rootFsDir, "usr/bin").apply { mkdirs() }
        val docDir = File(rootFsDir, "usr/share/doc/${pkg.name}").apply { mkdirs() }
        pkg.commandsProvided.forEach { cmdName ->
            val script = File(binDir, cmdName)
            script.writeText(
                """
                #!/system/bin/sh
                # RotaNet Linux Package Wrapper: ${pkg.name} (${pkg.version})
                # Armazenado em: ${script.absolutePath}
                echo "[${pkg.name}] comando '$cmdName' ativo no terminal RotaNet Linux"
                """.trimIndent() + "\n"
            )
            runCatching { script.setExecutable(true) }
        }
        File(docDir, "README").writeText("${pkg.name} ${pkg.version}\n${pkg.summary}\nComandos: ${pkg.commandsProvided.joinToString(", ")}\n")
    }

    private fun removePackageFiles(pkg: AptPackageSpec) {
        pkg.commandsProvided.forEach { cmdName ->
            File(rootFsDir, "usr/bin/$cmdName").delete()
        }
        File(rootFsDir, "usr/share/doc/${pkg.name}").deleteRecursively()
    }

    private fun renderDpkgStatus(installed: Set<String>): String {
        return APT_CATALOG.filter { it.name in installed }.joinToString("\n\n") { pkg ->
            """
            Package: ${pkg.name}
            Status: install ok installed
            Section: ${pkg.category}
            Version: ${pkg.version}
            Installed-Size: ${pkg.sizeKb}
            Description: ${pkg.summary}
            """.trimIndent()
        } + "\n"
    }

    private fun runSystemBinary(command: List<String>): String? {
        return try {
            val process = ProcessBuilder(command)
                .directory(File(rootFsDir, "home/aluno").apply { mkdirs() })
                .redirectErrorStream(true)
                .start()
            val out = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            process.waitFor(4, TimeUnit.SECONDS)
            out.trim().takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun runSystemShell(commandLine: String, virtualCwd: String): Pair<Int, List<String>>? {
        return try {
            val (cwdDir, _) = resolveVirtualFile(virtualCwd, ".")
            val safeDir = if (cwdDir.exists() && cwdDir.isDirectory) cwdDir else File(rootFsDir, "home/aluno").apply { mkdirs() }
            val pb = ProcessBuilder("/system/bin/sh", "-c", commandLine)
                .directory(safeDir)
                .redirectErrorStream(true)
            pb.environment()["HOME"] = File(rootFsDir, "home/aluno").absolutePath
            pb.environment()["USER"] = "aluno"
            pb.environment()["HOSTNAME"] = hostLabel
            val process = pb.start()
            val out = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
            val finished = process.waitFor(5, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return 124 to listOf("Timeout ao executar comando no shell (5s)")
            }
            val code = process.exitValue()
            val lines = out.trimEnd().lines().ifEmpty { listOf("") }
            code to lines
        } catch (_: Exception) {
            null
        }
    }

    private data class MemInfoSnapshot(val totalMb: Long, val usedMb: Long, val freeMb: Long, val availMb: Long)

    private fun readProcMemInfo(): MemInfoSnapshot {
        var totalKb = 0L
        var freeKb = 0L
        var availKb = 0L
        runCatching {
            File("/proc/meminfo").forEachLine { line ->
                when {
                    line.startsWith("MemTotal:") -> totalKb = extractKb(line)
                    line.startsWith("MemFree:") -> freeKb = extractKb(line)
                    line.startsWith("MemAvailable:") -> availKb = extractKb(line)
                }
            }
        }
        val totalMb = totalKb / 1024L
        val freeMb = freeKb / 1024L
        val availMb = if (availKb > 0) availKb / 1024L else freeMb
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)
        return MemInfoSnapshot(totalMb, usedMb, freeMb, availMb)
    }

    private fun extractKb(line: String): Long {
        return Regex("(\\d+)").find(line)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
    }

    private fun formatJavaNetworkInterfaces(): String {
        val sb = StringBuilder()
        runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList()?.forEachIndexed { idx, intf ->
                sb.append("${idx + 1}: ${intf.name}: <${if (intf.isUp) "UP" else "DOWN"}>\n")
                intf.inetAddresses.toList().forEach { addr ->
                    sb.append("    inet ${addr.hostAddress}\n")
                }
            }
        }
        return sb.toString().ifBlank { "1: lo: 127.0.0.1" }
    }

    private fun renderTreeLines(dir: File, prefix: String, depth: Int): List<String> {
        if (depth > 3 || !dir.isDirectory) return emptyList()
        val children = dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name })).orEmpty()
        val out = mutableListOf<String>()
        children.forEachIndexed { idx, child ->
            val isLast = idx == children.lastIndex
            val connector = if (isLast) "└── " else "├── "
            out.add("$prefix$connector${child.name}${if (child.isDirectory) "/" else ""}")
            if (child.isDirectory) {
                val nextPrefix = prefix + if (isLast) "    " else "│   "
                out.addAll(renderTreeLines(child, nextPrefix, depth + 1))
            }
        }
        return out
    }

    companion object {
        val APT_CATALOG = listOf(
            AptPackageSpec("coreutils", "9.4-1", "base", "Utilitários POSIX essenciais (ls, cp, mv, cat, rm, df)", 420, listOf("ls", "cat", "cp", "mv", "rm", "mkdir", "touch", "df"), isPreinstalled = true),
            AptPackageSpec("iputils-ping", "20240117", "net", "Envia sondas ICMP Echo Request para testar conectividade", 68, listOf("ping"), isPreinstalled = true),
            AptPackageSpec("traceroute", "2.1.5", "net", "Exibe a rota salto a salto dos pacotes IP até o destino", 84, listOf("traceroute", "tracert"), isPreinstalled = true),
            AptPackageSpec("dnsutils", "9.18.24", "net", "Ferramentas de consulta DNS (nslookup e dig)", 310, listOf("nslookup", "dig")),
            AptPackageSpec("curl", "8.6.0", "web", "Cliente de transferência HTTP/HTTPS com cabeçalhos e corpo", 540, listOf("curl")),
            AptPackageSpec("wget", "1.21.4", "web", "Baixa arquivos da web direto para o armazenamento do celular", 490, listOf("wget")),
            AptPackageSpec("netcat-openbsd", "1.226", "net", "Canivete suíço TCP para testar portas abertas (nc -zv)", 92, listOf("nc")),
            AptPackageSpec("nmap-lite", "7.94", "sec", "Scanner rápido de portas TCP comuns em servidores", 620, listOf("nmap")),
            AptPackageSpec("openssl-client", "3.2.1", "sec", "Inspeciona certificados TLS/SSL e cifras de servidores HTTPS", 780, listOf("openssl")),
            AptPackageSpec("neofetch", "7.1.0", "sys", "Exibe resumo visual de sistema Linux, kernel, RAM e disco", 45, listOf("neofetch")),
            AptPackageSpec("tree", "2.1.1", "sys", "Lista diretórios e arquivos em formato de árvore", 36, listOf("tree")),
            AptPackageSpec("htop-lite", "3.3.0", "sys", "Monitor interativo de memória RAM, load e processos", 180, listOf("htop", "top")),
            AptPackageSpec("bc", "1.07.1", "util", "Calculadora aritmética de linha de comando", 74, listOf("bc"))
        )

        fun tokenizeShellArgs(input: String): List<String> {
            val tokens = mutableListOf<String>()
            val current = StringBuilder()
            var quoteChar: Char? = null
            for (ch in input) {
                when {
                    quoteChar != null -> {
                        if (ch == quoteChar) quoteChar = null else current.append(ch)
                    }
                    ch == '"' || ch == '\'' -> quoteChar = ch
                    ch.isWhitespace() -> {
                        if (current.isNotEmpty()) {
                            tokens.add(current.toString())
                            current.clear()
                        }
                    }
                    else -> current.append(ch)
                }
            }
            if (current.isNotEmpty()) tokens.add(current.toString())
            return tokens
        }

        fun evalSimpleMath(expr: String): Double? {
            return runCatching {
                val clean = expr.replace(" ", "")
                val plus = clean.split("+")
                if (plus.size > 1) return@runCatching plus.sumOf { evalSimpleMath(it) ?: return null }
                val minusIdx = clean.lastIndexOf('-').takeIf { it > 0 }
                if (minusIdx != null) {
                    val left = evalSimpleMath(clean.substring(0, minusIdx)) ?: return null
                    val right = evalSimpleMath(clean.substring(minusIdx + 1)) ?: return null
                    return@runCatching left - right
                }
                val mult = clean.split("*")
                if (mult.size > 1) {
                    return@runCatching mult.fold(1.0) { acc, part -> acc * (evalSimpleMath(part) ?: return null) }
                }
                val div = clean.split("/")
                if (div.size == 2) {
                    val a = evalSimpleMath(div[0]) ?: return null
                    val b = evalSimpleMath(div[1]) ?: return null
                    if (b == 0.0) return null
                    return@runCatching a / b
                }
                clean.toDouble()
            }.getOrNull()
        }
    }
}
