package dev.tomoeisozaki.modguard.monitor

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.tomoeisozaki.modguard.data.AvDatabaseStore
import dev.tomoeisozaki.modguard.data.IgnoreStore
import dev.tomoeisozaki.modguard.data.SettingsStore

/**
 * Worker periodik/boot: (opsional) update database antivirus saat online, lalu
 * jalankan diff baseline modul & kirim notifikasi bila ada anomali mencurigakan.
 * Semua kerja on-demand — tidak ada loop/wakelock permanen.
 */
class GuardWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = SettingsStore(applicationContext).settings.value

        if (settings.avAutoUpdate && settings.avUpdateUrl.isNotBlank()) {
            runCatching { AvDatabaseStore(applicationContext).updateFromUrl(settings.avUpdateUrl) }
        }

        if (!settings.realtimeMonitoring) return Result.success()

        val result = runCatching { MonitorRepository(applicationContext).runDiff(rescanSuspicious = true) }
            .getOrNull()
        if (result is DiffResult.Checked) {
            val ignore = IgnoreStore(applicationContext)
            val suspicious = result.anomalies.filter {
                it.isSuspicious && !ignore.isIgnored(it.moduleId, it.fingerprint ?: "")
            }
            NotificationHelper.notifyAnomalies(applicationContext, suspicious)
        }
        return Result.success()
    }
}
