package dev.tomoeisozaki.modguard.data

import android.content.Context
import dev.tomoeisozaki.modguard.core.model.VtStats
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File

/** Cache hasil VirusTotal per-hash (hemat kuota Public API). */
class VtCacheStore(context: Context) {

    private val file = File(context.applicationContext.filesDir, "vt_cache.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = MapSerializer(String.serializer(), VtStats.serializer())

    private fun load(): MutableMap<String, VtStats> {
        if (!file.exists()) return mutableMapOf()
        return runCatching { json.decodeFromString(serializer, file.readText()).toMutableMap() }
            .getOrDefault(mutableMapOf())
    }

    fun get(sha256: String): VtStats? = load()[sha256]

    fun put(sha256: String, stats: VtStats) {
        val map = load()
        map[sha256] = stats
        runCatching { file.writeText(json.encodeToString(serializer, map)) }
    }
}
