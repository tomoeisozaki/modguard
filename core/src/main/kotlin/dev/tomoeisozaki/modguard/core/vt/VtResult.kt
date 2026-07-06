package dev.tomoeisozaki.modguard.core.vt

import dev.tomoeisozaki.modguard.core.model.VtStats

/** Hasil kueri VirusTotal. */
sealed interface VtResult {
    /** Hash sudah dikenal VT — hasil langsung tanpa upload. */
    data class Found(val stats: VtStats, val permalink: String? = null) : VtResult

    /** Hash belum pernah discan VT (bisa ditawarkan upload). */
    data object NotFound : VtResult

    /** Melebihi rate limit lokal (4/menit atau 500/hari). */
    data object RateLimited : VtResult

    /** API key belum diatur — fitur VT dinonaktifkan dengan anggun. */
    data object NoApiKey : VtResult

    data class Error(val message: String) : VtResult
}
