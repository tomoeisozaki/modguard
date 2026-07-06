package dev.tomoeisozaki.modguard.core.model

import kotlinx.serialization.Serializable

/** Satu file di dalam zip modul. */
@Serializable
data class ScannedFile(
    /** Path relatif di dalam zip, mis. `system/bin/foo`. */
    val path: String,
    val size: Long,
    /** SHA-256 isi file (hex). */
    val sha256: String,
    /** True bila kemungkinan besar file biner (bukan teks). */
    val isBinary: Boolean,
)

/**
 * Inventaris lengkap isi zip modul: daftar file, script lifecycle yang diekstrak,
 * dan penanda binary baru di path system. Diisi oleh Fase 1 (ZipModuleReader).
 */
@Serializable
data class ModuleInventory(
    val files: List<ScannedFile> = emptyList(),
    /** Isi script lifecycle (customize.sh, service.sh, dll) keyed by nama file. */
    val scripts: Map<String, String> = emptyMap(),
    /** Path binary baru di system/bin, system/xbin, system/lib*. */
    val systemBinaries: List<String> = emptyList(),
) {
    val fileCount: Int get() = files.size
    val totalSize: Long get() = files.sumOf { it.size }
}
