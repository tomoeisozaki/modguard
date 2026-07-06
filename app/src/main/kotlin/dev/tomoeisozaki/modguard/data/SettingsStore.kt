package dev.tomoeisozaki.modguard.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Penyimpanan pengaturan sederhana berbasis SharedPreferences (JSON).
 * API key VirusTotal disimpan terpisah & terenkripsi lewat [SecureKeyStore].
 */
class SettingsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("modguard_settings", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<ModGuardSettings> = _settings.asStateFlow()

    private fun load(): ModGuardSettings {
        val raw = prefs.getString(KEY, null) ?: return ModGuardSettings()
        return runCatching { json.decodeFromString<ModGuardSettings>(raw) }
            .getOrDefault(ModGuardSettings())
    }

    fun update(transform: (ModGuardSettings) -> ModGuardSettings) {
        val next = transform(_settings.value)
        prefs.edit().putString(KEY, json.encodeToString(next)).apply()
        _settings.value = next
    }

    private companion object {
        const val KEY = "settings_json"
    }
}
