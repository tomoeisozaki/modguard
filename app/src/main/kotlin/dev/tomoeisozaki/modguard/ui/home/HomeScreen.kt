package dev.tomoeisozaki.modguard.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.tomoeisozaki.modguard.ui.ScanUiState
import dev.tomoeisozaki.modguard.ui.components.verdictColor
import dev.tomoeisozaki.modguard.core.model.Verdict
import android.net.Uri
import androidx.compose.runtime.LaunchedEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    scanState: ScanUiState,
    onPickModule: (Uri) -> Unit,
    onOpenResult: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenInstalled: () -> Unit,
    onOpenThreats: () -> Unit,
) {
    // Ketika scan selesai (berhasil / gagal), pindah ke layar hasil.
    LaunchedEffect(scanState) {
        if (scanState is ScanUiState.Ready || scanState is ScanUiState.Failed) {
            onOpenResult()
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? -> uri?.let(onPickModule) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ModGuard") },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Pengaturan")
                    }
                },
            )
        },
    ) { inner ->
        HomeContent(
            isScanning = scanState is ScanUiState.Scanning,
            onScanClick = { picker.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed")) },
            onOpenInstalled = onOpenInstalled,
            onOpenThreats = onOpenThreats,
            padding = inner,
        )
    }
}

@Composable
private fun HomeContent(
    isScanning: Boolean,
    onScanClick: () -> Unit,
    onOpenInstalled: () -> Unit,
    onOpenThreats: () -> Unit,
    padding: PaddingValues,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Filled.Security,
            contentDescription = null,
            tint = verdictColor(Verdict.CLEAN),
            modifier = Modifier.size(96.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text("ModGuard", style = MaterialTheme.typography.headlineMedium)
        Text(
            "Pindai modul root sebelum dipasang. Aman, Perlu Perhatian, atau Berbahaya.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(32.dp))
        if (isScanning) {
            CircularProgressIndicator()
            Spacer(Modifier.height(12.dp))
            Text("Memindai…", style = MaterialTheme.typography.bodyMedium)
        } else {
            Button(onClick = onScanClick) {
                Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text("Scan Modul (.zip)")
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onOpenInstalled) {
                Icon(Icons.Filled.Inventory2, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text("Modul Terpasang")
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onOpenThreats) {
                Icon(Icons.Filled.Warning, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text("Peringatan & Diabaikan")
            }
        }
    }
}
