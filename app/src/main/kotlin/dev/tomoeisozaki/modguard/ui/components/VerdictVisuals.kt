package dev.tomoeisozaki.modguard.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dangerous
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import dev.tomoeisozaki.modguard.core.model.Severity
import dev.tomoeisozaki.modguard.core.model.Verdict
import dev.tomoeisozaki.modguard.ui.theme.VerdictClean
import dev.tomoeisozaki.modguard.ui.theme.VerdictDanger
import dev.tomoeisozaki.modguard.ui.theme.VerdictWarning

fun verdictColor(verdict: Verdict): Color = when (verdict) {
    Verdict.CLEAN -> VerdictClean
    Verdict.WARNING -> VerdictWarning
    Verdict.DANGER -> VerdictDanger
}

fun verdictIcon(verdict: Verdict): ImageVector = when (verdict) {
    Verdict.CLEAN -> Icons.Filled.CheckCircle
    Verdict.WARNING -> Icons.Filled.Warning
    Verdict.DANGER -> Icons.Filled.Dangerous
}

fun severityColor(severity: Severity): Color = when (severity) {
    Severity.HIGH -> VerdictDanger
    Severity.MEDIUM -> VerdictWarning
    Severity.LOW -> VerdictWarning.copy(alpha = 0.7f)
    Severity.INFO -> VerdictClean
}
