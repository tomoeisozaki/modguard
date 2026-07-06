package dev.tomoeisozaki.modguard.core.rules

import dev.tomoeisozaki.modguard.core.model.Finding
import dev.tomoeisozaki.modguard.core.model.Severity

/**
 * Menerjemahkan hasil VirusTotal jadi skor:
 * - Banyak engine menandai jahat → tambah skor (makin banyak, makin tinggi).
 * - Dikenal & bersih → pengurang skor (mirip KNOWN_GOOD).
 *
 * Bobot dihitung dinamis dari jumlah deteksi, jadi parameter `weight` diabaikan.
 */
object VtReputationRule : Rule {
    override val id = "VT_REPUTATION"
    override val title = "Reputasi VirusTotal"
    override val severity = Severity.HIGH
    override val defaultWeight = 0

    override fun evaluate(context: ScanContext, weight: Int): List<Finding> {
        val stats = context.vtStats ?: return emptyList()

        if (stats.flagged > 0) {
            val computed = (30 + stats.flagged * 10).coerceAtMost(90)
            return listOf(
                Finding(
                    ruleId = id,
                    title = title,
                    severity = if (stats.malicious > 0) Severity.HIGH else Severity.MEDIUM,
                    weight = computed,
                    explanation = "${stats.flagged} dari ${stats.totalEngines} mesin antivirus di " +
                        "VirusTotal menandai berkas ini berbahaya/mencurigakan.",
                ),
            )
        }

        if (stats.isClean) {
            return listOf(
                Finding(
                    ruleId = id,
                    title = "Bersih menurut VirusTotal",
                    severity = Severity.INFO,
                    weight = -30,
                    explanation = "Tidak ada dari ${stats.totalEngines} mesin antivirus di " +
                        "VirusTotal yang menandai berkas ini.",
                ),
            )
        }
        return emptyList()
    }
}
