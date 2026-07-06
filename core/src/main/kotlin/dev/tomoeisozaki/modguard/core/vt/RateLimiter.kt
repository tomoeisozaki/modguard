package dev.tomoeisozaki.modguard.core.vt

/**
 * Rate limiter untuk VirusTotal Public API: maksimal 4 request/menit dan
 * 500/hari. Thread-safe, berbasis timestamp in-memory.
 */
class RateLimiter(
    private val perMinute: Int = 4,
    private val perDay: Int = 500,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val timestamps = ArrayDeque<Long>()
    private val lock = Any()

    /** Coba pakai satu kuota. True jika boleh lanjut, false jika kena limit. */
    fun tryAcquire(): Boolean = synchronized(lock) {
        val now = clock()
        // Buang timestamp lebih tua dari 24 jam.
        while (timestamps.isNotEmpty() && now - timestamps.first() >= DAY_MS) {
            timestamps.removeFirst()
        }
        val inLastMinute = timestamps.count { now - it < MINUTE_MS }
        if (inLastMinute >= perMinute) return false
        if (timestamps.size >= perDay) return false
        timestamps.addLast(now)
        true
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val DAY_MS = 24 * 60 * 60_000L
    }
}
