package dev.tomoeisozaki.modguard.core.rules

import dev.tomoeisozaki.modguard.core.model.Finding
import kotlinx.serialization.Serializable

/** Konfigurasi per-rule yang bisa disimpan user (Settings). */
@Serializable
data class RuleConfig(
    val enabled: Boolean = true,
    /** Override bobot; null = pakai [Rule.defaultWeight]. */
    val weightOverride: Int? = null,
)

/**
 * Registry rule: menyimpan daftar rule + konfigurasinya (enable/disable & bobot),
 * dan menjalankan yang aktif terhadap sebuah [ScanContext].
 */
class RuleRegistry(
    private val rules: List<Rule> = BUILTIN_RULES,
    private val config: Map<String, RuleConfig> = emptyMap(),
) {
    /** Metadata semua rule (untuk ditampilkan di layar Settings). */
    val ruleInfos: List<RuleInfo>
        get() = rules.map { r ->
            val c = config[r.id]
            RuleInfo(
                id = r.id,
                title = r.title,
                severity = r.severity,
                effectiveWeight = c?.weightOverride ?: r.defaultWeight,
                defaultWeight = r.defaultWeight,
                enabled = c?.enabled ?: true,
            )
        }

    fun evaluate(context: ScanContext): List<Finding> {
        val findings = ArrayList<Finding>()
        for (rule in rules) {
            val c = config[rule.id]
            if (c?.enabled == false) continue
            val weight = c?.weightOverride ?: rule.defaultWeight
            findings += rule.evaluate(context, weight)
        }
        return findings
    }

    fun withConfig(newConfig: Map<String, RuleConfig>): RuleRegistry =
        RuleRegistry(rules, newConfig)
}

/** Ringkasan satu rule untuk UI Settings. */
data class RuleInfo(
    val id: String,
    val title: String,
    val severity: dev.tomoeisozaki.modguard.core.model.Severity,
    val effectiveWeight: Int,
    val defaultWeight: Int,
    val enabled: Boolean,
)
