package dev.tomoeisozaki.modguard.core.model

import kotlinx.serialization.Serializable

/**
 * Metadata modul hasil parsing `module.prop`.
 *
 * Field wajib menurut spesifikasi APatch/Magisk/KernelSU: [id], [name], [version],
 * [versionCode]. [author] & [description] opsional (ketidaklengkapan ikut dinilai
 * oleh rule `PROP_INCOMPLETE`).
 */
@Serializable
data class ModuleInfo(
    val id: String,
    val name: String,
    val version: String,
    val versionCode: Long,
    val author: String? = null,
    val description: String? = null,
    /** Field `module.prop` lain yang tidak masuk skema standar (mis. updateJson). */
    val extras: Map<String, String> = emptyMap(),
) {
    /** True jika ada field wajib/penting yang kosong — dipakai rule PROP_INCOMPLETE. */
    val hasMissingMetadata: Boolean
        get() = id.isBlank() || name.isBlank() || version.isBlank() ||
            author.isNullOrBlank() || description.isNullOrBlank()

    companion object {
        /** Placeholder saat `module.prop` tidak ditemukan / tak bisa diparse. */
        val UNKNOWN = ModuleInfo(
            id = "",
            name = "(tidak diketahui)",
            version = "",
            versionCode = 0,
        )
    }
}
