package dev.tomoeisozaki.modguard.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerdictTest {

    @Test
    fun `skor di bawah 30 dianggap CLEAN`() {
        assertEquals(Verdict.CLEAN, Verdict.fromScore(0))
        assertEquals(Verdict.CLEAN, Verdict.fromScore(29))
    }

    @Test
    fun `skor 30 sampai 69 dianggap WARNING`() {
        assertEquals(Verdict.WARNING, Verdict.fromScore(30))
        assertEquals(Verdict.WARNING, Verdict.fromScore(69))
    }

    @Test
    fun `skor 70 ke atas dianggap DANGER`() {
        assertEquals(Verdict.DANGER, Verdict.fromScore(70))
        assertEquals(Verdict.DANGER, Verdict.fromScore(100))
    }

    @Test
    fun `threshold dapat dikonfigurasi`() {
        val strict = Thresholds(warning = 10, danger = 40)
        assertEquals(Verdict.WARNING, Verdict.fromScore(15, strict))
        assertEquals(Verdict.DANGER, Verdict.fromScore(40, strict))
    }

    @Test
    fun `module dengan author kosong terdeteksi tidak lengkap`() {
        val incomplete = ModuleInfo(
            id = "demo", name = "Demo", version = "1.0", versionCode = 1,
            author = null, description = "x",
        )
        assertTrue(incomplete.hasMissingMetadata)
    }

    @Test
    fun `module dengan metadata lengkap tidak diflag`() {
        val complete = ModuleInfo(
            id = "demo", name = "Demo", version = "1.0", versionCode = 1,
            author = "Tomoe", description = "Contoh modul",
        )
        assertFalse(complete.hasMissingMetadata)
    }
}
