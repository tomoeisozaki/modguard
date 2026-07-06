package dev.tomoeisozaki.modguard.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dev.tomoeisozaki.modguard.ui.result.ScanResultScreen
import dev.tomoeisozaki.modguard.ui.settings.SettingsScreen

private object Routes {
    const val MAIN = "main"
    const val RESULT = "result"
    const val SETTINGS = "settings"
}

@Composable
fun ModGuardApp(
    viewModel: ModGuardViewModel,
    onRequestOverrideAuth: (onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val scanState by viewModel.scan.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.onAppStart() }

    NavHost(navController = navController, startDestination = Routes.MAIN, modifier = modifier) {
        composable(Routes.MAIN) {
            MainScaffold(
                viewModel = viewModel,
                scanState = scanState,
                onPickModule = viewModel::scanUri,
                onOpenResult = { navController.navigate(Routes.RESULT) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.RESULT) {
            ScanResultScreen(
                viewModel = viewModel,
                onRequestOverrideAuth = onRequestOverrideAuth,
                onBack = {
                    viewModel.resetScan()
                    navController.popBackStack()
                },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
            )
        }
    }
}
