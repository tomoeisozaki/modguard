package dev.tomoeisozaki.modguard.ui

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import dev.tomoeisozaki.modguard.R
import dev.tomoeisozaki.modguard.ui.home.HomeDashboard
import dev.tomoeisozaki.modguard.ui.home.ScanTab
import dev.tomoeisozaki.modguard.ui.installed.InstalledBody
import dev.tomoeisozaki.modguard.ui.status.StatusTab
import dev.tomoeisozaki.modguard.ui.threats.ThreatsBody

private enum class Tab(val titleRes: Int, val labelRes: Int, val icon: ImageVector) {
    HOME(R.string.home_score_title, R.string.nav_home, Icons.Filled.Home),
    SCAN(R.string.scan_title, R.string.nav_scan, Icons.Filled.Search),
    INSTALLED(R.string.installed_title, R.string.nav_installed, Icons.Filled.Inventory2),
    WARNINGS(R.string.warnings_title, R.string.nav_warnings, Icons.Filled.Warning),
    STATUS(R.string.status_title, R.string.nav_status, Icons.Filled.MonitorHeart),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScaffold(
    viewModel: ModGuardViewModel,
    scanState: ScanUiState,
    onOpenResult: () -> Unit,
    onOpenSettings: () -> Unit,
    onPickModule: (Uri) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (tab == Tab.HOME) stringResource(R.string.app_name) else stringResource(tab.titleRes)) },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.action_settings))
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = { Text(stringResource(t.labelRes)) },
                    )
                }
            }
        },
    ) { inner ->
        val bodyModifier = Modifier.padding(inner)
        when (tab) {
            Tab.HOME -> HomeDashboard(viewModel, bodyModifier)
            Tab.SCAN -> ScanTab(scanState, onPickModule, onOpenResult, bodyModifier)
            Tab.INSTALLED -> InstalledBody(viewModel, onOpenResult, bodyModifier)
            Tab.WARNINGS -> ThreatsBody(viewModel, bodyModifier)
            Tab.STATUS -> StatusTab(viewModel, bodyModifier)
        }
    }
}
