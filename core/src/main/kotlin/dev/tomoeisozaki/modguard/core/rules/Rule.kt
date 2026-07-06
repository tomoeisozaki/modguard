package dev.tomoeisozaki.modguard.core.rules

import dev.tomoeisozaki.modguard.core.model.Finding
import dev.tomoeisozaki.modguard.core.model.Severity

/**
 * Satu aturan deteksi. Menghasilkan daftar [Finding] untuk sebuah [ScanContext].
 * Bobot efektif diberikan oleh registry (bisa dioverride user), jadi rule tidak
 * meng-hardcode bobot ke dalam Finding-nya sendiri.
 */
interface Rule {
    val id: String
    val title: String
    val severity: Severity
    val defaultWeight: Int

    fun evaluate(context: ScanContext, weight: Int): List<Finding>
}

/**
 * Utilitas memindai script baris demi baris dengan regex, menghasilkan Finding
 * yang explainable (file + nomor baris + snippet aman).
 */
internal fun scanScriptLines(
    scripts: Map<String, String>,
    pattern: Regex,
    ruleId: String,
    title: String,
    severity: Severity,
    weight: Int,
    explanation: String,
): List<Finding> {
    val findings = ArrayList<Finding>()
    for ((file, content) in scripts) {
        content.lineSequence().forEachIndexed { index, line ->
            if (pattern.containsMatchIn(line)) {
                findings += Finding(
                    ruleId = ruleId,
                    title = title,
                    severity = severity,
                    weight = weight,
                    explanation = explanation,
                    file = file,
                    line = index + 1,
                    snippet = Finding.sanitizeSnippet(line),
                )
            }
        }
    }
    return findings
}
