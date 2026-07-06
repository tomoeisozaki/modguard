package dev.tomoeisozaki.modguard.core.scanner

import dev.tomoeisozaki.modguard.core.model.ModuleInventory
import dev.tomoeisozaki.modguard.core.model.ScannedFile
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/**
 * Membaca zip modul secara in-memory: inventaris file + hash, ekstraksi script
 * lifecycle, deteksi binary system baru, dan SHA-256 seluruh zip.
 *
 * Modul umumnya KB–MB sehingga aman diproses in-memory, dengan guard terhadap
 * zip yang terlalu besar / zip-bomb. Zip rusak/tidak valid → [InvalidModuleException]
 * (bukan crash), agar pemanggil bisa mengubahnya jadi `ScanResult.error`.
 */
object ZipModuleReader {

    /** Batas ukuran file zip mentah. */
    const val MAX_ZIP_SIZE: Long = 100L * 1024 * 1024 // 100 MB

    /** Batas akumulasi ukuran hasil dekompresi (proteksi zip-bomb). */
    const val MAX_UNCOMPRESSED_SIZE: Long = 400L * 1024 * 1024 // 400 MB

    /** Batas ukuran satu file yang dibaca ke memori. */
    const val MAX_ENTRY_SIZE: Long = 128L * 1024 * 1024 // 128 MB

    /** Script lifecycle yang isinya diekstrak untuk dianalisis Fase 2. */
    val LIFECYCLE_SCRIPTS = setOf(
        "customize.sh", "post-fs-data.sh", "post-mount.sh",
        "service.sh", "boot-completed.sh", "uninstall.sh",
    )

    private val SYSTEM_BINARY_REGEX =
        Regex("""(^|/)system/(bin|xbin|lib[^/]*)/[^/]+$""")

    private const val MODULE_PROP = "module.prop"

    fun read(bytes: ByteArray): ModuleArtifacts {
        if (bytes.isEmpty()) throw InvalidModuleException("File kosong.")
        if (bytes.size > MAX_ZIP_SIZE) {
            throw InvalidModuleException("Ukuran zip melebihi batas ${MAX_ZIP_SIZE / (1024 * 1024)} MB.")
        }
        if (!hasZipSignature(bytes)) {
            throw InvalidModuleException("Bukan file zip yang valid (signature tidak cocok).")
        }

        val zipSha256 = HashUtil.sha256(bytes)
        val files = ArrayList<ScannedFile>()
        val scripts = LinkedHashMap<String, String>()
        val systemBinaries = ArrayList<String>()
        var modulePropContent: String? = null
        var totalUncompressed = 0L

        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val path = normalizePath(entry.name)
                        val content = readEntry(zis)
                        totalUncompressed += content.size
                        if (totalUncompressed > MAX_UNCOMPRESSED_SIZE) {
                            throw InvalidModuleException(
                                "Isi zip terlalu besar setelah didekompresi (indikasi zip-bomb).",
                            )
                        }

                        val binary = looksBinary(content)
                        files += ScannedFile(
                            path = path,
                            size = content.size.toLong(),
                            sha256 = HashUtil.sha256(content),
                            isBinary = binary,
                        )

                        val base = path.substringAfterLast('/')
                        when {
                            base.equals(MODULE_PROP, ignoreCase = true) ->
                                modulePropContent = content.toString(Charsets.UTF_8)

                            base in LIFECYCLE_SCRIPTS ->
                                scripts[base] = content.toString(Charsets.UTF_8)
                        }
                        if (SYSTEM_BINARY_REGEX.containsMatchIn(path)) {
                            systemBinaries += path
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (e: InvalidModuleException) {
            throw e
        } catch (e: ZipException) {
            throw InvalidModuleException("Zip rusak / tidak bisa dibaca.", e)
        }

        if (files.isEmpty()) {
            throw InvalidModuleException("Zip tidak berisi file apa pun.")
        }

        val moduleInfo = modulePropContent?.let { ModulePropParser.parse(it) }
        return ModuleArtifacts(
            moduleInfo = moduleInfo,
            inventory = ModuleInventory(
                files = files,
                scripts = scripts,
                systemBinaries = systemBinaries,
            ),
            zipSha256 = zipSha256,
            hasModuleProp = modulePropContent != null,
        )
    }

    /** Konsumsi stream dari [InputStream] lalu delegasi ke [read]. */
    fun read(input: InputStream): ModuleArtifacts = read(input.readBytes())

    private fun readEntry(zis: ZipInputStream): ByteArray {
        val buffer = ByteArray(16 * 1024)
        val out = java.io.ByteArrayOutputStream()
        var total = 0L
        while (true) {
            val n = zis.read(buffer)
            if (n < 0) break
            total += n
            if (total > MAX_ENTRY_SIZE) {
                throw InvalidModuleException("Satu file di dalam zip melebihi batas ukuran.")
            }
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    private fun hasZipSignature(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() &&
            (bytes[2].toInt() == 0x03 || bytes[2].toInt() == 0x05 || bytes[2].toInt() == 0x07)

    private fun normalizePath(name: String): String =
        name.replace('\\', '/').removePrefix("./").trimStart('/')

    /** Heuristik biner: ada byte NUL di ~8KB pertama. */
    private fun looksBinary(content: ByteArray): Boolean {
        val limit = minOf(content.size, 8000)
        for (i in 0 until limit) {
            if (content[i].toInt() == 0) return true
        }
        return false
    }
}
