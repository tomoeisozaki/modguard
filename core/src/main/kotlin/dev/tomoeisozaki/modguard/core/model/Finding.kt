package dev.tomoeisozaki.modguard.core.model

import kotlinx.serialization.Serializable

/**
 * Satu temuan hasil evaluasi rule. Harus **explainable**: sebut file, baris,
 * potongan kode pemicu (sudah dipotong aman), dan penjelasan singkat Bahasa
 * Indonesia untuk ditampilkan di UI warning.
 */
@Serializable
data class Finding(
    /** ID rule pemicu, mis. `NET_FETCH_ON_BOOT`. */
    val ruleId: String,
    /** Judul singkat Bahasa Indonesia. */
    val title: String,
    val severity: Severity,
    /** Bobot skor yang disumbang temuan ini (boleh negatif untuk pengurang). */
    val weight: Int,
    /** Penjelasan Bahasa Indonesia: apa yang terdeteksi & kenapa berisiko. */
    val explanation: String,
    /** File tempat temuan, relatif terhadap root modul (mis. `service.sh`). Null = level modul. */
    val file: String? = null,
    /** Nomor baris (1-based) bila relevan. */
    val line: Int? = null,
    /** Potongan kode pemicu, sudah dipangkas agar aman ditampilkan. */
    val snippet: String? = null,
) {
    companion object {
        /** Batas panjang snippet agar tidak membanjiri UI / bocor payload penuh. */
        const val MAX_SNIPPET_LENGTH = 200

        /** Potong snippet ke panjang aman, satu baris. */
        fun sanitizeSnippet(raw: String): String {
            val oneLine = raw.trim().replace(Regex("\\s+"), " ")
            return if (oneLine.length <= MAX_SNIPPET_LENGTH) oneLine
            else oneLine.take(MAX_SNIPPET_LENGTH) + "…"
        }
    }
}
