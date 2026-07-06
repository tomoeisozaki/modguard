package dev.tomoeisozaki.modguard.monitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.tomoeisozaki.modguard.data.SettingsStore

/** Menjalankan satu kali diff saat boot-completed bila monitoring aktif. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val settings = SettingsStore(context).settings.value
        if (settings.realtimeMonitoring) {
            MonitorScheduler.runOnce(context)
        }
    }
}
