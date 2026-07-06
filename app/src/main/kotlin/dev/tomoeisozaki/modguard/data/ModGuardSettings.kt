package dev.tomoeisozaki.modguard.data

import dev.tomoeisozaki.modguard.core.model.Thresholds
import dev.tomoeisozaki.modguard.core.rules.RuleConfig
import kotlinx.serialization.Serializable

/** State pengaturan yang bisa diubah user (disimpan sebagai JSON). */
@Serializable
data class ModGuardSettings(
    val warningThreshold: Int = 30,
    val dangerThreshold: Int = 70,
    /** Konfigurasi per-rule (enable/disable & override bobot). */
    val ruleConfig: Map<String, RuleConfig> = emptyMap(),
    val vtEnabled: Boolean = false,
    /** Override tersembunyi: izinkan lanjut install meski verdict DANGER (kini lewat biometrik). */
    val allowDangerOverride: Boolean = false,
    /** URL database antivirus untuk auto-fetch (JSON AvDatabase / daftar hash per baris). */
    val avUpdateUrl: String = "",
    /** Auto-update database saat online (WorkManager, ~harian). */
    val avAutoUpdate: Boolean = false,
    /** Monitoring modul terpasang (baseline + diff, event-driven & periodik). */
    val realtimeMonitoring: Boolean = false,
    /** Interval pengecekan periodik (jam). Minimum efektif 1 jam. */
    val monitorIntervalHours: Int = 6,
) {
    val thresholds: Thresholds get() = Thresholds(warning = warningThreshold, danger = dangerThreshold)
}
