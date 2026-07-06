package dev.tomoeisozaki.modguard.ui.result

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.tomoeisozaki.modguard.core.model.Finding
import dev.tomoeisozaki.modguard.core.model.ScanResult
import dev.tomoeisozaki.modguard.core.model.Verdict
import dev.tomoeisozaki.modguard.root.InstallResult
import dev.tomoeisozaki.modguard.core.vt.VtResult
import dev.tomoeisozaki.modguard.ui.InstallUiState
import dev.tomoeisozaki.modguard.ui.ModGuardViewModel
import dev.tomoeisozaki.modguard.ui.ScanSource
import dev.tomoeisozaki.modguard.ui.ScanUiState
import dev.tomoeisozaki.modguard.ui.VtUiState
import dev.tomoeisozaki.modguard.ui.components.severityColor
import dev.tomoeisozaki.modguard.ui.components.verdictColor
import dev.tomoeisozaki.modguard.ui.components.verdictIcon

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanResultScreen(
    viewModel: ModGuardViewModel,
    onRequestOverrideAuth: (onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    val scanState by viewModel.scan.collectAsStateWithLifecycle()
    val installState by viewModel.install.collectAsStateWithLifecycle()
    val vtState by viewModel.vt.collectAsStateWithLifecycle()
    val ignored by viewModel.ignoredModules.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(androidx.compose.ui.res.stringResource(dev.tomoeisozaki.modguard.R.string.result_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = androidx.compose.ui.res.stringResource(dev.tomoeisozaki.modguard.R.string.action_back))
                    }
                },
            )
        },
    ) { inner ->
        when (val s = scanState) {
            is ScanUiState.Ready -> {
                val moduleId = s.result.module.id.ifBlank { s.fileName }
                val isIgnored = ignored.any { it.id == moduleId && it.version == s.result.module.version }
                ReadyContent(
                    modifier = Modifier.padding(inner),
                    fileName = s.fileName,
                    result = s.result,
                    installState = installState,
                    vtState = vtState,
                    showInstallGate = s.source == ScanSource.PREINSTALL && s.installUri != null,
                    showIgnore = s.source == ScanSource.INSTALLED && s.result.verdict != dev.tomoeisozaki.modguard.core.model.Verdict.CLEAN,
                    isIgnored = isIgnored,
                    onIgnore = viewModel::ignoreCurrentModule,
                    onInstall = { s.installUri?.let(viewModel::install) },
                    onUploadVt = viewModel::uploadToVirusTotal,
                    onRequestOverrideAuth = onRequestOverrideAuth,
                )
            }

            is ScanUiState.Failed -> FailedContent(Modifier.padding(inner), s.fileName, s.message)

            else -> Column(
                modifier = Modifier.fillMaxSize().padding(inner),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { CircularProgressIndicator() }
        }
    }
}

