package dev.tomoeisozaki.modguard.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import dev.tomoeisozaki.modguard.ui.home.HomeScreen
import dev.tomoeisozaki.modguard.ui.installed.InstalledModulesScreen
import dev.tomoeisozaki.modguard.ui.result.ScanResultScreen
import dev.tomoeisozaki.modguard.ui.settings.SettingsScreen
import dev.tomoeisozaki.modguard.ui.threats.ThreatsScreen

private object Routes {
    const val HOME = "home"
    const val RESULT = "result"
    const val SETTINGS = "settings"
    const val INSTALLED = "installed"
    const val THREATS = "threats"
}

@Composable
fun ModGuardApp(
    viewModel: ModGuardViewModel,
    onRequestOverrideAuth: (onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val scanState by viewModel.scan.collectAsStateWithLifecycle()

    androidx.compose.runtime.LaunchedEffect(Unit) { viewModel.onAppStart() }

    NavHost(navController = navController, startDestination = Routes.HOME, modifier = modifier) {
        composable(Routes.HOME) {
            HomeScreen(
                scanState = scanState,
                onPickModule = viewModel::scanUri,
                onOpenResult = { navController.navigate(Routes.RESULT) },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenInstalled = { navController.navigate(Routes.INSTALLED) },
                onOpenThreats = { navController.navigate(Routes.THREATS) },
            )
        }
        composable(Routes.THREATS) {
            ThreatsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable(Routes.INSTALLED) {
            InstalledModulesScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() },
                onOpenResult = { navController.navigate(Routes.RESULT) },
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
