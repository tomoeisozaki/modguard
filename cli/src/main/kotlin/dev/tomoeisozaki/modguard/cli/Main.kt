package dev.tomoeisozaki.modguard.cli

import dev.tomoeisozaki.modguard.core.model.AvDatabase
import dev.tomoeisozaki.modguard.core.model.ScanResult
import dev.tomoeisozaki.modguard.core.model.Verdict
import dev.tomoeisozaki.modguard.core.rules.BUILTIN_RULES
import dev.tomoeisozaki.modguard.core.rules.RuleRegistry
import dev.tomoeisozaki.modguard.core.rules.signatureRules
import dev.tomoeisozaki.modguard.core.scanner.ModuleScanner
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.system.exitProcess

/**
 * ModGuard CLI — memindai .zip modul root memakai engine :core yang sama dengan
 * app. Verdict identik. Cocok untuk Termux (`java -jar modguard-cli.jar ...`).
 *
 * Exit code: 0=CLEAN, 1=WARNING, 2=DANGER, 3=error.
 */
fun main(args: Array<String>) {
    val opts = parseArgs(args)
    if (opts.zipPath == null) {
        printUsage()
        exitProcess(3)
    }

    val file = File(opts.zipPath)
    if (!file.isFile) {
        System.err.println("Error: berkas tidak ditemukan: ${opts.zipPath}")
        exitProcess(3)
    }

    val scanner = buildScanner(opts.dbPath)
    val result = scanner.scan(file.readBytes())

    when (result) {
        is ScanResult.Error -> {
            if (opts.json) println("""{"error":${quote(result.message)}}""")
            else System.err.println("Error: ${result.message}")
            exitProcess(3)
        }

        is ScanResult.Success -> {
            if (opts.json) printJson(result) else printHuman(result)
            exitProcess(
                when (result.verdict) {
                    Verdict.CLEAN -> 0
                    Verdict.WARNING -> 1
                    Verdict.DANGER -> 2
                },
            )
        }
    }
}

private class Options(
    var zipPath: String? = null,
    var dbPath: String? = null,
    var json: Boolean = false,
)

private fun parseArgs(args: Array<String>): Options {
    val opts = Options()
    var i = 0
    while (i < args.size) {
        when (val a = args[i]) {
            "--json" -> opts.json = true
            "--db" -> opts.dbPath = args.getOrNull(++i)
            "-h", "--help" -> { printUsage(); exitProcess(0) }
            else -> if (!a.startsWith("-")) opts.zipPath = a
        }
        i++
    }
    return opts
}

private fun buildScanner(dbPath: String?): ModuleScanner {
    val db = dbPath?.let { loadDatabase(it) } ?: AvDatabase()
    val registry = RuleRegistry(rules = BUILTIN_RULES + signatureRules(db.signatures))
    return ModuleScanner(registry = registry, knownBadHashes = db.badHashes)
}

/** Muat database antivirus: JSON [AvDatabase] atau daftar SHA-256 per baris. */
private fun loadDatabase(path: String): AvDatabase {
    val text = runCatching { File(path).readText() }.getOrElse {
        System.err.println("Peringatan: gagal baca database: ${it.message}")
        return AvDatabase()
    }
    val json = Json { ignoreUnknownKeys = true }
    if (text.trimStart().startsWith("{")) {
        runCatching { json.decodeFromString<AvDatabase>(text) }.getOrNull()?.let { return it }
    }
    val hex = Regex("^[a-fA-F0-9]{64}$")
    val hashes = text.lineSequence()
        .map { it.trim().substringBefore('#').trim().lowercase() }
        .filter { it.matches(hex) }
        .toSet()
    return AvDatabase(badHashes = hashes)
}

private fun printHuman(r: ScanResult.Success) {
    val badge = when (r.verdict) {
        Verdict.CLEAN -> "[ AMAN ]"
        Verdict.WARNING -> "[ PERHATIAN ]"
        Verdict.DANGER -> "[ BERBAHAYA ]"
    }
    println("ModGuard — ${r.module.name.ifBlank { "(tanpa nama)" }}")
    println("  id=${r.module.id.ifBlank { "?" }}  versi=${r.module.version.ifBlank { "?" }}  author=${r.module.author ?: "?"}")
    println("  file=${r.inventory.fileCount}  sha256=${r.zipSha256.take(16)}…")
    println()
    println("$badge  skor risiko: ${r.score}/100")
    if (r.findings.isEmpty()) {
        println("  Tidak ada temuan.")
    } else {
        println("  Temuan (${r.findings.size}):")
        for (f in r.findings) {
            val loc = f.file?.let { it + (f.line?.let { l -> ":$l" } ?: "") } ?: "-"
            val w = if (f.weight >= 0) "+${f.weight}" else "${f.weight}"
            println("   • [${f.severity}] $w  ${f.title}  ($loc)")
            println("       ${f.explanation}")
        }
    }
}

private fun printJson(r: ScanResult.Success) {
    val findings = r.findings.joinToString(",") { f ->
        """{"rule":${quote(f.ruleId)},"severity":"${f.severity}","weight":${f.weight},""" +
            """"file":${quote(f.file ?: "")},"line":${f.line ?: 0},"title":${quote(f.title)}}"""
    }
    println(
        """{"verdict":"${r.verdict}","score":${r.score},"id":${quote(r.module.id)},""" +
            """"name":${quote(r.module.name)},"sha256":${quote(r.zipSha256)},"findings":[$findings]}""",
    )
}

private fun quote(s: String): String =
    "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""

private fun printUsage() {
    println(
        """
        ModGuard CLI — pemindai keamanan modul root

        Penggunaan:
          java -jar modguard-cli.jar <modul.zip> [--db <file>] [--json]

        Opsi:
          --db <file>   Database antivirus (JSON AvDatabase atau daftar SHA-256 per baris)
          --json        Output JSON (untuk skrip)
          -h, --help    Bantuan

        Exit code: 0=AMAN  1=PERHATIAN  2=BERBAHAYA  3=error
        """.trimIndent(),
    )
}
