package dev.tomoeisozaki.modguard.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** Satu modul yang ditandai user "abaikan peringatan" (dianggap aman). */
@Serializable
data class IgnoredModule(
    val id: String,
    /**
     * Versi modul (dari module.prop) saat diabaikan. Abaikan berlaku selama versi
     * tidak berubah — stabil terhadap keributan file (mis. magic mount). Update
     * modul (versi naik) otomatis membatalkan abaikan.
     */
    val version: String,
    /** Fingerprint saat diabaikan (untuk referensi/tampilan saja). */
    val fingerprint: String = "",
    val name: String,
    val verdict: String,
    val score: Int,
    val ignoredAt: Long,
) {
    val key: String get() = "$id:$version"
}

/**
 * Daftar modul yang diabaikan (allowlist manual user). Notifikasi/peringatan tidak
 * muncul lagi untuk modul yang **id + versi**-nya cocok di sini.
 */
class IgnoreStore(context: Context) {

    private val file = File(context.applicationContext.filesDir, "ignore_list.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(IgnoredModule.serializer())

    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<IgnoredModule>> = _entries.asStateFlow()

    private fun load(): List<IgnoredModule> {
        if (!file.exists()) return emptyList()
        return runCatching { json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyList())
    }

    private fun persist(list: List<IgnoredModule>) {
        runCatching { file.writeText(json.encodeToString(serializer, list)) }
        _entries.value = list
    }

    /** Diabaikan bila ada entri dengan id sama & versi sama. */
    fun isIgnored(id: String, version: String): Boolean =
        _entries.value.any { it.id == id && it.version == version }

    fun add(entry: IgnoredModule) {
        // Satu entri per id (versi terbaru menggantikan yang lama).
        val without = _entries.value.filterNot { it.id == entry.id }
        persist(without + entry)
    }

    fun remove(id: String, version: String) {
        persist(_entries.value.filterNot { it.id == id && it.version == version })
    }

    /** Baris "id:version" untuk disinkronkan ke file module. */
    fun asModuleLines(): String =
        _entries.value.joinToString("\n") { "${it.id}:${it.version}" }
}
