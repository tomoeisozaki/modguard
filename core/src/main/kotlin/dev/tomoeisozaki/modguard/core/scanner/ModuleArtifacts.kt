package dev.tomoeisozaki.modguard.core.scanner

import dev.tomoeisozaki.modguard.core.model.ModuleInfo
import dev.tomoeisozaki.modguard.core.model.ModuleInventory

/**
 * Hasil mentah pembacaan zip oleh [ZipModuleReader] — sebelum rule engine (Fase 2)
 * menilai. [moduleInfo] null bila `module.prop` tidak ditemukan.
 */
data class ModuleArtifacts(
    val moduleInfo: ModuleInfo?,
    val inventory: ModuleInventory,
    val zipSha256: String,
    /** True bila `module.prop` ada di dalam zip. */
    val hasModuleProp: Boolean,
)

/** Zip rusak, bukan zip, kosong, atau melebihi batas ukuran/zip-bomb. */
class InvalidModuleException(message: String, cause: Throwable? = null) :
    Exception(message, cause)
