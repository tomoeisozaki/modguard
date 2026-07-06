package dev.tomoeisozaki.modguard.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.tomoeisozaki.modguard.R
import dev.tomoeisozaki.modguard.core.model.Verdict
import dev.tomoeisozaki.modguard.ui.DeviceSecurity
import dev.tomoeisozaki.modguard.ui.DeviceSecurityUiState
import dev.tomoeisozaki.modguard.ui.ModGuardViewModel
import dev.tomoeisozaki.modguard.ui.ModuleStatusUiState
import dev.tomoeisozaki.modguard.ui.components.verdictColor

@Composable
fun HomeDashboard(viewModel: ModGuardViewModel, modifier: Modifier = Modifier) {
    val state by viewModel.deviceSecurity.collectAsStateWithLifecycle()
    val moduleStatus by viewModel.moduleStatus.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (state is DeviceSecurityUiState.Idle) viewModel.assessDevice()
        viewModel.loadModuleStatus()
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(R.string.home_score_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )

        when (val s = state) {
            DeviceSecurityUiState.Idle, DeviceSecurityUiState.Assessing -> {
                Spacer(Modifier.height(24.dp))
                CircularProgressIndicator()
                Text(stringResource(R.string.home_assessing), style = MaterialTheme.typography.bodyMedium)
            }
            DeviceSecurityUiState.NoRoot ->
                Text(
                    stringResource(R.string.home_no_root),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            is DeviceSecurityUiState.Loaded -> ScoreContent(s.security)
        }

        // Realtime guard status line.
        (moduleStatus as? ModuleStatusUiState.Loaded)?.status?.let { st ->
            if (st.installed) {
                val on = st.watcherRunning
                Text(
                    stringResource(R.string.home_watcher) + ": " +
                        stringResource(if (on) R.string.home_watcher_on else R.string.home_watcher_off),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (on) verdictColor(Verdict.CLEAN) else verdictColor(Verdict.WARNING),
                )
            }
        }

        OutlinedButton(onClick = viewModel::assessDevice) {
            Text(stringResource(R.string.home_reassess))
        }
    }
}

@Composable
private fun ScoreContent(sec: DeviceSecurity) {
    val verdict = when {
        sec.score >= 80 -> Verdict.CLEAN
        sec.score >= 50 -> Verdict.WARNING
        else -> Verdict.DANGER
    }
    val color = verdictColor(verdict)

    Box(
        modifier = Modifier.size(160.dp).border(6.dp, color, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${sec.score}", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold, color = color)
            Text(stringResource(R.string.home_score_of), style = MaterialTheme.typography.labelSmall)
        }
    }

    if (sec.dangerous == 0 && sec.warning == 0) {
        Text(stringResource(R.string.home_all_clear), style = MaterialTheme.typography.bodyMedium, color = verdictColor(Verdict.CLEAN))
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Stat(stringResource(R.string.home_total_modules), sec.total.toString(), MaterialTheme.colorScheme.onSurface)
            Stat(stringResource(R.string.home_dangerous), sec.dangerous.toString(), verdictColor(Verdict.DANGER))
            Stat(stringResource(R.string.home_warning), sec.warning.toString(), verdictColor(Verdict.WARNING))
            Stat(stringResource(R.string.home_ignored), sec.ignored.toString(), MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Stat(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
