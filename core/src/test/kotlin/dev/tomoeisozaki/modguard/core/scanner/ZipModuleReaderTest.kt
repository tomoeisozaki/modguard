package dev.tomoeisozaki.modguard.core.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ZipModuleReaderTest {

    @Test
    fun `modul bersih terbaca lengkap`() {
        val art = ZipModuleReader.read(ZipFixtures.cleanAdblocker())

        assertTrue(art.hasModuleProp)
        assertNotNull(art.moduleInfo)
        val m = art.moduleInfo!!
        assertEquals("hosts_adblock", m.id)
        assertEquals("Hosts Adblocker", m.name)
        assertEquals(120L, m.versionCode)
        assertEquals("Tomoe", m.author)
        assertFalse(m.hasMissingMetadata)

        // Script lifecycle diekstrak sebagai string
        assertTrue(art.inventory.scripts.containsKey("customize.sh"))
        assertTrue(art.inventory.scripts.containsKey("service.sh"))
        // hosts adblocker tidak menaruh binary di system
        assertTrue(art.inventory.systemBinaries.isEmpty())
        assertEquals(64, art.zipSha256.length)
    }

    @Test
    fun `modul berbahaya script terekstrak untuk dianalisis`() {
        val art = ZipModuleReader.read(ZipFixtures.maliciousDownloader())

        val service = art.inventory.scripts["service.sh"]
        assertNotNull(service)
        assertTrue(service!!.contains("wget"))
        assertTrue(service.contains("base64 -d"))
        assertTrue(art.inventory.scripts.containsKey("post-fs-data.sh"))
        // module.prop author/description kosong → metadata tidak lengkap
        assertTrue(art.moduleInfo!!.hasMissingMetadata)
    }

    @Test
    fun `zip malformed melempar InvalidModuleException bukan crash`() {
        assertThrows(InvalidModuleException::class.java) {
            ZipModuleReader.read(ZipFixtures.malformed())
        }
    }

    @Test
    fun `zip kosong ditolak`() {
        assertThrows(InvalidModuleException::class.java) {
            ZipModuleReader.read(ByteArray(0))
        }
    }

    @Test
    fun `zip tanpa module_prop tetap terbaca dan binary system terdeteksi`() {
        val art = ZipModuleReader.read(ZipFixtures.noModuleProp())
        assertFalse(art.hasModuleProp)
        assertNull(art.moduleInfo)
        assertEquals(listOf("system/bin/mybin"), art.inventory.systemBinaries)
    }

    @Test
    fun `per-file hash terisi untuk tiap file`() {
        val art = ZipModuleReader.read(ZipFixtures.cleanAdblocker())
        assertTrue(art.inventory.files.isNotEmpty())
        assertTrue(art.inventory.files.all { it.sha256.length == 64 })
    }
}
