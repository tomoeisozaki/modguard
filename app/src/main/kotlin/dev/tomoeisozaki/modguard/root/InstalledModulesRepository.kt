package dev.tomoeisozaki.modguard.root

import dev.tomoeisozaki.modguard.core.model.ModuleInventory
import dev.tomoeisozaki.modguard.core.model.ScannedFile
import dev.tomoeisozaki.modguard.core.rules.ScanContext
import dev.tomoeisozaki.modguard.core.scanner.HashUtil
import dev.tomoeisozaki.modguard.core.scanner.ModulePropParser

/**
 * Membaca modul yang sudah terpasang di `/data/adb/modules/` lewat root shell.
 * Ringan: hanya mengambil `module.prop`, isi script lifecycle, dan hash per-file
 * (`sha256sum` di device) — tidak menarik seluruh isi berkas ke app.
 */
class InstalledModulesRepository {

    /** Lokasi modul terpasang (sama untuk APatch/Magisk/KernelSU). */
    private val modulesDir = "/data/adb/modules"

    private val lifecycleScripts = listOf(
        "customize.sh", "post-fs-data.sh", "post-mount.sh",
        "service.sh", "boot-completed.sh", "uninstall.sh",
    )

    private val systemBinaryRegex = Regex("""(^|/)system/(bin|xbin|lib[^/]*)/[^/]+$""")
    private val safeId = Regex("""^[A-Za-z0-9._-]+$""")

    // File yang dibuat/diubah oleh manager root & magic mount (bukan konten modul
    // asli) — dikecualikan dari fingerprint agar tidak dianggap "modul berubah".
    // HARUS sama dengan filter di apatch-module/scan.sh (mg_fingerprint).
    private val volatileRoot = setOf("disable", "remove", "skip_mount", "update", "verified")

    private fun isVolatilePath(rel: String): Boolean {
        val base = rel.substringAfterLast('/')
        return rel in volatileRoot ||
            rel == ".core" || rel.startsWith(".core/") || rel.contains("/.core/") ||
            base == ".rmlist" || base.startsWith(".wh.") || rel.endsWith(".log")
    }

    suspend fun listInstalled(): InstalledModulesResult {
        if (!RootShell.isRootAvailable()) return InstalledModulesResult.NoRoot

        val script = """
            if [ ! -d $modulesDir ]; then echo "===NODIR==="; exit 0; fi
            for d in $modulesDir/*/; do
              [ -d "${'$'}d" ] || continue
              id=$(basename "${'$'}d")
              echo "===MODULE==="
              echo "id=${'$'}id"
              [ -f "${'$'}d/disable" ] && echo "flag=disable"
              [ -f "${'$'}d/remove" ] && echo "flag=remove"
              echo "---PROP---"
              cat "${'$'}d/module.prop" 2>/dev/null
              echo "===END==="
            done
        """.trimIndent()

        val result = runCatching { RootShell.exec(script) }.getOrElse {
            return InstalledModulesResult.Error(it.message ?: "Gagal menjalankan root shell.")
        }
        if (result.stdout.contains("===NODIR===")) return InstalledModulesResult.Empty

        val modules = parseList(result.stdout)
        return if (modules.isEmpty()) InstalledModulesResult.Empty
        else InstalledModulesResult.Modules(modules.sortedBy { it.name.lowercase() })
    }

    private fun parseList(out: String): List<InstalledModule> {
        val modules = ArrayList<InstalledModule>()
        val blocks = out.split("===MODULE===").drop(1)
        for (block in blocks) {
            val body = block.substringBefore("===END===")
            val headerPart = body.substringBefore("---PROP---")
            val propPart = body.substringAfter("---PROP---", "")

            var id = ""
            var disabled = false
            var remove = false
            for (line in headerPart.lineSequence()) {
                val t = line.trim()
                when {
                    t.startsWith("id=") -> id = t.removePrefix("id=")
                    t == "flag=disable" -> disabled = true
                    t == "flag=remove" -> remove = true
                }
            }
            if (id.isBlank()) continue
            val info = ModulePropParser.parse(propPart)
            modules += InstalledModule(
                id = id,
                name = info.name.ifBlank { id },
                version = info.version,
                author = info.author,
                enabled = !disabled,
                pendingRemove = remove,
                path = "$modulesDir/$id",
            )
        }
        return modules
    }

