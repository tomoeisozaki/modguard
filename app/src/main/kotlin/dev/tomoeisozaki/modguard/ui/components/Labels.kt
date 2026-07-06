package dev.tomoeisozaki.modguard.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.tomoeisozaki.modguard.R
import dev.tomoeisozaki.modguard.core.model.Verdict

/** Localized verdict label (follows app/system language). */
@Composable
fun verdictLabel(verdict: Verdict): String = stringResource(
    when (verdict) {
        Verdict.CLEAN -> R.string.verdict_clean
        Verdict.WARNING -> R.string.verdict_warning
        Verdict.DANGER -> R.string.verdict_danger
    },
)
