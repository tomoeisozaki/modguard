package dev.tomoeisozaki.modguard.ui.installed

import androidx.compose.foundation.background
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
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.tomoeisozaki.modguard.R
import dev.tomoeisozaki.modguard.core.model.Verdict
import dev.tomoeisozaki.modguard.root.InstalledModule
import dev.tomoeisozaki.modguard.ui.InstalledUiState
import dev.tomoeisozaki.modguard.ui.ModGuardViewModel
import dev.tomoeisozaki.modguard.ui.ScanUiState
import dev.tomoeisozaki.modguard.ui.components.verdictColor

@Composable
fun InstalledBody(
    viewModel: ModGuardViewModel,
    onOpenResult: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.installed.collectAsStateWithLifecycle()
    val scanState by viewModel.scan.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.loadInstalledModules() }
    LaunchedEffect(scanState) {
        if (scanState is ScanUiState.Ready || scanState is ScanUiState.Failed) onOpenResult()
    }

    when (val s = state) {
        InstalledUiState.Loading -> Centered(modifier) { CircularProgressIndicator() }
        InstalledUiState.NoRoot -> Message(modifier, stringResource(R.string.installed_no_root))
        InstalledUiState.Empty -> Message(modifier, stringResource(R.string.installed_empty))
        is InstalledUiState.Error -> Message(modifier, stringResource(R.string.installed_error, s.message))
        is InstalledUiState.Loaded -> LazyColumn(
            modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Spacer(Modifier.height(4.dp)) }
            items(s.modules) { m -> ModuleRow(m) { viewModel.scanInstalled(m) } }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun ModuleRow(module: InstalledModule, onScan: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(module.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "${module.id} • v${module.version.ifBlank { "?" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row {
                    if (!module.enabled) StatusChip(stringResource(R.string.installed_disabled), verdictColor(Verdict.WARNING))
                    if (module.pendingRemove) {
                        Spacer(Modifier.size(6.dp))
                        StatusChip(stringResource(R.string.installed_pending_remove), verdictColor(Verdict.DANGER))
                    }
                }
            }
            FilledTonalButton(onClick = onScan) { Text(stringResource(R.string.installed_scan)) }
        }
    }
}

@Composable
private fun StatusChip(label: String, color: androidx.compose.ui.graphics.Color) {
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
private fun Centered(modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

@Composable
private fun Message(modifier: Modifier, text: String) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    }
}