    /**
     * Bangun [ScanContext] dari modul terpasang. Null bila id tidak valid atau
     * tidak bisa dibaca.
     */
    suspend fun buildScanContext(id: String): ScanContext? {
        if (!safeId.matches(id)) return null
        val dir = "$modulesDir/$id"

        val scriptForList = lifecycleScripts.joinToString(" ")
        val script = """
            DIR="$dir"
            echo "===PROP==="
            cat "${'$'}DIR/module.prop" 2>/dev/null
            echo "===SCRIPTS==="
            for s in $scriptForList; do
              if [ -f "${'$'}DIR/${'$'}s" ]; then
                echo "---SCRIPT:${'$'}s---"
                cat "${'$'}DIR/${'$'}s"
                echo "---ENDSCRIPT---"
              fi
            done
            echo "===FILES==="
            find "${'$'}DIR" -type f -exec sha256sum {} \; 2>/dev/null
            echo "===ENDALL==="
        """.trimIndent()

        val result = runCatching { RootShell.exec(script) }.getOrNull() ?: return null
        return parseScanContext(result.stdout, dir)
    }

    private fun parseScanContext(out: String, dir: String): ScanContext {
        val propBlock = out.substringAfter("===PROP===", "").substringBefore("===SCRIPTS===").trim()
        val scriptsBlock = out.substringAfter("===SCRIPTS===", "").substringBefore("===FILES===")
        val filesBlock = out.substringAfter("===FILES===", "").substringBefore("===ENDALL===")

        val hasProp = propBlock.isNotBlank()
        val moduleInfo = if (hasProp) ModulePropParser.parse(propBlock) else null

        val scripts = LinkedHashMap<String, String>()
        val scriptChunks = scriptsBlock.split("---SCRIPT:").drop(1)
        for (chunk in scriptChunks) {
            val name = chunk.substringBefore("---").trim()
            val content = chunk.substringAfter("---", "").substringBefore("---ENDSCRIPT---")
            if (name.isNotBlank()) scripts[name] = content.trim('\n')
        }

        val files = ArrayList<ScannedFile>()
        val systemBinaries = ArrayList<String>()
        val prefix = "$dir/"
        for (line in filesBlock.lineSequence()) {
            val t = line.trim()
            if (t.isEmpty()) continue
            // Format: "<hash>  <path>"
            val hash = t.substringBefore(' ').substringBefore('\t')
            val absPath = t.substringAfter("  ", t.substringAfter(' ')).trim()
            if (hash.length != 64 || absPath.isBlank()) continue
            val rel = absPath.removePrefix(prefix)
            // Abaikan file volatile/bookkeeping manager & magic mount agar tidak
            // memicu false-positive "modul berubah".
            if (isVolatilePath(rel)) continue
            files += ScannedFile(path = rel, size = 0L, sha256 = hash, isBinary = false)
            if (systemBinaryRegex.containsMatchIn(rel)) systemBinaries += rel
        }

        // Fingerprint kanonik = SHA-256 dari baris "relpath:filehash\n" (urut path).
        // HARUS identik dengan mg_fingerprint di apatch-module/scan.sh agar
        // daftar-abaikan cocok lintas app↔module.
        val fingerprint = HashUtil.sha256(
            files.sortedBy { it.path }
                .joinToString("") { "${it.path}:${it.sha256}\n" }
                .toByteArray(Charsets.UTF_8),
        )

        return ScanContext(
            moduleInfo = moduleInfo,
            inventory = ModuleInventory(files = files, scripts = scripts, systemBinaries = systemBinaries),
            zipSha256 = fingerprint,
            hasModuleProp = hasProp,
        )
    }
}
