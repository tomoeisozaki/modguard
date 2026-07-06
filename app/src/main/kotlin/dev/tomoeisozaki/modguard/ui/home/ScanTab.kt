package dev.tomoeisozaki.modguard.ui.home

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.tomoeisozaki.modguard.R
import dev.tomoeisozaki.modguard.core.model.Verdict
import dev.tomoeisozaki.modguard.ui.ScanUiState
import dev.tomoeisozaki.modguard.ui.components.verdictColor

@Composable
fun ScanTab(
    scanState: ScanUiState,
    onPickModule: (Uri) -> Unit,
    onOpenResult: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(scanState) {
        if (scanState is ScanUiState.Ready || scanState is ScanUiState.Failed) onOpenResult()
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let(onPickModule)
    }

    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Filled.Security,
            contentDescription = null,
            tint = verdictColor(Verdict.CLEAN),
            modifier = Modifier.size(84.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.scan_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.scan_hint),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(28.dp))
        if (scanState is ScanUiState.Scanning) {
            CircularProgressIndicator()
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.scanning), style = MaterialTheme.typography.bodyMedium)
        } else {
            Button(onClick = {
                picker.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed"))
            }) {
                Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.scan_button))
            }
        }
    }
}
