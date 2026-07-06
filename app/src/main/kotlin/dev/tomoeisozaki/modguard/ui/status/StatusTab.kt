package dev.tomoeisozaki.modguard.ui.status

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.tomoeisozaki.modguard.R
import dev.tomoeisozaki.modguard.core.model.Verdict
import dev.tomoeisozaki.modguard.monitor.MonitorScheduler
import dev.tomoeisozaki.modguard.ui.ModGuardViewModel
import dev.tomoeisozaki.modguard.ui.ModuleStatusUiState
import dev.tomoeisozaki.modguard.ui.components.verdictColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun StatusTab(viewModel: ModGuardViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val moduleStatus by viewModel.moduleStatus.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val crashLog by viewModel.crashLog.collectAsStateWithLifecycle()

    var refresh by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        viewModel.loadModuleStatus()
        viewModel.loadCrashLog()
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refresh++
    }

    // --- status pembacaan (dievaluasi ulang saat refresh berubah) ---
    val notifGranted = remember(refresh) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val biometricOk = remember(refresh) {
        BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }
    val batteryExempt = remember(refresh) {
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) ?: true
    }
    var scheduled by remember { mutableStateOf(false) }
    LaunchedEffect(refresh, settings.realtimeMonitoring) {
        scheduled = withContext(Dispatchers.IO) { MonitorScheduler.isScheduled(context) }
    }
    val status = (moduleStatus as? ModuleStatusUiState.Loaded)?.status
    val rootOk = status?.rootAvailable == true

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // --- Izin & akses ---
        Section(stringResource(R.string.status_permissions)) {
            StatusRow(stringResource(R.string.perm_root), rootOk, stringResource(if (rootOk) R.string.st_ok else R.string.st_missing))
            StatusRow(
                stringResource(R.string.perm_notifications), notifGranted,
                stringResource(if (notifGranted) R.string.st_ok else R.string.st_missing),
                action = if (!notifGranted) stringResource(R.string.act_grant) else null,
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        openAppSettings(context); }
                },
            )
            StatusRow(stringResource(R.string.perm_biometric), biometricOk, stringResource(if (biometricOk) R.string.st_ok else R.string.st_missing))
            StatusRow(
                stringResource(R.string.perm_battery), batteryExempt,
                stringResource(if (batteryExempt) R.string.st_ok else R.string.st_missing),
                action = if (!batteryExempt) stringResource(R.string.act_settings) else null,
                onAction = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                },
            )
            StatusRow(stringResource(R.string.perm_internet), true, stringResource(R.string.st_ok))
        }

        // --- Service ModGuard ---
        Section(stringResource(R.string.status_services)) {
            val watcherOn = status?.watcherRunning == true
            StatusRow(
                stringResource(R.string.svc_watcher), watcherOn,
                stringResource(if (watcherOn) R.string.st_active else R.string.st_inactive) +
                    (status?.version?.let { " · $it" } ?: ""),
                action = if (status?.installed == true && !watcherOn) stringResource(R.string.act_restart) else null,
                onAction = { viewModel.restartWatcher(); refresh++ },
            )
            StatusRow(
                stringResource(R.string.svc_monitoring),
                settings.realtimeMonitoring && scheduled,
                stringResource(if (settings.realtimeMonitoring && scheduled) R.string.st_on else R.string.st_off),
            )
            StatusRow(
                stringResource(R.string.svc_avupdate), settings.avAutoUpdate,
                stringResource(if (settings.avAutoUpdate) R.string.st_on else R.string.st_off),
            )
        }

        // --- Crash log ---
        Section(stringResource(R.string.status_crashlog)) {
            if (crashLog.isBlank()) {
                Text(stringResource(R.string.crash_none), style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(
                    crashLog.take(6000),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = viewModel::clearCrashLog, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.crash_clear))
                }
            }
        }

        TextButton(onClick = {
            viewModel.loadModuleStatus(); viewModel.loadCrashLog(); refresh++
        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_reload)) }
        Spacer(Modifier.height(16.dp))
    }
}

private fun openAppSettings(context: android.content.Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}")),
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun StatusRow(
    label: String,
    ok: Boolean,
    statusText: String,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val color = if (ok) verdictColor(Verdict.CLEAN) else verdictColor(Verdict.WARNING)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("●", color = color)
        Spacer(Modifier.height(4.dp))
        Column(Modifier.weight(1f).padding(start = 8.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(statusText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (action != null && onAction != null) {
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}
