package dev.tomoeisozaki.modguard.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Penyimpanan terenkripsi khusus rahasia (API key VirusTotal). Tidak pernah
 * di-hardcode. Bila enkripsi gagal diinisialisasi (device tertentu), fallback
 * ke SharedPreferences biasa agar app tidak crash.
 */
class SecureKeyStore(context: Context) {

    private val prefs: SharedPreferences = runCatching {
        val masterKey = MasterKey.Builder(context.applicationContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context.applicationContext,
            "modguard_secure",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrElse {
        context.applicationContext.getSharedPreferences("modguard_secure_fallback", Context.MODE_PRIVATE)
    }

    var virusTotalApiKey: String?
        get() = prefs.getString(KEY_VT, null)?.takeIf { it.isNotBlank() }
        set(value) {
            prefs.edit().apply {
                if (value.isNullOrBlank()) remove(KEY_VT) else putString(KEY_VT, value)
            }.apply()
        }

    private companion object {
        const val KEY_VT = "vt_api_key"
    }
}
