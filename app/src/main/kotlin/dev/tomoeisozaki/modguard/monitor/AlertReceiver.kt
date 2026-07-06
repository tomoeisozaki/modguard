package dev.tomoeisozaki.modguard.monitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.tomoeisozaki.modguard.data.IgnoreStore

/**
 * Menerima alert realtime dari APatch module (dikirim root lewat
 * `am broadcast -a dev.tomoeisozaki.modguard.action.ALERT`), lalu menampilkan
 * notifikasi di HP — kecuali modul (fingerprint) sudah diabaikan user.
 */
class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "dev.tomoeisozaki.modguard.action.ALERT") return
        val id = intent.getStringExtra("id") ?: return
        val verdict = intent.getStringExtra("verdict") ?: "DANGER"
        val score = intent.getStringExtra("score") ?: "?"
        val version = intent.getStringExtra("version") ?: ""

        if (IgnoreStore(context).isIgnored(id, version)) return
        NotificationHelper.notifyAlert(context, id, verdict, score)
    }
}
