package com.example.network

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.DiagnosticLogger
import com.example.model.NetworkSecurityAlert
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NetworkAlertNotifier(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "rotanet_security_alerts"
        const val EXTRA_OPEN_TAB = "open_tab"
        const val TAB_SECURITY = "SECURITY"
    }

    init {
        ensureChannel()
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Alertas de Segurança Rotanet",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notificações de novos dispositivos, acesso ao roteador e ataques detectados na rede."
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun postSecurityAlert(alert: NetworkSecurityAlert): Boolean {
        if (!hasNotificationPermission()) {
            DiagnosticLogger.warn("ALERT", "Permissão POST_NOTIFICATIONS não concedida para '${alert.title}'")
            return false
        }
        ensureChannel()
        val pathSummary = alert.attackPath.joinToString(" -> ") { node ->
            if (node.ip.isNotBlank()) "${node.roleCode}(${node.ip})" else node.roleCode
        }
        val body = buildString {
            append(alert.summary)
            append("\nHorário: ").append(alert.detectedAtLabel)
            append("\nIP: ").append(alert.attackerIp.ifBlank { "Indisponível" })
            append("\nMAC: ").append(alert.attackerMac.ifBlank { "Indisponível" })
            if (pathSummary.isNotBlank()) {
                append("\nCaminho: ").append(pathSummary)
            }
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, TAB_SECURITY)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            alert.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Rotanet • ${alert.title}")
            .setContentText("${alert.attackerIp} • ${alert.detectedAtLabel}")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(alert.id.hashCode(), notification)
            true
        }.getOrElse { ex ->
            DiagnosticLogger.error("ALERT", "Falha ao enviar notificação", ex)
            false
        }
    }

    fun postDeliveryTestNotification(): Boolean {
        if (!hasNotificationPermission()) return false
        ensureChannel()
        val now = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, TAB_SECURITY)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            9001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Rotanet • Avisos Ativados")
            .setContentText("Canal de segurança funcionando ($now). Toque para abrir o painel.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        return runCatching {
            NotificationManagerCompat.from(context).notify(9001, notification)
            true
        }.getOrDefault(false)
    }
}
