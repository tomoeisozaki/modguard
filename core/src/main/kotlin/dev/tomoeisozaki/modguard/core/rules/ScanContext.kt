package dev.tomoeisozaki.modguard.core.rules

import dev.tomoeisozaki.modguard.core.model.ModuleInfo
import dev.tomoeisozaki.modguard.core.model.ModuleInventory
import dev.tomoeisozaki.modguard.core.model.VtStats

/**
 * Semua data yang tersedia untuk rule saat mengevaluasi sebuah modul.
 * Dibangun dari [dev.tomoeisozaki.modguard.core.scanner.ModuleArtifacts].
 */
data class ScanContext(
    val moduleInfo: ModuleInfo?,
    val inventory: ModuleInventory,
    val zipSha256: String,
    val hasModuleProp: Boolean,
    /** Hash SHA-256 yang dikenal bersih (allowlist lokal / hasil VT). */
    val knownGoodHashes: Set<String> = emptySet(),
    /** Hash SHA-256 yang dikenal jahat (database antivirus lokal / VT). */
    val knownBadHashes: Set<String> = emptySet(),
    /** Hasil enrichment VirusTotal untuk hash modul (null bila tidak dicek). */
    val vtStats: VtStats? = null,
) {
    /** Script yang berjalan saat/after boot (bukan install-time). */
    val bootScripts: Map<String, String>
        get() = inventory.scripts.filterKeys { it in BOOT_SCRIPT_NAMES }

    companion object {
        val BOOT_SCRIPT_NAMES = setOf(
            "post-fs-data.sh", "post-mount.sh", "service.sh", "boot-completed.sh",
        )
    }
}
