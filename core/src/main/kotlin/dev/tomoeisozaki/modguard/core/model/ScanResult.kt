package dev.tomoeisozaki.modguard.core.model

import kotlinx.serialization.Serializable

/**
 * Hasil scan sebuah modul. [Success] bila zip valid & selesai dianalisis,
 * [Error] bila zip rusak/tak valid — engine tidak boleh crash, selalu kembalikan
 * salah satu dari keduanya.
 */
@Serializable
sealed interface ScanResult {

    @Serializable
    data class Success(
        val module: ModuleInfo,
        val findings: List<Finding>,
        /** Skor akhir 0..100 setelah klamp. */
        val score: Int,
        val verdict: Verdict,
        /** SHA-256 seluruh file zip (untuk enrichment VT & baseline). */
        val zipSha256: String,
        val inventory: ModuleInventory,
    ) : ScanResult

    @Serializable
    data class Error(
        val message: String,
        val detail: String? = null,
    ) : ScanResult

    companion object {
        fun error(message: String, cause: Throwable? = null): Error =
            Error(message = message, detail = cause?.message)
    }
}