@Composable
private fun ReadyContent(
    modifier: Modifier,
    fileName: String,
    result: ScanResult.Success,
    installState: InstallUiState,
    vtState: VtUiState,
    showInstallGate: Boolean,
    showIgnore: Boolean,
    isIgnored: Boolean,
    onIgnore: () -> Unit,
    onInstall: () -> Unit,
    onUploadVt: () -> Unit,
    onRequestOverrideAuth: (onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        item { VerdictHeader(result.verdict, result.score) }
        item { ModuleSummary(fileName, result) }
        if (showIgnore) {
            item { IgnoreCard(isIgnored = isIgnored, onIgnore = onIgnore) }
        }
        if (vtState !is VtUiState.Disabled) {
            item { VtCard(vtState, onUploadVt) }
        }

        if (result.findings.isEmpty()) {
            item {
                Text(
                    "Tidak ada temuan berisiko.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            item {
                Text(
                    "Temuan (${result.findings.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            items(result.findings) { finding -> FindingCard(finding) }
        }

        if (showInstallGate) {
            item {
                InstallGate(
                    verdict = result.verdict,
                    installState = installState,
                    onInstall = onInstall,
                    onRequestOverrideAuth = onRequestOverrideAuth,
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun VerdictHeader(verdict: Verdict, score: Int) {
    val color = verdictColor(verdict)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.14f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(verdictIcon(verdict), contentDescription = null, tint = color, modifier = Modifier.size(48.dp))
            Spacer(Modifier.size(16.dp))
            Column {
                Text(
                    dev.tomoeisozaki.modguard.ui.components.verdictLabel(verdict),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = color,
                )
                Text(
                    androidx.compose.ui.res.stringResource(dev.tomoeisozaki.modguard.R.string.result_risk_score, score),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun ModuleSummary(fileName: String, result: ScanResult.Success) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(result.module.name, style = MaterialTheme.typography.titleMedium)
            InfoLine("Berkas", fileName)
            InfoLine("ID", result.module.id.ifBlank { "—" })
            InfoLine("Versi", result.module.version.ifBlank { "—" })
            InfoLine("Author", result.module.author ?: "—")
            InfoLine("Jumlah file", result.inventory.fileCount.toString())
            InfoLine("SHA-256", result.zipSha256.take(16) + "…")
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            "$label: ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun IgnoreCard(isIgnored: Boolean, onIgnore: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isIgnored) {
                Text(
                    "Peringatan untuk modul ini sudah diabaikan — dianggap aman, notifikasi tidak akan muncul lagi " +
                        "(kecuali modul berubah). Kelola di menu \"Peringatan\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(
                    "Yakin modul ini sebenarnya aman? Abaikan peringatannya agar tidak dinotifikasi berulang.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onIgnore) { Text("Abaikan peringatan (anggap aman)") }
            }
        }
    }
}

@Composable
private fun VtCard(state: VtUiState, onUpload: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("VirusTotal", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            when (state) {
                VtUiState.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Memeriksa reputasi hash…", style = MaterialTheme.typography.bodySmall)
                }
                VtUiState.Uploading -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Mengunggah & menganalisis…", style = MaterialTheme.typography.bodySmall)
                }
                is VtUiState.Result -> when (val r = state.result) {
                    is VtResult.Found -> {
                        val flagged = r.stats.flagged
                        val color = if (flagged > 0) verdictColor(Verdict.DANGER) else verdictColor(Verdict.CLEAN)
                        Text(
                            if (flagged > 0) "$flagged / ${r.stats.totalEngines} mesin menandai berbahaya"
                            else "Bersih — 0 / ${r.stats.totalEngines} mesin menandai",
                            style = MaterialTheme.typography.bodyMedium,
                            color = color,
                        )
                    }
                    VtResult.NotFound -> {
                        Text("Hash belum dikenal VirusTotal.", style = MaterialTheme.typography.bodySmall)
                        if (state.canUpload) {
                            Button(onClick = onUpload, modifier = Modifier.fillMaxWidth()) {
                                Text("Unggah ke VirusTotal")
                            }
                        }
                    }
                    VtResult.RateLimited -> Text("Kuota VirusTotal tercapai — coba lagi nanti.", style = MaterialTheme.typography.bodySmall)
                    VtResult.NoApiKey -> Text("API key VirusTotal belum diatur.", style = MaterialTheme.typography.bodySmall)
                    is VtResult.Error -> Text(r.message, style = MaterialTheme.typography.bodySmall)
                }
                VtUiState.Disabled -> Unit
            }
        }
    }
}

@Composable
private fun FindingCard(finding: Finding) {
    // Buka otomatis temuan isi hasil decode agar plaintext-nya langsung terlihat.
    var expanded by remember { mutableStateOf(finding.ruleId == "DECODED_PAYLOAD") }
    val color = severityColor(finding.severity)
    Card(
        modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(finding.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row {
                        SeverityChip(finding.severity.labelId, color)
                        Spacer(Modifier.size(8.dp))
                        Text(
                            (if (finding.weight >= 0) "+" else "") + "${finding.weight}",
                            style = MaterialTheme.typography.labelMedium,
                            color = color,
                        )
                    }
                }
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                )
            }
            if (expanded) {
                Spacer(Modifier.height(8.dp))
                Text(finding.explanation, style = MaterialTheme.typography.bodySmall)
                finding.file?.let {
                    Spacer(Modifier.height(6.dp))
                    val loc = it + (finding.line?.let { l -> ":$l" } ?: "")
                    Text(
                        "Lokasi: $loc",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                finding.snippet?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SeverityChip(label: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun InstallGate(
    verdict: Verdict,
    installState: InstallUiState,
    onInstall: () -> Unit,
    onRequestOverrideAuth: (onSuccess: () -> Unit, onError: (String) -> Unit) -> Unit,
) {
    var showWarningDialog by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        when (installState) {
            is InstallUiState.InProgress -> {
                CircularProgressIndicator()
                Spacer(Modifier.height(8.dp))
                Text("Memasang modul…")
                return
            }

            is InstallUiState.Done -> {
                InstallOutcome(installState.result)
                return
            }

            InstallUiState.Idle -> Unit
        }

        when (verdict) {
            Verdict.CLEAN -> Button(onClick = onInstall, modifier = Modifier.fillMaxWidth()) {
                Text("Lanjutkan Install")
            }

            Verdict.WARNING -> Button(
                onClick = { showWarningDialog = true },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = verdictColor(Verdict.WARNING)),
            ) { Text("Tinjau & Lanjutkan") }

            Verdict.DANGER -> {
                Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                    Text("Ditolak demi keamanan")
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = {
                    authError = null
                    onRequestOverrideAuth(
                        { onInstall() },
                        { err -> authError = err },
                    )
                }) {
                    Text("Pasang tetap — verifikasi sidik jari / sandi", color = verdictColor(Verdict.DANGER))
                }
                authError?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        color = verdictColor(Verdict.DANGER),
                    )
                }
            }
        }
    }

    if (showWarningDialog) {
        AlertDialog(
            onDismissRequest = { showWarningDialog = false },
            title = { Text("Modul punya temuan berisiko") },
            text = { Text("Modul ini menandai beberapa perilaku berisiko. Tetap pasang?") },
            confirmButton = {
                TextButton(onClick = {
                    showWarningDialog = false
                    onInstall()
                }) { Text("Saya paham, lanjut") }
            },
            dismissButton = {
                TextButton(onClick = { showWarningDialog = false }) { Text("Batal") }
            },
        )
    }
}

@Composable
private fun InstallOutcome(result: InstallResult) {
    val (color, text) = when (result) {
        is InstallResult.Success -> verdictColor(Verdict.CLEAN) to result.log
        is InstallResult.Failed -> verdictColor(Verdict.DANGER) to (result.reason +
            if (result.log.isNotBlank()) "\n\n${result.log}" else "")
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f)),
    ) {
        Text(text, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun FailedContent(modifier: Modifier, fileName: String, message: String) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(verdictIcon(Verdict.DANGER), contentDescription = null, tint = verdictColor(Verdict.DANGER), modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(12.dp))
        Text("Gagal memindai", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(fileName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium)
    }
}
