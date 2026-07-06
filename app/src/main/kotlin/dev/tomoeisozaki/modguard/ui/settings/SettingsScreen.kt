package dev.tomoeisozaki.modguard.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.tomoeisozaki.modguard.core.rules.RuleConfig
import dev.tomoeisozaki.modguard.core.rules.RuleRegistry
import dev.tomoeisozaki.modguard.data.AvUpdateResult
import dev.tomoeisozaki.modguard.monitor.DiffResult
import dev.tomoeisozaki.modguard.root.ModuleSyncResult
import dev.tomoeisozaki.modguard.ui.AvUpdateUiState
import dev.tomoeisozaki.modguard.ui.ModGuardViewModel
import dev.tomoeisozaki.modguard.ui.ModuleStatusUiState
import dev.tomoeisozaki.modguard.ui.MonitorUiState
import dev.tomoeisozaki.modguard.ui.VtKeySyncUiState
import dev.tomoeisozaki.modguard.ui.components.verdictColor
import dev.tomoeisozaki.modguard.core.model.Verdict
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: ModGuardViewModel,
    onBack: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val avDb by viewModel.avDatabase.collectAsStateWithLifecycle()
    val avUpdate by viewModel.avUpdate.collectAsStateWithLifecycle()
    val monitor by viewModel.monitor.collectAsStateWithLifecycle()
    val vtKeySync by viewModel.vtKeySync.collectAsStateWithLifecycle()
    val moduleStatus by viewModel.moduleStatus.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.loadModuleStatus() }
    val ruleInfos = remember(settings.ruleConfig, avDb.signatures) {
        RuleRegistry(config = settings.ruleConfig).ruleInfos
    }
    var apiKey by remember { mutableStateOf(viewModel.virusTotalApiKey.orEmpty()) }
    var avUrl by remember(settings.avUpdateUrl) { mutableStateOf(settings.avUpdateUrl) }

    val notifPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* hasil diabaikan; monitoring tetap jalan, notifikasi mungkin tidak muncul */ }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pengaturan") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
            )
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // --- Status service module ---
            SectionCard("Status Service Module") {
                ModuleStatusView(
                    state = moduleStatus,
                    onReload = viewModel::loadModuleStatus,
                    onRestart = viewModel::restartWatcher,
                )
            }

            // --- Threshold ---
            SectionCard("Ambang Skor") {
                Text("WARNING mulai skor: ${settings.warningThreshold}", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = settings.warningThreshold.toFloat(),
                    onValueChange = { v ->
                        viewModel.updateSettings {
                            it.copy(warningThreshold = v.toInt().coerceIn(1, it.dangerThreshold - 1))
                        }
                    },
                    valueRange = 1f..99f,
                )
                Text("DANGER mulai skor: ${settings.dangerThreshold}", style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = settings.dangerThreshold.toFloat(),
                    onValueChange = { v ->
                        viewModel.updateSettings {
                            it.copy(dangerThreshold = v.toInt().coerceIn(it.warningThreshold + 1, 100))
                        }
                    },
                    valueRange = 2f..100f,
                )
            }

            // --- Database Antivirus (offline) ---
            SectionCard("Database Antivirus (offline)") {
                Text(
                    "${avDb.badHashes.size} hash + ${avDb.signatures.size} signature" +
                        (if (avDb.updatedAt > 0) " • diperbarui ${formatTime(avDb.updatedAt)}" else " • bawaan"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = avUrl,
                    onValueChange = { avUrl = it },
                    label = { Text("URL database (JSON / daftar hash)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        viewModel.updateSettings { it.copy(avUpdateUrl = avUrl.trim()) }
                        viewModel.updateAvDatabaseNow()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (avUpdate is AvUpdateUiState.Updating) {
                        CircularProgressIndicator(modifier = Modifier.height(18.dp))
                    } else {
                        Text("Simpan URL & update sekarang")
                    }
                }
                (avUpdate as? AvUpdateUiState.Done)?.let {
                    val msg = when (val r = it.result) {
                        is AvUpdateResult.Success -> "Berhasil: +${r.added} entri (total ${r.total})."
                        is AvUpdateResult.Failed -> "Gagal: ${r.message}"
                    }
                    Text(msg, style = MaterialTheme.typography.labelMedium)
                }
                ToggleRow(
                    label = "Auto-update saat online",
                    checked = settings.avAutoUpdate,
                    onCheckedChange = { on -> viewModel.updateSettings { it.copy(avAutoUpdate = on) } },
                )
                OutlinedButton(onClick = viewModel::resetAvDatabase, modifier = Modifier.fillMaxWidth()) {
                    Text("Reset ke database bawaan")
                }
            }

            // --- Monitoring modul terpasang ---
            SectionCard("Monitoring Modul (baseline & diff)") {
                Text(
                    "Deteksi perubahan file/script modul terpasang tanpa daemon boros baterai: " +
                        "cek saat app dibuka, boot, dan periodik.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ToggleRow(
                    label = "Aktifkan monitoring",
                    checked = settings.realtimeMonitoring,
                    onCheckedChange = { on ->
                        if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        viewModel.setMonitoring(on)
                    },
                )
                if (settings.realtimeMonitoring) {
                    Text("Interval cek periodik: ${settings.monitorIntervalHours} jam", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = settings.monitorIntervalHours.toFloat(),
                        onValueChange = { v -> viewModel.updateSettings { it.copy(monitorIntervalHours = v.toInt().coerceIn(1, 24)) } },
                        onValueChangeFinished = { viewModel.rescheduleMonitoring() },
                        valueRange = 1f..24f,
                    )
                    Text(
                        "Baseline: ${viewModel.baselineCount()} modul tersimpan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = viewModel::captureBaseline, modifier = Modifier.weight(1f)) {
                            Text("Tetapkan baseline")
                        }
                        Button(onClick = { viewModel.runMonitorCheck() }, modifier = Modifier.weight(1f)) {
                            Text("Periksa sekarang")
                        }
                    }
                    MonitorStatus(monitor)
                }
            }

            // --- VirusTotal ---
            SectionCard("VirusTotal") {
                ToggleRow(
                    label = "Aktifkan enrichment VirusTotal",
                    checked = settings.vtEnabled,
                    onCheckedChange = { on -> viewModel.updateSettings { it.copy(vtEnabled = on) } },
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("VirusTotal API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { viewModel.saveVtApiKey(apiKey) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Simpan API Key") }
                when (val sync = vtKeySync) {
                    VtKeySyncUiState.Syncing -> Text("Menyinkronkan ke module…", style = MaterialTheme.typography.labelSmall)
                    is VtKeySyncUiState.Done -> Text(
                        when (sync.result) {
                            ModuleSyncResult.Ok -> "✓ Tersimpan & dikirim ke module (dipakai untuk scan realtime)."
                            ModuleSyncResult.NoRoot -> "Tersimpan di app. Root tidak tersedia — module tidak ikut diperbarui."
                            ModuleSyncResult.ModuleNotInstalled -> "Tersimpan di app. Module ModGuard belum terpasang."
                            is ModuleSyncResult.Failed -> "Tersimpan di app. Gagal kirim ke module: ${sync.result.message}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    VtKeySyncUiState.Idle -> Unit
                }
                Text(
                    "Key disimpan terenkripsi di app; bila root & module ada, key ikut dikirim ke " +
                        "/data/adb/modguard agar scan realtime module memakainya.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // --- Rules ---
            SectionCard("Aturan Deteksi") {
                ruleInfos.forEach { info ->
                    ToggleRow(
                        label = "${info.title}  (${info.effectiveWeight})",
                        checked = info.enabled,
                        onCheckedChange = { on ->
                            viewModel.updateSettings { s ->
                                val current = s.ruleConfig[info.id] ?: RuleConfig()
                                s.copy(ruleConfig = s.ruleConfig + (info.id to current.copy(enabled = on)))
                            }
                        },
                    )
                }
            }

            Text(
                "Modul berbahaya (DANGER) tetap bisa dipasang, tapi wajib verifikasi sidik jari / " +
                    "sandi HP saat menekan tombol override.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text(
                "ModGuard ${dev.tomoeisozaki.modguard.BuildConfig.VERSION_NAME} · versi beta",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ModuleStatusView(
    state: ModuleStatusUiState,
    onReload: () -> Unit,
    onRestart: () -> Unit,
) {
    when (state) {
        ModuleStatusUiState.Idle, ModuleStatusUiState.Loading ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.height(18.dp))
                Spacer(Modifier.height(8.dp))
                Text("  Memeriksa status…", style = MaterialTheme.typography.bodySmall)
            }

        is ModuleStatusUiState.Loaded -> {
            val s = state.status
            when {
                !s.rootAvailable -> Text(
                    "Root tidak tersedia — tidak bisa memeriksa service module.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                !s.installed -> Text(
                    "Module ModGuard belum terpasang. Flash dist/modguard-apatch.zip lewat APatch Manager.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                else -> {
                    val running = s.watcherRunning
                    val color = if (running) verdictColor(Verdict.CLEAN) else verdictColor(Verdict.WARNING)
                    val statusText = if (running) {
                        "  Realtime AKTIF — berjalan sekarang" + (s.pid?.let { " (pid $it)" } ?: "")
                    } else {
                        "  Belum aktif"
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("●", color = color, style = MaterialTheme.typography.titleMedium)
                        Text(
                            statusText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = color,
                        )
                    }
                    Text(
                        if (running) "Modul yang kamu pasang/perbarui discan otomatis tanpa reboot."
                        else if (s.engineReady) "Tekan \"Aktifkan sekarang\" untuk menyalakan tanpa reboot."
                        else "Menunggu boot pertama — atau tekan \"Aktifkan sekarang\" untuk menyalakan tanpa reboot.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    s.version?.let { StatLine("Versi module", it) }
                    StatLine("Database hash", (s.badHashCount ?: 0).toString())
                    StatLine("Cache VirusTotal", (s.vtCacheCount ?: 0).toString())
                    StatLine("API key VT", if (s.hasApiKey) "terpasang" else "belum")
                    s.lastAlert?.let { StatLine("Alert terakhir", it) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onReload, modifier = Modifier.weight(1f)) { Text("Muat ulang") }
                        if (!running) {
                            Button(onClick = onRestart, modifier = Modifier.weight(1f)) { Text("Aktifkan sekarang") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text("$label: ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun MonitorStatus(monitor: MonitorUiState) {
    when (monitor) {
        MonitorUiState.Working -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.height(18.dp))
            Spacer(Modifier.height(8.dp))
            Text("  Memeriksa…", style = MaterialTheme.typography.bodySmall)
        }
        is MonitorUiState.Result -> when (val d = monitor.diff) {
            DiffResult.NoRoot -> Text("Butuh akses root.", style = MaterialTheme.typography.bodySmall)
            DiffResult.NoBaseline -> Text("Belum ada baseline — tetapkan dulu.", style = MaterialTheme.typography.bodySmall)
            is DiffResult.Checked -> {
                val suspicious = d.anomalies.filter { it.isSuspicious }
                val nonRisky = d.anomalies.filterNot { it.isSuspicious }
                Column {
                    if (suspicious.isEmpty()) {
                        Text("Tidak ada anomali berisiko.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(
                            "${suspicious.size} anomali berisiko:",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        suspicious.forEach {
                            Text("• ${it.moduleName}: ${it.summaryId}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (nonRisky.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${nonRisky.size} modul berubah tapi non-berisiko (kemungkinan artefak magic mount / manager). " +
                                "Tidak dinotifikasi. Jika ini normal untuk perangkatmu, tekan \"Tetapkan baseline\".",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        MonitorUiState.Idle -> Unit
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(4.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun formatTime(epochMillis: Long): String =
    SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(epochMillis))
