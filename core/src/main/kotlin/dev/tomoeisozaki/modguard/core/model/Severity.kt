package dev.tomoeisozaki.modguard.core.model

import kotlinx.serialization.Serializable

/** Tingkat keparahan sebuah temuan. Dipakai untuk sorting & warna di UI. */
@Serializable
enum class Severity(val labelId: String) {
    LOW("Rendah"),
    MEDIUM("Sedang"),
    HIGH("Tinggi"),
    INFO("Info");
}
