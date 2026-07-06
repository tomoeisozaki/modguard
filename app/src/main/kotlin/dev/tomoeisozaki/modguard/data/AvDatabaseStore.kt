package dev.tomoeisozaki.modguard.data

import android.content.Context
import dev.tomoeisozaki.modguard.core.model.AvDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/** Hasil upaya update database antivirus. */
sealed interface AvUpdateResult {
    data class Success(val added: Int, val total: Int) : AvUpdateResult
    data class Failed(val message: String) : AvUpdateResult
}

/**
 * Database antivirus lokal untuk deteksi offline: hash blocklist SHA-256 +
 * signature pattern. Seed bawaan di-load dari assets saat pertama kali; bisa
 * diperbarui dari URL bebas (format: JSON [AvDatabase] atau daftar hash per-baris).
 */
class AvDatabaseStore(context: Context) {

    private val appContext = context.applicationContext
    private val file = File(appContext.filesDir, "av_database.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val _db = MutableStateFlow(load())
    val db: StateFlow<AvDatabase> = _db.asStateFlow()

    private fun load(): AvDatabase {
        if (file.exists()) {
            runCatching { json.decodeFromString<AvDatabase>(file.readText()) }
                .getOrNull()?.let { return it }
        }
        val seed = readSeed()
        save(seed)
        return seed
    }

    private fun readSeed(): AvDatabase = runCatching {
        appContext.assets.open("av_seed.json").bufferedReader().use { it.readText() }
            .let { json.decodeFromString<AvDatabase>(it) }
    }.getOrDefault(AvDatabase())

    private fun save(database: AvDatabase) {
        runCatching { file.writeText(json.encodeToString(AvDatabase.serializer(), database)) }
        _db.value = database
    }

    /** Reset ke seed bawaan. */
    fun resetToSeed() = save(readSeed())

    suspend fun updateFromUrl(url: String): AvUpdateResult = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return@withContext AvUpdateResult.Failed("URL database belum diatur.")

        val body = runCatching {
            val request = Request.Builder().url(trimmed).build()
            http.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
        }.getOrElse { return@withContext AvUpdateResult.Failed("Gagal unduh: ${it.message}") }

        val fetched = parseFetched(body)
            ?: return@withContext AvUpdateResult.Failed("Format database tidak dikenali.")

        val current = _db.value
        val mergedHashes = current.badHashes + fetched.badHashes
        val mergedSignatures = (current.signatures + fetched.signatures)
            .associateBy { it.id }.values.toList()
        val added = (mergedHashes.size - current.badHashes.size) +
            (mergedSignatures.size - current.signatures.size)

        val next = current.copy(
            badHashes = mergedHashes,
            signatures = mergedSignatures,
            updatedAt = System.currentTimeMillis(),
        )
        save(next)
        AvUpdateResult.Success(added = added, total = next.entryCount)
    }

    private fun parseFetched(body: String): AvDatabase? {
        val text = body.trim()
        // Coba JSON AvDatabase dulu.
        if (text.startsWith("{")) {
            runCatching { json.decodeFromString<AvDatabase>(text) }.getOrNull()?.let { return it }
        }
        // Fallback: daftar SHA-256 per baris (abaikan komentar & non-hash).
        val hashes = text.lineSequence()
            .map { it.trim().substringBefore('#').trim().lowercase() }
            .filter { it.matches(HEX64) }
            .toSet()
        return if (hashes.isEmpty()) null else AvDatabase(badHashes = hashes)
    }

    private companion object {
        val HEX64 = Regex("^[a-f0-9]{64}$")
    }
}
