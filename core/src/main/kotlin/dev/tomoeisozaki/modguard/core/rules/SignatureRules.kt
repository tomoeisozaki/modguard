package dev.tomoeisozaki.modguard.core.rules

import dev.tomoeisozaki.modguard.core.model.Finding
import dev.tomoeisozaki.modguard.core.model.Severity
import dev.tomoeisozaki.modguard.core.model.Signature

/**
 * Rule berbasis hash: menandai berkas / modul yang hash SHA-256-nya ada di
 * database antivirus lokal ([ScanContext.knownBadHashes]). Bekerja offline.
 */
object KnownMalwareHashRule : Rule {
    override val id = "KNOWN_MALWARE_HASH"
    override val title = "Cocok database malware"
    override val severity = Severity.HIGH
    override val defaultWeight = 80

    override fun evaluate(context: ScanContext, weight: Int): List<Finding> {
        if (context.knownBadHashes.isEmpty()) return emptyList()
        val findings = ArrayList<Finding>()

        if (context.zipSha256 in context.knownBadHashes) {
            findings += Finding(
                ruleId = id,
                title = title,
                severity = severity,
                weight = weight,
                explanation = "Hash modul cocok dengan entri di database antivirus lokal " +
                    "(dikenal jahat).",
            )
        }
        for (file in context.inventory.files) {
            if (file.sha256 in context.knownBadHashes) {
                findings += Finding(
                    ruleId = id,
                    title = title,
                    severity = severity,
                    weight = weight,
                    explanation = "Berkas ini cocok dengan entri database antivirus lokal " +
                        "(dikenal jahat).",
                    file = file.path,
                    snippet = file.sha256.take(16) + "…",
                )
            }
        }
        return findings
    }
}

/**
 * Rule dinamis dari sebuah [Signature] database lokal. Diterapkan ke isi script
 * modul. Regex tak valid diabaikan dengan aman (rule tidak menghasilkan apa pun).
 */
class SignatureRule(private val signature: Signature) : Rule {
    override val id = "SIG_${signature.id}"
    override val title = signature.title
    override val severity = signature.severity
    override val defaultWeight = signature.weight

    private val regex: Regex? =
        runCatching { Regex(signature.pattern, RegexOption.IGNORE_CASE) }.getOrNull()

    override fun evaluate(context: ScanContext, weight: Int): List<Finding> {
        val r = regex ?: return emptyList()
        return scanScriptLines(
            scripts = context.inventory.scripts,
            pattern = r,
            ruleId = id,
            title = title,
            severity = severity,
            weight = weight,
            explanation = signature.explanation,
        )
    }
}

/** Bangun daftar [SignatureRule] dari signature database. */
fun signatureRules(signatures: List<Signature>): List<Rule> =
    signatures.map(::SignatureRule)
