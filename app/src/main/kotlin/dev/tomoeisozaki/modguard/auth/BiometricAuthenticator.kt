package dev.tomoeisozaki.modguard.auth

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Verifikasi identitas pemilik HP lewat sidik jari ATAU PIN/pola/sandi layar
 * (device credential). Dipakai sebagai syarat mem-bypass blokir modul DANGER.
 */
class BiometricAuthenticator(private val activity: FragmentActivity) {

    private val allowed = BIOMETRIC_STRONG or DEVICE_CREDENTIAL

    /** Apakah perangkat bisa memverifikasi (punya sidik jari atau kunci layar). */
    fun canAuthenticate(): Boolean =
        BiometricManager.from(activity).canAuthenticate(allowed) ==
            BiometricManager.BIOMETRIC_SUCCESS

    fun authenticate(
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit = {},
    ) {
        if (!canAuthenticate()) {
            onError("Perangkat tidak punya sidik jari atau kunci layar yang aktif.")
            return
        }
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onError(errString.toString())
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(allowed)
            .build()
        prompt.authenticate(info)
    }
}
