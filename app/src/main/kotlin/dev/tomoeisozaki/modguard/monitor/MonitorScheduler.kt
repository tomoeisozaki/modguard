package dev.tomoeisozaki.modguard.monitor

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/** Penjadwal WorkManager untuk monitoring. Hemat baterai: periodik jarang. */
object MonitorScheduler {

    private const val PERIODIC_NAME = "modguard_guard_periodic"

    fun schedule(context: Context, intervalHours: Int) {
        val hours = intervalHours.toLong().coerceAtLeast(1L)
        val request = PeriodicWorkRequestBuilder<GuardWorker>(hours, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_NAME)
    }

    /** Apakah pekerjaan periodik monitoring terjadwal (belum selesai)? */
    fun isScheduled(context: Context): Boolean = runCatching {
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(PERIODIC_NAME).get()
            .any { !it.state.isFinished }
    }.getOrDefault(false)

    /** Jalankan sekali (mis. saat boot-completed). */
    fun runOnce(context: Context) {
        val request = OneTimeWorkRequestBuilder<GuardWorker>().build()
        WorkManager.getInstance(context).enqueue(request)
    }
}
