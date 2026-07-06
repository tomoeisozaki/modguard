package dev.tomoeisozaki.modguard.core.model

import kotlinx.serialization.Serializable

/**
 * Signature pattern dinamis dari database antivirus lokal — memperluas deteksi
 * tanpa update app. Diterapkan sebagai regex ke isi script modul.
 */
@Serializable
data class Signature(
    val id: String,
    val title: String,
    /** Pola regex yang dicocokkan per-baris script. */
    val pattern: String,
    val weight: Int = 30,
    val severity: Severity = Severity.MEDIUM,
    val explanation: String = "Cocok dengan signature database antivirus lokal.",
)

/** Bungkus database antivirus lokal yang dipakai saat scan (termasuk offline). */
@Serializable
data class AvDatabase(
    /** Hash SHA-256 berkas/modul yang dikenal jahat. */
    val badHashes: Set<String> = emptySet(),
    val signatures: List<Signature> = emptyList(),
    /** Versi/timestamp database (epoch millis) untuk info "terakhir diperbarui". */
    val updatedAt: Long = 0L,
) {
    val entryCount: Int get() = badHashes.size + signatures.size
}
