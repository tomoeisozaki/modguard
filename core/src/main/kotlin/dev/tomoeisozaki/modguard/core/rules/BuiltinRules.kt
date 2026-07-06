package dev.tomoeisozaki.modguard.core.rules

import dev.tomoeisozaki.modguard.core.model.Finding
import dev.tomoeisozaki.modguard.core.model.Severity

/**
 * Kumpulan rule bawaan (rule-based, tanpa ML — sesuai scope MVP).
 * Setiap rule dapat di-enable/disable & bobotnya dioverride lewat [RuleRegistry].
 */

/** Unduh dari URL eksternal saat boot (curl/wget). */
object NetFetchOnBootRule : Rule {
    override val id = "NET_FETCH_ON_BOOT"
    override val title = "Unduh dari internet saat boot"
    override val severity = Severity.HIGH
    override val defaultWeight = 40
    private val pattern = Regex("""\b(curl|wget)\b|busybox\s+wget""", RegexOption.IGNORE_CASE)

    override fun evaluate(context: ScanContext, weight: Int) = scanScriptLines(
        scripts = context.bootScripts,
        pattern = pattern,
        ruleId = id,
        title = title,
        severity = severity,
        weight = weight,
        explanation = "Script boot mengunduh berkas dari internet. Modul yang mengambil " +
            "kode dari luar saat boot bisa menjalankan apa saja tanpa terlihat di zip.",
    )
}

/**
 * Payload ter-obfuscate (base64) yang di-decode/`eval` saat runtime.
 *
 * Bobot sengaja RENDAH: keberadaan base64 saja sering false-positive (banyak
 * modul sah memakainya untuk data). Verdict DANGER lebih diandalkan pada database
 * hash antivirus / VirusTotal, dan pada ISI payload yang sudah di-decode (rule
 * `*_DECODED`) atau payload yang tak bisa di-decode/terenkripsi.
 */
object ObfuscatedPayloadRule : Rule {
    override val id = "OBFUSCATED_PAYLOAD"
    override val title = "Ada payload ter-encode (base64/eval)"
    override val severity = Severity.LOW
    override val defaultWeight = 15
    private val pattern = Regex("""base64\s+-{1,2}[dD]\b|--decode\b|\beval\b""")

    override fun evaluate(context: ScanContext, weight: Int) = scanScriptLines(
        scripts = context.inventory.scripts,
        pattern = pattern,
        ruleId = id,
        title = title,
        severity = severity,
        weight = weight,
        explanation = "Ada kode yang di-decode (base64) atau di-`eval` saat berjalan. Ini sinyal " +
            "lemah — ModGuard mencoba men-decode isinya untuk memastikan berbahaya atau tidak.",
    )
}

/** Menambah binary/berkas baru ke system/bin, system/xbin, system/lib*. */
object NewSystemBinaryRule : Rule {
    override val id = "NEW_SYSTEM_BINARY"
    override val title = "Binary baru di partisi system"
    override val severity = Severity.MEDIUM
    override val defaultWeight = 25

    override fun evaluate(context: ScanContext, weight: Int): List<Finding> =
        context.inventory.systemBinaries.map { path ->
            Finding(
                ruleId = id,
                title = title,
                severity = severity,
                weight = weight,
                explanation = "Modul menaruh berkas eksekusi baru di partisi system. " +
                    "Perhatikan asalnya — binary tak dikenal bisa berperilaku apa saja dengan hak root.",
                file = path,
                snippet = path,
            )
        }
}

/** Akses ke path sensitif (data app lain, keystore, dir tool root lain). */
object SensitivePathAccessRule : Rule {
    override val id = "SENSITIVE_PATH_ACCESS"
    override val title = "Akses path sensitif"
    override val severity = Severity.HIGH
    override val defaultWeight = 30
    private val pattern = Regex(
        """/data/data/|/data/misc/keystore|\bkeystore\b|/data/adb/(magisk|ksu|ksud)\b""",
        RegexOption.IGNORE_CASE,
    )

    override fun evaluate(context: ScanContext, weight: Int) = scanScriptLines(
        scripts = context.inventory.scripts,
        pattern = pattern,
        ruleId = id,
        title = title,
        severity = severity,
        weight = weight,
        explanation = "Script mengakses lokasi sensitif (data aplikasi lain, keystore, atau " +
            "direktori tool root lain). Modul normal jarang perlu menyentuh area ini.",
    )
}

/** module.prop tidak lengkap / tidak ada. */
object PropIncompleteRule : Rule {
    override val id = "PROP_INCOMPLETE"
    override val title = "Metadata module.prop tidak lengkap"
    override val severity = Severity.LOW
    override val defaultWeight = 10

