package dev.tomoeisozaki.modguard.root

import android.util.Base64

/** Hasil sinkronisasi ke APatch module ModGuard. */
sealed interface ModuleSyncResult {
    data object Ok : ModuleSyncResult
    data object NoRoot : ModuleSyncResult
    data object ModuleNotInstalled : ModuleSyncResult
    data class Failed(val message: String) : ModuleSyncResult
}

/**
 * Jembatan app → APatch module (`/data/adb/modguard`). Dipakai agar user cukup
 * mengatur di app; module ikut memakainya (mis. API key VirusTotal).
 */
object ModuleBridge {

    private const val MG_DIR = "/data/adb/modguard"
    private const val KEY_FILE = "$MG_DIR/vt_api_key"
    private const val IGNORE_FILE = "$MG_DIR/ignore.txt"

    /** Tulis (atau hapus) API key VirusTotal ke file module, via root. */
    suspend fun syncVtApiKey(key: String?): ModuleSyncResult {
        if (!RootShell.isRootAvailable()) return ModuleSyncResult.NoRoot

        val cmd = if (key.isNullOrBlank()) {
            "rm -f $KEY_FILE"
        } else {
            // Kirim sebagai base64 agar aman dari karakter shell / injeksi.
            val b64 = Base64.encodeToString(key.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            "mkdir -p $MG_DIR && printf '%s' '$b64' | base64 -d > $KEY_FILE && " +
                "chmod 600 $KEY_FILE && chmod 700 $MG_DIR"
        }

        val result = runCatching { RootShell.exec(cmd) }.getOrElse {
            return ModuleSyncResult.Failed(it.message ?: "gagal menjalankan root shell")
        }
        return if (result.isSuccess) ModuleSyncResult.Ok
        else ModuleSyncResult.Failed(result.stderr.ifBlank { "exit ${result.exitCode}" })
    }

    /** Tulis daftar modul yang diabaikan (`id:fingerprint` per baris) ke module. */
    suspend fun syncIgnoreList(lines: String): ModuleSyncResult {
        if (!RootShell.isRootAvailable()) return ModuleSyncResult.NoRoot
        val cmd = if (lines.isBlank()) {
            "mkdir -p $MG_DIR && : > $IGNORE_FILE"
        } else {
            val b64 = Base64.encodeToString(lines.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            "mkdir -p $MG_DIR && printf '%s' '$b64' | base64 -d > $IGNORE_FILE && chmod 600 $IGNORE_FILE"
        }
        val r = runCatching { RootShell.exec(cmd) }.getOrElse {
            return ModuleSyncResult.Failed(it.message ?: "gagal")
        }
        return if (r.isSuccess) ModuleSyncResult.Ok else ModuleSyncResult.Failed(r.stderr.ifBlank { "exit ${r.exitCode}" })
    }

    /** True bila module ModGuard terpasang (folder datanya ada). */
    suspend fun isModuleInstalled(): Boolean {
        if (!RootShell.isRootAvailable()) return false
        return runCatching {
            RootShell.exec("[ -d /data/adb/modules/modguard ] && echo yes").stdout.contains("yes")
        }.getOrDefault(false)
    }

    private const val SCAN = "/data/adb/modules/modguard/scan.sh"

    /** Baca status module + service watcher lewat `scan.sh status`. */
    suspend fun getStatus(): ModuleStatus {
        if (!RootShell.isRootAvailable()) return ModuleStatus(rootAvailable = false)
        if (!isModuleInstalled()) return ModuleStatus(rootAvailable = true, installed = false)

        val out = runCatching { RootShell.exec("sh $SCAN status").stdout }.getOrElse {
            return ModuleStatus(rootAvailable = true, installed = true)
        }
        val kv = out.lineSequence()
            .mapNotNull { line -> line.split("=", limit = 2).takeIf { it.size == 2 }?.let { it[0].trim() to it[1].trim() } }
            .toMap()

        return ModuleStatus(
            rootAvailable = true,
            installed = kv["installed"] == "1",
            engineReady = kv["engine"] == "1",
            watcherRunning = kv["watcher"] == "1",
            pid = kv["pid"]?.takeIf { it.isNotBlank() },
            version = kv["version"]?.takeIf { it.isNotBlank() },
            badHashCount = kv["badhashes"]?.toIntOrNull(),
            vtCacheCount = kv["vtcache"]?.toIntOrNull(),
            hasApiKey = kv["apikey"] == "1",
            lastAlert = kv["lastalert"]?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * Aktifkan/mulai-ulang watcher realtime TANPA reboot. Sekaligus menyiapkan
     * salinan engine stabil di /data/adb/modguard/scan.sh.
     */
    suspend fun restartWatcher(): ModuleSyncResult {
        if (!RootShell.isRootAvailable()) return ModuleSyncResult.NoRoot
        if (!isModuleInstalled()) return ModuleSyncResult.ModuleNotInstalled
        val cmd = "mkdir -p $MG_DIR && cp -f $SCAN $MG_DIR/scan.sh 2>/dev/null; " +
            "chmod 0755 $MG_DIR/scan.sh 2>/dev/null; sh $MG_DIR/scan.sh start-watch"
        val r = runCatching { RootShell.exec(cmd) }.getOrElse {
            return ModuleSyncResult.Failed(it.message ?: "gagal")
        }
        return if (r.isSuccess) ModuleSyncResult.Ok else ModuleSyncResult.Failed(r.stderr.ifBlank { "exit ${r.exitCode}" })
    }
}

/** Status APatch module + service watcher. */
data class ModuleStatus(
    val rootAvailable: Boolean,
    val installed: Boolean = false,
    /** Salinan engine stabil (/data/adb/modguard/scan.sh) sudah ada. */
    val engineReady: Boolean = false,
    val watcherRunning: Boolean = false,
    val pid: String? = null,
    val version: String? = null,
    val badHashCount: Int? = null,
    val vtCacheCount: Int? = null,
    val hasApiKey: Boolean = false,
    val lastAlert: String? = null,
)
