package dev.tomoeisozaki.modguard.core.rules

import dev.tomoeisozaki.modguard.core.model.Finding
import dev.tomoeisozaki.modguard.core.model.Thresholds
import dev.tomoeisozaki.modguard.core.model.Verdict

/** Menjumlahkan bobot temuan, klamp 0..100, lalu memetakan ke [Verdict]. */
object ScoreCalculator {

    fun score(findings: List<Finding>): Int =
        findings.sumOf { it.weight }.coerceIn(0, 100)

    fun verdict(findings: List<Finding>, thresholds: Thresholds = Thresholds()): Verdict =
        Verdict.fromScore(score(findings), thresholds)
}
