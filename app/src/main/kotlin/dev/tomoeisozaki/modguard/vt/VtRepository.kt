package dev.tomoeisozaki.modguard.vt

import android.content.Context
import dev.tomoeisozaki.modguard.core.vt.RateLimiter
import dev.tomoeisozaki.modguard.core.vt.VirusTotalClient
import dev.tomoeisozaki.modguard.core.vt.VtResult
import dev.tomoeisozaki.modguard.data.SecureKeyStore
import dev.tomoeisozaki.modguard.data.VtCacheStore
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Orkestrasi VirusTotal di sisi app: cache per-hash + rate limiter tunggal.
 * Strategi hash-first — cache dulu, baru jaringan.
 */
class VtRepository(context: Context) {

    private val appContext = context.applicationContext
    private val secureKeyStore = SecureKeyStore(appContext)
    private val cache = VtCacheStore(appContext)
    private val limiter = RateLimiter()
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    fun hasApiKey(): Boolean = !secureKeyStore.virusTotalApiKey.isNullOrBlank()

    private fun client() = VirusTotalClient(
        apiKey = secureKeyStore.virusTotalApiKey,
        http = http,
        limiter = limiter,
    )

    suspend fun lookup(sha256: String): VtResult {
        cache.get(sha256)?.let { return VtResult.Found(it, permalink = "https://www.virustotal.com/gui/file/$sha256") }
        val result = client().lookupHash(sha256)
        if (result is VtResult.Found) cache.put(sha256, result.stats)
        return result
    }

    suspend fun upload(bytes: ByteArray, fileName: String, sha256: String): VtResult {
        val result = client().uploadFile(bytes, fileName)
        if (result is VtResult.Found) cache.put(sha256, result.stats)
        return result
    }
}
