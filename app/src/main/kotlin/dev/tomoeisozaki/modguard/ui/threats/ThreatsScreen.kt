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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.tomoeisozaki.modguard.core.model.Verdict
import dev.tomoeisozaki.modguard.data.IgnoredModule
import dev.tomoeisozaki.modguard.ui.ModGuardViewModel
import dev.tomoeisozaki.modguard.ui.ThreatModule
import dev.tomoeisozaki.modguard.ui.ThreatsUiState
import dev.tomoeisozaki.modguard.ui.components.verdictColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreatsScreen(viewModel: ModGuardViewModel, onBack: () -> Unit) {
    val threats by viewModel.threats.collectAsStateWithLifecycle()
    val ignored by viewModel.ignoredModules.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.scanThreats() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Peringatan") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.scanThreats() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Pindai ulang")
                    }
                },
            )
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(inner).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { Spacer(Modifier.height(4.dp)) }

            item { SectionTitle("Berbahaya (belum diabaikan)") }
            when (val t = threats) {
                ThreatsUiState.Scanning, ThreatsUiState.Idle -> item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Memindai modul terpasang…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                is ThreatsUiState.Loaded ->
                    if (t.threats.isEmpty()) {
                        item { Text("Tidak ada modul berisiko. 🎉", style = MaterialTheme.typography.bodyMedium) }
                    } else {
                        items(t.threats) { th -> ThreatRow(th) { viewModel.ignoreThreat(th) } }
                    }
            }

            item { Spacer(Modifier.height(12.dp)); SectionTitle("Diabaikan (${ignored.size})") }
            if (ignored.isEmpty()) {
                item { Text("Belum ada yang diabaikan.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(ignored) { ig -> IgnoredRow(ig) { viewModel.unignore(ig) } }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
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
                Badge(t.verdict.labelId + " · " + t.score, verdictColor(t.verdict))
            }
            TextButton(onClick = onIgnore) { Text("Abaikan") }
        }
    }
}

@Composable
private fun IgnoredRow(ig: IgnoredModule, onUnignore: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(ig.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(ig.id, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                val v = runCatching { Verdict.valueOf(ig.verdict) }.getOrDefault(Verdict.WARNING)
                Badge("diabaikan · ${ig.verdict} ${ig.score}", verdictColor(v))
            }
            TextButton(onClick = onUnignore) { Text("Batalkan") }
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
