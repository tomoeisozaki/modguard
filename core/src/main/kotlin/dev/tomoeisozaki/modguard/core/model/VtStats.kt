package dev.tomoeisozaki.modguard.core.model

import kotlinx.serialization.Serializable

/** Ringkasan hasil analisis VirusTotal (last_analysis_stats). */
@Serializable
data class VtStats(
    val malicious: Int,
    val suspicious: Int,
    val harmless: Int,
    val undetected: Int,
    val timeout: Int = 0,
) {
    val totalEngines: Int get() = malicious + suspicious + harmless + undetected + timeout
    val flagged: Int get() = malicious + suspicious
    val isClean: Boolean get() = totalEngines > 0 && flagged == 0
}
