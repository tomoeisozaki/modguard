package dev.tomoeisozaki.modguard.monitor

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Notifikasi peringatan anomali modul. */
object NotificationHelper {

    const val CHANNEL_ID = "modguard_alerts"
    private const val NOTIF_ID = 4201

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Peringatan ModGuard",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = "Anomali pada modul root yang terpasang" }
            context.getSystemService(NotificationManager::class.java)
                ?.createNotificationChannel(channel)
        }
    }

    // Permission dicek di hasPermission() sebelum notify; panggilan juga dibungkus runCatching.
    @SuppressLint("MissingPermission")
    fun notifyAnomalies(context: Context, anomalies: List<ModuleAnomaly>) {
        if (anomalies.isEmpty()) return
        ensureChannel(context)
        if (!hasPermission(context)) return

        val title = "ModGuard: ${anomalies.size} anomali modul terdeteksi"
        val lines = anomalies.take(6).joinToString("\n") { "• ${it.moduleName}: ${it.summaryId}" }

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle(title)
            .setContentText(anomalies.first().let { "${it.moduleName}: ${it.summaryId}" })
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        runCatching { NotificationManagerCompat.from(context).notify(NOTIF_ID, notif) }
    }

    /** Notifikasi tunggal dari alert realtime module (via broadcast root). */
    @SuppressLint("MissingPermission")
    fun notifyAlert(context: Context, moduleId: String, verdict: String, score: String) {
        ensureChannel(context)
        if (!hasPermission(context)) return
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("ModGuard: modul $moduleId $verdict")
            .setContentText("Perubahan terdeteksi realtime — skor risiko $score")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(moduleId.hashCode(), notif) }
    }

    private fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
}
