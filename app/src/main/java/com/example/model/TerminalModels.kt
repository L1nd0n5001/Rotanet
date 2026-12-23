package com.example.model

enum class TerminalLineKind {
    COMMAND,
    OUTPUT,
    SUCCESS,
    WARNING,
    ERROR,
    INFO
}

data class TerminalLine(
    val id: Long,
    val text: String,
    val kind: TerminalLineKind = TerminalLineKind.OUTPUT
)

data class AptPackageSpec(
    val name: String,
    val version: String,
    val category: String,
    val summary: String,
    val sizeKb: Int,
    val commandsProvided: List<String>,
    val isPreinstalled: Boolean = false
)

data class DeviceStorageStats(
    val rootFsPath: String = "",
    val freeStorageMb: Long = 0L,
    val totalStorageMb: Long = 0L,
    val rootFsUsedKb: Long = 0L,
    val installedPackageCount: Int = 0
)

enum class TermuxCommandType(val label: String) {
    PING("Ping (ICMP)"),
    TRACEROUTE("Traceroute / Tracert"),
    DNS_LOOKUP("Consulta DNS (dig/nslookup)"),
    NMAP("Scanner Portas (Nmap)"),
    HTTP_CURL("Requisição HTTP (curl/wget)"),
    TLS_OPENSSL("Inspeção TLS (OpenSSL)"),
    CUSTOM("Comando Shell")
}

data class ParsedTermuxCommand(
    val type: TermuxCommandType,
    val rawCommand: String,
    val target: String,
    val outputSnippet: String = "",
    val source: String = "Termux"
)

data class TermuxBridgeEvent(
    val id: Long,
    val sourceLabel: String,
    val commandType: TermuxCommandType,
    val rawCommand: String,
    val target: String,
    val outputPreview: String,
    val timestampLabel: String,
    val syncedToAppDashboards: Boolean = true
)

data class TermuxCompatibilityReport(
    val termuxInstalled: Boolean = false,
    val detectedPackage: String = "",
    val versionName: String = "",
    val runCommandServiceAvailable: Boolean = false,
    val runCommandPermissionGranted: Boolean = false,
    val externalAppsLikelyBlocked: Boolean = false,
    val lastLatencyMs: Long? = null,
    val lastDispatchSuccess: Boolean? = null,
    val diagnosticNote: String = "Verificando compatibilidade com Termux..."
)

data class LinuxTerminalState(
    val lines: List<TerminalLine> = emptyList(),
    val currentInput: String = "",
    val currentWorkingDir: String = "/home/aluno",
    val hostname: String = "android-linux",
    val username: String = "aluno",
    val isRunningCommand: Boolean = false,
    val installedPackages: Set<String> = emptySet(),
    val aptIndexUpdatedAt: String = "Nunca atualizado (execute: apt-get update)",
    val storageStats: DeviceStorageStats = DeviceStorageStats(),
    val commandHistory: List<String> = emptyList(),
    val showAptManagerSheet: Boolean = false,
    val termuxInstalled: Boolean = false,
    val autoSyncWithApp: Boolean = true,
    val mirrorToExternalTermux: Boolean = false,
    val termuxForegroundMode: Boolean = false,
    val showTermuxBridgeSheet: Boolean = false,
    val termuxBridgeStatus: String = "Ponte bidirecional pronta",
    val lastSyncedTarget: String = "",
    val lastTermuxStdout: String = "",
    val termuxCompatibility: TermuxCompatibilityReport = TermuxCompatibilityReport(),
    val bridgeEvents: List<TermuxBridgeEvent> = emptyList()
)
