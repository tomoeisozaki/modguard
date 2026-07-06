package dev.tomoeisozaki.modguard

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import dev.tomoeisozaki.modguard.auth.BiometricAuthenticator
import dev.tomoeisozaki.modguard.ui.ModGuardApp
import dev.tomoeisozaki.modguard.ui.ModGuardViewModel
import dev.tomoeisozaki.modguard.ui.theme.ModGuardTheme

class MainActivity : FragmentActivity() {

    private val viewModel: ModGuardViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val authenticator = BiometricAuthenticator(this)

        setContent {
            ModGuardTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ModGuardApp(
                        viewModel = viewModel,
                        onRequestOverrideAuth = { onSuccess, onError ->
                            authenticator.authenticate(
                                title = "Verifikasi identitas",
                                subtitle = "Konfirmasi untuk memasang modul berbahaya",
                                onSuccess = onSuccess,
                                onError = onError,
                            )
                        },
                    )
                }
            }
        }
    }
}
