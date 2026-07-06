package dev.tomoeisozaki.modguard.core.vt

import dev.tomoeisozaki.modguard.core.model.ModuleInfo
import dev.tomoeisozaki.modguard.core.model.ModuleInventory
import dev.tomoeisozaki.modguard.core.model.VtStats
import dev.tomoeisozaki.modguard.core.rules.ScanContext
import dev.tomoeisozaki.modguard.core.rules.VtReputationRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VirusTotalTest {

    // --- RateLimiter ---

    @Test
    fun `rate limiter blokir setelah 4 per menit`() {
        var now = 0L
        val limiter = RateLimiter(perMinute = 4, clock = { now })
        repeat(4) { assertTrue(limiter.tryAcquire()) }
        assertFalse(limiter.tryAcquire())
        // Setelah 61 detik, kuota menit reset.
        now += 61_000
        assertTrue(limiter.tryAcquire())
    }

    @Test
    fun `rate limiter blokir setelah batas harian`() {
        var now = 0L
        val limiter = RateLimiter(perMinute = 1000, perDay = 3, clock = { now })
        repeat(3) { assertTrue(limiter.tryAcquire()); now += 1000 }
        assertFalse(limiter.tryAcquire())
    }

    // --- Parsing ---

    private val client = VirusTotalClient(apiKey = "dummy")

    @Test
    fun `parse response file dengan deteksi`() {
        val body = """
            {"data":{"id":"abc","attributes":{"last_analysis_stats":
            {"malicious":5,"suspicious":1,"undetected":40,"harmless":20,"timeout":0}}}}
        """.trimIndent()
        val r = client.parseFileResponse(body, "abc")
        assertTrue(r is VtResult.Found)
        val stats = (r as VtResult.Found).stats
        assertEquals(5, stats.malicious)
        assertEquals(6, stats.flagged)
    }

    @Test
    fun `parse analysis id`() {
        val body = """{"data":{"type":"analysis","id":"analysis-123"}}"""
        assertEquals("analysis-123", client.parseAnalysisId(body))
    }

    @Test
    fun `parse analysis belum completed mengembalikan null`() {
        val body = """{"data":{"attributes":{"status":"queued"}}}"""
        assertNull(client.parseAnalysis(body))
    }

    // --- VtReputationRule ---

    private fun ctx(stats: VtStats?) = ScanContext(
        moduleInfo = ModuleInfo("x", "X", "1", 1, "a", "d"),
        inventory = ModuleInventory(),
        zipSha256 = "h",
        hasModuleProp = true,
        vtStats = stats,
    )

    @Test
    fun `vt banyak deteksi menambah skor`() {
        val f = VtReputationRule.evaluate(ctx(VtStats(malicious = 10, suspicious = 0, harmless = 5, undetected = 50)), 0)
        assertEquals(1, f.size)
        assertTrue(f[0].weight > 0)
    }

    @Test
    fun `vt bersih menjadi pengurang`() {
        val f = VtReputationRule.evaluate(ctx(VtStats(malicious = 0, suspicious = 0, harmless = 60, undetected = 10)), 0)
        assertEquals(1, f.size)
        assertEquals(-30, f[0].weight)
    }

    @Test
    fun `vt null tidak menghasilkan temuan`() {
        assertTrue(VtReputationRule.evaluate(ctx(null), 0).isEmpty())
    }
}
