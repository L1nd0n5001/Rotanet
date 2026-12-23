package com.example.core

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogLevel(val tag: String) {
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERROR")
}

data class DiagnosticLogEntry(
    val id: Long,
    val timestampMs: Long,
    val level: LogLevel,
    val category: String,
    val message: String,
    val detail: String = ""
) {
    fun formattedTime(): String {
        return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestampMs))
    }

    fun toPlainLine(): String {
        val suffix = if (detail.isNotBlank()) " | $detail" else ""
        return "[${formattedTime()}] [${level.tag}] [$category] $message$suffix"
    }
}

/**
 * Centralized in-memory structured ring-buffer logger (max 250 entries).
 * Safe against leaking sensitive tokens; never logs credentials.
 */
object DiagnosticLogger {
    private const val MAX_ENTRIES = 250
    private var nextId = 1L

    private val _entries = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
    val entries: StateFlow<List<DiagnosticLogEntry>> = _entries.asStateFlow()

    fun info(category: String, message: String, detail: String = "") {
        append(LogLevel.INFO, category, message, detail)
    }

    fun warn(category: String, message: String, detail: String = "") {
        append(LogLevel.WARN, category, message, detail)
    }

    fun error(category: String, message: String, throwable: Throwable? = null) {
        val detail = throwable?.let { "${it.javaClass.simpleName}: ${it.message.orEmpty()}" }.orEmpty()
        append(LogLevel.ERROR, category, message, detail)
    }

    private fun append(level: LogLevel, category: String, message: String, detail: String) {
        val safeMsg = sanitize(message)
        val safeDetail = sanitize(detail)
        val entry = DiagnosticLogEntry(
            id = synchronized(this) { nextId++ },
            timestampMs = System.currentTimeMillis(),
            level = level,
            category = category.take(24),
            message = safeMsg.take(240),
            detail = safeDetail.take(300)
        )
        _entries.update { current ->
            (listOf(entry) + current).take(MAX_ENTRIES)
        }
        runCatching {
            when (level) {
                LogLevel.INFO -> Log.i("RotaNet/$category", entry.message)
                LogLevel.WARN -> Log.w("RotaNet/$category", entry.message)
                LogLevel.ERROR -> Log.e("RotaNet/$category", entry.toPlainLine())
            }
        }
    }

    fun clear() {
        _entries.value = emptyList()
    }

    private fun sanitize(raw: String): String {
        return raw
            .replace(Regex("(password|token|secret|apikey|api_key)=[^\\s&]+", RegexOption.IGNORE_CASE), "$1=[REDACTED]")
            .replace(Regex("Bearer\\s+[A-Za-z0-9._-]+", RegexOption.IGNORE_CASE), "Bearer [REDACTED]")
    }
}

sealed class AppResult<out T> {
    data class Success<T>(val data: T) : AppResult<T>()
    data class Failure(
        val userMessage: String,
        val technicalCause: String = "",
        val recommendation: String = ""
    ) : AppResult<Nothing>()
}
