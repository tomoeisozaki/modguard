package dev.tomoeisozaki.modguard.core.scanner

import dev.tomoeisozaki.modguard.core.model.ModuleInfo

/**
 * Parser `module.prop` (format `key=value`, satu per baris, `#` = komentar).
 * Field standar APatch/Magisk/KernelSU: id, name, version, versionCode, author,
 * description. Sisanya masuk [ModuleInfo.extras].
 */
object ModulePropParser {

    private val STANDARD_KEYS = setOf(
        "id", "name", "version", "versioncode", "author", "description",
    )

    fun parse(content: String): ModuleInfo {
        val props = LinkedHashMap<String, String>()
        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val idx = line.indexOf('=')
            if (idx <= 0) continue
            val key = line.substring(0, idx).trim()
            val value = line.substring(idx + 1).trim()
            if (key.isNotEmpty()) props[key] = value
        }

        val extras = props
            .filterKeys { it.lowercase() !in STANDARD_KEYS }
            .toMap()

        fun get(key: String): String? =
            props.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value

        return ModuleInfo(
            id = get("id").orEmpty(),
            name = get("name").orEmpty(),
            version = get("version").orEmpty(),
            versionCode = get("versionCode")?.trim()?.toLongOrNull() ?: 0L,
            author = get("author")?.takeIf { it.isNotBlank() },
            description = get("description")?.takeIf { it.isNotBlank() },
            extras = extras,
        )
    }
}