    override fun evaluate(context: ScanContext, weight: Int): List<Finding> {
        if (!context.hasModuleProp) {
            return listOf(
                Finding(
                    ruleId = id,
                    title = "module.prop tidak ditemukan",
                    severity = severity,
                    weight = weight,
                    explanation = "Zip tidak memiliki `module.prop`. Ini bukan modul yang valid " +
                        "atau sengaja disembunyikan identitasnya.",
                    file = "module.prop",
                ),
            )
        }
        val info = context.moduleInfo
        if (info != null && info.hasMissingMetadata) {
            return listOf(
                Finding(
                    ruleId = id,
                    title = title,
                    severity = severity,
                    weight = weight,
                    explanation = "Field penting di `module.prop` (mis. author/description) kosong. " +
                        "Modul dari sumber tepercaya biasanya mengisinya lengkap.",
                    file = "module.prop",
                ),
            )
        }
        return emptyList()
    }
}

/** Perintah shell berisiko (chmod 777, dd ke partisi, remount rw /system). */
object SuspiciousShellRule : Rule {
    override val id = "SUSPICIOUS_SHELL"
    override val title = "Perintah shell berisiko"
    override val severity = Severity.MEDIUM
    override val defaultWeight = 20
    private val pattern = Regex(
        """chmod\s+777|\bdd\s+if=|mount\s+-o\s+remount[^\n]*\brw\b|remount,rw""",
        RegexOption.IGNORE_CASE,
    )

    override fun evaluate(context: ScanContext, weight: Int) = scanScriptLines(
        scripts = context.inventory.scripts,
        pattern = pattern,
        ruleId = id,
        title = title,
        severity = severity,
        weight = weight,
        explanation = "Perintah shell yang bisa melemahkan keamanan (izin 777, tulis langsung " +
            "ke partisi, atau remount system read-write).",
    )
}

/** Install APK dari luar (pm install / unduh apk lalu pasang). */
object ExternalApkInstallRule : Rule {
    override val id = "EXTERNAL_APK_INSTALL"
    override val title = "Memasang APK dari luar"
    override val severity = Severity.HIGH
    override val defaultWeight = 45
    private val pattern = Regex(
        """pm\s+install|(curl|wget)[^\n]*\.apk\b""",
        RegexOption.IGNORE_CASE,
    )

    override fun evaluate(context: ScanContext, weight: Int) = scanScriptLines(
        scripts = context.inventory.scripts,
        pattern = pattern,
        ruleId = id,
        title = title,
        severity = severity,
        weight = weight,
        explanation = "Modul memasang aplikasi (APK) secara diam-diam. Ini jalur umum " +
            "penyebaran adware/malware tanpa sepengetahuan pengguna.",
    )
}

/** Persistence di luar lifecycle modul (cron / init.d). */
object CronPersistenceRule : Rule {
    override val id = "CRON_PERSISTENCE"
    override val title = "Persistence di luar lifecycle modul"
    override val severity = Severity.MEDIUM
    override val defaultWeight = 25
    private val pattern = Regex(
        """crontab|\bcrond\b|/etc/init\.d|(^|/)init\.d/""",
        RegexOption.IGNORE_CASE,
    )

    override fun evaluate(context: ScanContext, weight: Int) = scanScriptLines(
        scripts = context.inventory.scripts,
        pattern = pattern,
        ruleId = id,
        title = title,
        severity = severity,
        weight = weight,
        explanation = "Modul memasang cron/init.d untuk berjalan terus di luar mekanisme " +
            "lifecycle resmi. Bisa dipakai mempertahankan kode berbahaya.",
    )
}

/** Hash cocok dengan allowlist bersih (pengurang skor). */
object KnownGoodRule : Rule {
    override val id = "KNOWN_GOOD"
    override val title = "Dikenal bersih"
    override val severity = Severity.INFO
    override val defaultWeight = -30

    override fun evaluate(context: ScanContext, weight: Int): List<Finding> {
        if (context.zipSha256 in context.knownGoodHashes) {
            return listOf(
                Finding(
                    ruleId = id,
                    title = title,
                    severity = severity,
                    weight = weight,
                    explanation = "Hash modul cocok dengan daftar yang dikenal bersih " +
                        "(allowlist lokal atau hasil VirusTotal).",
                ),
            )
        }
        return emptyList()
    }
}

/** Semua rule bawaan, urutan default. */
val BUILTIN_RULES: List<Rule> = listOf(
    KnownMalwareHashRule,
    VtReputationRule,
    NetFetchOnBootRule,
    ObfuscatedPayloadRule,
    NewSystemBinaryRule,
    SensitivePathAccessRule,
    PropIncompleteRule,
    SuspiciousShellRule,
    ExternalApkInstallRule,
    CronPersistenceRule,
    KnownGoodRule,
)
