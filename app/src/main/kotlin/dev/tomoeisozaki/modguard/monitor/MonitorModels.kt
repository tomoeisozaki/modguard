package dev.tomoeisozaki.modguard.monitor

import dev.tomoeisozaki.modguard.core.model.Verdict
import kotlinx.serialization.Serializable

/** Snapshot ringkas sebuah modul terpasang untuk baseline/diff. */
@Serializable
data class ModuleSnapshot(
    val id: String,
    val name: String,
    val version: String,
    /** Fingerprint deterministik seluruh modul (hash dari path+hash tiap file). */
    val fingerprint: String,
    /** Peta path → SHA-256 tiap file. */
    val files: Map<String, String>,
    val capturedAt: Long = System.currentTimeMillis(),
)

/** Jenis anomali yang terdeteksi diff. */
enum class AnomalyType { NEW_MODULE, REMOVED_MODULE, MODIFIED_WITHOUT_VERSION_BUMP, MODIFIED_WITH_VERSION_BUMP }

/** Satu anomali hasil perbandingan baseline vs kondisi sekarang. */
data class ModuleAnomaly(
    val moduleId: String,
    val moduleName: String,
    val type: AnomalyType,
    val changedFiles: List<String> = emptyList(),
    /** Versi modul saat ini (untuk mencocokkan daftar-abaikan). */
    val version: String = "",
    /** Fingerprint modul saat ini (referensi). */
    val fingerprint: String? = null,
    /** True bila ada file security-relevant (skrip/module.prop/binary system) yang berubah. */
    val securityRelevant: Boolean = false,
    /** Verdict hasil re-scan modul (jika di-scan ulang). */
    val rescanVerdict: Verdict? = null,
) {
    /**
     * Hanya dianggap mencurigakan (→ notifikasi) bila benar-benar berisiko:
     * re-scan DANGER, ATAU perubahan menyentuh file security-relevant. Perubahan
     * file non-security dengan verdict CLEAN (mis. artefak magic mount) TIDAK
     * memicu alert — mengurangi false-positive.
     */
    val isSuspicious: Boolean
        get() = when {
            rescanVerdict == Verdict.DANGER -> true
            type == AnomalyType.MODIFIED_WITHOUT_VERSION_BUMP -> securityRelevant
            type == AnomalyType.NEW_MODULE ->
                rescanVerdict == Verdict.DANGER || rescanVerdict == Verdict.WARNING
            else -> false
        }

    val summaryId: String
        get() = when (type) {
            AnomalyType.NEW_MODULE -> "Modul baru terpasang"
            AnomalyType.REMOVED_MODULE -> "Modul dihapus"
            AnomalyType.MODIFIED_WITHOUT_VERSION_BUMP ->
                if (securityRelevant) "Skrip/binary berubah tanpa naik versi (${changedFiles.size} file)"
                else "Berubah tanpa naik versi (non-berisiko, ${changedFiles.size} file)"
            AnomalyType.MODIFIED_WITH_VERSION_BUMP -> "Diperbarui (${changedFiles.size} file)"
        }
}
