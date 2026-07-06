package dev.tomoeisozaki.modguard.root

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader

/** Hasil satu eksekusi perintah root. */
data class ShellResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
) {
    val isSuccess: Boolean get() = exitCode == 0
}

/**
 * Pembungkus eksekusi perintah lewat `su`. APatch (seperti Magisk/KSU) menyediakan
 * biner `su`; app meminta akses root saat perintah pertama dijalankan.
 */
object RootShell {

    /** Cek ketersediaan root dengan menjalankan `id` via su. */
    suspend fun isRootAvailable(): Boolean = withContext(Dispatchers.IO) {
        runCatching { exec("id").stdout.contains("uid=0") }.getOrDefault(false)
    }

    /** Jalankan satu perintah sebagai root. Melempar bila `su` tidak ada. */
    suspend fun exec(command: String): ShellResult = withContext(Dispatchers.IO) {
        val process = ProcessBuilder("su", "-c", command)
            .redirectErrorStream(false)
            .start()
        val stdout = process.inputStream.bufferedReader().use(BufferedReader::readText)
        val stderr = process.errorStream.bufferedReader().use(BufferedReader::readText)
        val exit = process.waitFor()
        ShellResult(exit, stdout.trim(), stderr.trim())
    }
}
