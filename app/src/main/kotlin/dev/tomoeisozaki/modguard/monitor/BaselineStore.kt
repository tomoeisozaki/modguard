package dev.tomoeisozaki.modguard.monitor

import android.content.Context
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File

/** Penyimpanan baseline snapshot modul (JSON di filesDir). */
class BaselineStore(context: Context) {

    private val file = File(context.applicationContext.filesDir, "module_baseline.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = MapSerializer(String.serializer(), ModuleSnapshot.serializer())

    fun load(): Map<String, ModuleSnapshot> {
        if (!file.exists()) return emptyMap()
        return runCatching { json.decodeFromString(serializer, file.readText()) }
            .getOrDefault(emptyMap())
    }

    fun save(snapshots: Map<String, ModuleSnapshot>) {
        runCatching { file.writeText(json.encodeToString(serializer, snapshots)) }
    }

    fun isEmpty(): Boolean = !file.exists() || load().isEmpty()

    fun count(): Int = load().size
}
