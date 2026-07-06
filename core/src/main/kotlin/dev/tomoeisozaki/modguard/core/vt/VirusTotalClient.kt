package dev.tomoeisozaki.modguard.core.vt

import dev.tomoeisozaki.modguard.core.model.VtStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Klien VirusTotal Public API v3 dengan strategi **hash-first**: kirim SHA-256
 * dulu (`GET /files/{hash}`) — hemat kuota & privasi. Upload hanya bila hash
 * belum dikenal dan user setuju.
 *
 * Batas kuota Public API dijaga [RateLimiter] (4/menit, 500/hari). Kunci API
 * di-inject dari luar (jangan hardcode).
 */
class VirusTotalClient(
    private val apiKey: String?,
    private val http: OkHttpClient = OkHttpClient(),
    private val limiter: RateLimiter = RateLimiter(),
    private val baseUrl: String = "https://www.virustotal.com/api/v3",
) {
    /** Batas upload langsung Public API. */
    private val maxUploadBytes = 32L * 1024 * 1024

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun lookupHash(sha256: String): VtResult = withContext(Dispatchers.IO) {
        val key = apiKey?.takeIf { it.isNotBlank() } ?: return@withContext VtResult.NoApiKey
        if (!limiter.tryAcquire()) return@withContext VtResult.RateLimited

        val request = Request.Builder()
            .url("$baseUrl/files/$sha256")
            .header("x-apikey", key)
            .get()
            .build()

        runCatching {
            http.newCall(request).execute().use { resp ->
                when (resp.code) {
                    200 -> parseFileResponse(resp.body?.string().orEmpty(), sha256)
                    404 -> VtResult.NotFound
                    429 -> VtResult.RateLimited
                    401 -> VtResult.Error("API key VirusTotal ditolak (401).")
                    else -> VtResult.Error("HTTP ${resp.code}")
                }
            }
        }.getOrElse { VtResult.Error("Gagal menghubungi VirusTotal: ${it.message}") }
    }

    /**
     * Upload berkas ke VT lalu poll analisis sampai selesai (terbatas, hemat
     * kuota). Dipakai hanya bila [lookupHash] mengembalikan [VtResult.NotFound]
     * dan user setuju.
     */
    suspend fun uploadFile(bytes: ByteArray, fileName: String): VtResult = withContext(Dispatchers.IO) {
        val key = apiKey?.takeIf { it.isNotBlank() } ?: return@withContext VtResult.NoApiKey
        if (bytes.size > maxUploadBytes) {
            return@withContext VtResult.Error("Berkas melebihi 32 MB — tidak bisa diunggah lewat Public API.")
        }
        if (!limiter.tryAcquire()) return@withContext VtResult.RateLimited

        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file", fileName,
                bytes.toRequestBody("application/zip".toMediaType()),
            )
            .build()
        val request = Request.Builder()
            .url("$baseUrl/files")
            .header("x-apikey", key)
            .post(body)
            .build()

        val analysisId = runCatching {
            http.newCall(request).execute().use { resp ->
                if (resp.code != 200) return@withContext VtResult.Error("Upload gagal (HTTP ${resp.code}).")
                parseAnalysisId(resp.body?.string().orEmpty())
            }
        }.getOrElse { return@withContext VtResult.Error("Upload gagal: ${it.message}") }
            ?: return@withContext VtResult.Error("Respons upload tidak dikenali.")

        pollAnalysis(analysisId, key)
    }

    private suspend fun pollAnalysis(analysisId: String, key: String): VtResult {
        repeat(MAX_POLLS) {
            delay(POLL_DELAY_MS)
            if (!limiter.tryAcquire()) return VtResult.RateLimited
            val request = Request.Builder()
                .url("$baseUrl/analyses/$analysisId")
                .header("x-apikey", key)
                .get()
                .build()
            val result = runCatching {
                http.newCall(request).execute().use { resp ->
                    if (resp.code == 200) parseAnalysis(resp.body?.string().orEmpty()) else null
                }
            }.getOrNull()
            if (result is VtResult.Found) return result
        }
        return VtResult.Error("Analisis VirusTotal masih berjalan — coba cek lagi nanti.")
    }

    // --- Parsing (dipisah agar testable tanpa jaringan) ---

    internal fun parseFileResponse(bodyJson: String, sha256: String): VtResult {
        val parsed = runCatching { json.decodeFromString<FileResponse>(bodyJson) }.getOrNull()
        val stats = parsed?.data?.attributes?.lastAnalysisStats
            ?: return VtResult.Error("Respons VirusTotal tidak dikenali.")
        return VtResult.Found(stats.toModel(), permalink = "https://www.virustotal.com/gui/file/$sha256")
    }

    internal fun parseAnalysis(bodyJson: String): VtResult? {
        val parsed = runCatching { json.decodeFromString<AnalysisResponse>(bodyJson) }.getOrNull()
        val attr = parsed?.data?.attributes ?: return null
        if (attr.status != "completed") return null
        val stats = attr.stats ?: return null
        return VtResult.Found(stats.toModel())
    }

    internal fun parseAnalysisId(bodyJson: String): String? =
        runCatching { json.decodeFromString<AnalysisResponse>(bodyJson) }.getOrNull()?.data?.id

    private companion object {
        const val MAX_POLLS = 6
        const val POLL_DELAY_MS = 15_000L
    }

    // --- DTO ---

    @Serializable
    private data class FileResponse(val data: FileData? = null)

    @Serializable
    private data class FileData(val attributes: FileAttributes? = null)

    @Serializable
    private data class FileAttributes(
        @SerialName("last_analysis_stats") val lastAnalysisStats: StatsDto? = null,
    )

    @Serializable
    private data class AnalysisResponse(val data: AnalysisData? = null)

    @Serializable
    private data class AnalysisData(
        val id: String? = null,
        val attributes: AnalysisAttributes? = null,
    )

    @Serializable
    private data class AnalysisAttributes(
        val status: String? = null,
        val stats: StatsDto? = null,
    )

    @Serializable
    private data class StatsDto(
        val malicious: Int = 0,
        val suspicious: Int = 0,
        val harmless: Int = 0,
        val undetected: Int = 0,
        val timeout: Int = 0,
    ) {
        fun toModel() = VtStats(malicious, suspicious, harmless, undetected, timeout)
    }
}
