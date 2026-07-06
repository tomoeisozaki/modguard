package dev.tomoeisozaki.modguard.core.model

import kotlinx.serialization.Serializable

/**
 * Hasil akhir penilaian sebuah modul. Dipetakan dari skor risiko oleh
 * [dev.tomoeisozaki.modguard.core.rules.ScoreCalculator].
 */
@Serializable
enum class Verdict(val labelId: String) {
    /** Aman — boleh lanjut install. */
    CLEAN("Aman"),

    /** Ada temuan berisiko — user diminta konfirmasi sebelum lanjut. */
    WARNING("Perlu Perhatian"),

    /** Berbahaya — install diblok kecuali override manual. */
    DANGER("Berbahaya");

    companion object {
        /**
         * Ambang batas default (dapat dikonfigurasi lewat [Thresholds]).
         * `<30 = CLEAN`, `30..69 = WARNING`, `>=70 = DANGER`.
         */
        fun fromScore(score: Int, thresholds: Thresholds = Thresholds()): Verdict = when {
            score < thresholds.warning -> CLEAN
            score < thresholds.danger -> WARNING
            else -> DANGER
        }
    }
}

/** Ambang skor yang bisa dikonfigurasi user lewat Settings. */
@Serializable
data class Thresholds(
    val warning: Int = 30,
    val danger: Int = 70,
)
