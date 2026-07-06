package dev.tomoeisozaki.modguard.ui.threats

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.tomoeisozaki.modguard.R
import dev.tomoeisozaki.modguard.core.model.Verdict
import dev.tomoeisozaki.modguard.data.IgnoredModule
import dev.tomoeisozaki.modguard.ui.ModGuardViewModel
import dev.tomoeisozaki.modguard.ui.ThreatModule
import dev.tomoeisozaki.modguard.ui.ThreatsUiState
import dev.tomoeisozaki.modguard.ui.components.verdictColor

@Composable
fun ThreatsBody(viewModel: ModGuardViewModel, modifier: Modifier = Modifier) {
    val threats by viewModel.threats.collectAsStateWithLifecycle()
    val ignored by viewModel.ignoredModules.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (threats is ThreatsUiState.Idle) viewModel.assessDevice()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        item { SectionTitle(stringResource(R.string.warnings_dangerous)) }
        when (val t = threats) {
            ThreatsUiState.Scanning, ThreatsUiState.Idle -> item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.warnings_scanning), style = MaterialTheme.typography.bodySmall)
                }
            }
            is ThreatsUiState.Loaded ->
                if (t.threats.isEmpty()) {
                    item { Text(stringResource(R.string.warnings_none), style = MaterialTheme.typography.bodyMedium) }
                } else {
                    items(t.threats) { th -> ThreatRow(th) { viewModel.ignoreThreat(th) } }
                }
        }

        item { Spacer(Modifier.height(12.dp)); SectionTitle(stringResource(R.string.warnings_ignored, ignored.size)) }
        if (ignored.isEmpty()) {
            item { Text(stringResource(R.string.warnings_ignored_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(ignored) { ig -> IgnoredRow(ig) { viewModel.unignore(ig) } }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun ThreatRow(t: ThreatModule, onIgnore: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(t.id, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Badge("${t.verdict} · ${t.score}", verdictColor(t.verdict))
            }
            TextButton(onClick = onIgnore) { Text(stringResource(R.string.warnings_ignore)) }
        }
    }
}

@Composable
private fun IgnoredRow(ig: IgnoredModule, onUnignore: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(ig.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("${ig.id} • v${ig.version.ifBlank { "?" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                val v = runCatching { Verdict.valueOf(ig.verdict) }.getOrDefault(Verdict.WARNING)
                Badge("${ig.verdict} ${ig.score}", verdictColor(v))
            }
            TextButton(onClick = onUnignore) { Text(stringResource(R.string.warnings_restore)) }
        }
    }
}

@Composable
private fun Badge(label: String, color: androidx.compose.ui.graphics.Color) {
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
