package dev.tomoeisozaki.modguard.root

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Hasil upaya install modul. */
sealed interface InstallResult {
    data class Success(val log: String) : InstallResult
    /** Root/APatch tidak tersedia atau perintah gagal — sarankan buka APatch Manager. */
    data class Failed(val reason: String, val log: String = "") : InstallResult
}

/**
 * Menginstal modul yang **sudah diverifikasi** ModGuard dengan memanggil mekanisme
 * APatch yang ada — ModGuard tidak mengimplementasi ulang installer, hanya jadi
 * gate di depan.
 *
 * Catatan: perintah CLI APatch bisa berbeda antar versi. Strategi utama memakai
 * `apd module install`; bila tidak tersedia, kembalikan [InstallResult.Failed]
 * agar UI menyarankan install manual lewat APatch Manager.
 */
class ModuleInstaller(private val context: Context) {

    suspend fun install(zipUri: Uri): InstallResult = withContext(Dispatchers.IO) {
        if (!RootShell.isRootAvailable()) {
            return@withContext InstallResult.Failed(
                "Akses root tidak tersedia. Buka modul di APatch Manager untuk memasang manual.",
            )
        }

        val staged = runCatching { stageToCache(zipUri) }.getOrElse {
            return@withContext InstallResult.Failed("Gagal menyiapkan berkas: ${it.message}")
        }

        try {
            // Pastikan APatch daemon (apd) tersedia.
            val hasApd = RootShell.exec("command -v apd || ls /data/adb/ap/bin/apd 2>/dev/null")
            if (hasApd.stdout.isBlank()) {
                return@withContext InstallResult.Failed(
                    "APatch (apd) tidak terdeteksi. Pasang manual lewat APatch Manager.",
                )
            }

            val result = RootShell.exec("apd module install '${staged.absolutePath}'")
            if (result.isSuccess) {
                InstallResult.Success(result.stdout.ifBlank { "Modul terpasang. Reboot untuk mengaktifkan." })
            } else {
                InstallResult.Failed(
                    "Perintah install gagal (exit ${result.exitCode}).",
                    log = (result.stdout + "\n" + result.stderr).trim(),
                )
            }
        } finally {
            staged.delete()
        }
    }

    private fun stageToCache(uri: Uri): File {
        val dest = File(context.cacheDir, "staged_module.zip")
        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        } ?: error("tidak bisa membuka berkas")
        return dest
    }
}
