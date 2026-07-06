package dev.tomoeisozaki.modguard.core.rules

import dev.tomoeisozaki.modguard.core.model.ModuleInfo
import dev.tomoeisozaki.modguard.core.model.ModuleInventory
import dev.tomoeisozaki.modguard.core.model.ScannedFile
import dev.tomoeisozaki.modguard.core.model.Signature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignatureRulesTest {

    private fun ctx(
        files: List<ScannedFile> = emptyList(),
        scripts: Map<String, String> = emptyMap(),
        zipSha: String = "aa",
        bad: Set<String> = emptySet(),
    ) = ScanContext(
        moduleInfo = ModuleInfo("x", "X", "1", 1, "a", "d"),
        inventory = ModuleInventory(files = files, scripts = scripts),
        zipSha256 = zipSha,
        hasModuleProp = true,
        knownBadHashes = bad,
    )

    @Test
    fun `hash zip cocok database malware terdeteksi`() {
        val f = KnownMalwareHashRule.evaluate(ctx(zipSha = "badhash", bad = setOf("badhash")), 80)
        assertEquals(1, f.size)
        assertEquals("KNOWN_MALWARE_HASH", f[0].ruleId)
    }

    @Test
    fun `hash file cocok database malware terdeteksi`() {
        val file = ScannedFile("system/bin/x", 10, "deadbeef", true)
        val f = KnownMalwareHashRule.evaluate(ctx(files = listOf(file), bad = setOf("deadbeef")), 80)
        assertEquals(1, f.size)
        assertEquals("system/bin/x", f[0].file)
    }

    @Test
    fun `tanpa database malware tidak ada temuan`() {
        assertTrue(KnownMalwareHashRule.evaluate(ctx(zipSha = "clean"), 80).isEmpty())
    }

    @Test
    fun `signature dinamis mencocokkan pola di script`() {
        val sig = Signature(id = "miner", title = "Crypto miner", pattern = """stratum\+tcp""", weight = 60)
        val rule = SignatureRule(sig)
        val f = rule.evaluate(ctx(scripts = mapOf("service.sh" to "./xmrig -o stratum+tcp://pool:3333\n")), 60)
        assertEquals(1, f.size)
        assertEquals("SIG_miner", f[0].ruleId)
    }

    @Test
    fun `signature regex tidak valid diabaikan dengan aman`() {
        val sig = Signature(id = "bad", title = "Bad regex", pattern = "([unclosed", weight = 10)
        val rule = SignatureRule(sig)
        assertTrue(rule.evaluate(ctx(scripts = mapOf("service.sh" to "apa saja\n")), 10).isEmpty())
    }
}
