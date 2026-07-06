package dev.tomoeisozaki.modguard.diag

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Mencatat uncaught exception (crash) ke berkas lokal agar bisa dilihat user di
 * tab Status. Handler baru merantai ke handler sebelumnya (proses tetap mati
 * seperti biasa setelah dicatat).
 */
object CrashLogger {

    private const val FILE = "crashes.log"
    private const val MAX_BYTES = 64 * 1024

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { append(appContext, thread.name, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun append(context: Context, threadName: String, throwable: Throwable) {
        val file = File(context.filesDir, FILE)
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val entry = "===== $ts  [thread: $threadName] =====\n$sw\n"
        val existing = if (file.exists() && file.length() < MAX_BYTES) file.readText() else ""
        // Terbaru di atas, dibatasi ukuran.
        runCatching { file.writeText((entry + existing).take(MAX_BYTES)) }
    }

    fun read(context: Context): String {
        val file = File(context.applicationContext.filesDir, FILE)
        return if (file.exists()) file.readText() else ""
    }

    fun clear(context: Context) {
        File(context.applicationContext.filesDir, FILE).delete()
    }
}
