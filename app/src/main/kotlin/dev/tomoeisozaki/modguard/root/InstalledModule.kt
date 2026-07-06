package dev.tomoeisozaki.modguard.root

/** Ringkasan satu modul yang sudah terpasang di /data/adb/modules/. */
data class InstalledModule(
    val id: String,
    val name: String,
    val version: String,
    val author: String?,
    /** false bila ada file penanda `disable`. */
    val enabled: Boolean,
    /** true bila ada file penanda `remove` (akan dihapus saat reboot). */
    val pendingRemove: Boolean,
    val path: String,
)

/** Hasil enumerasi modul terpasang. */
sealed interface InstalledModulesResult {
    data class Modules(val modules: List<InstalledModule>) : InstalledModulesResult
    data object NoRoot : InstalledModulesResult
    data object Empty : InstalledModulesResult
    data class Error(val message: String) : InstalledModulesResult
}
