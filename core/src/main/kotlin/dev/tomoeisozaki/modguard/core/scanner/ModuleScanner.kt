package dev.tomoeisozaki.modguard.core.scanner

import dev.tomoeisozaki.modguard.core.model.Finding
import dev.tomoeisozaki.modguard.core.model.ModuleInfo
import dev.tomoeisozaki.modguard.core.model.ScanResult
import dev.tomoeisozaki.modguard.core.model.Thresholds
import dev.tomoeisozaki.modguard.core.model.Verdict
import dev.tomoeisozaki.modguard.core.rules.RuleRegistry
import dev.tomoeisozaki.modguard.core.rules.ScanContext
import dev.tomoeisozaki.modguard.core.rules.ScoreCalculator
import java.io.InputStream

/**
 * Facade utama scan statis: baca zip (Fase 1) → jalankan rule engine (Fase 2) →
 * hitung skor & verdict. Tidak pernah melempar untuk zip rusak — dikembalikan
 * sebagai [ScanResult.Error].
 */
class ModuleScanner(
    private val registry: RuleRegistry = RuleRegistry(),
    private val thresholds: Thresholds = Thresholds(),
    private val knownGoodHashes: Set<String> = emptySet(),
    private val knownBadHashes: Set<String> = emptySet(),
) {

    fun scan(bytes: ByteArray): ScanResult {
        val artifacts = try {
            ZipModuleReader.read(bytes)
        } catch (e: InvalidModuleException) {
            return ScanResult.error(e.message ?: "Modul tidak valid.", e)
        }

        val context = ScanContext(
            moduleInfo = artifacts.moduleInfo,
            inventory = artifacts.inventory,
            zipSha256 = artifacts.zipSha256,
            hasModuleProp = artifacts.hasModuleProp,
        )
        return scan(context)
    }

    fun scan(input: InputStream): ScanResult = scan(input.readBytes())

    /**
     * Scan dari [ScanContext] yang sudah dibangun di luar (mis. modul terpasang
     * yang dibaca lewat root shell, bukan dari zip). Selalu [ScanResult.Success].
     */
    fun scan(context: ScanContext): ScanResult.Success {
        val effective = context.copy(
            knownGoodHashes = context.knownGoodHashes + knownGoodHashes,
            knownBadHashes = context.knownBadHashes + knownBadHashes,
        )

        val baseFindings = registry.evaluate(effective)
        // De-obfuscation statis: decode payload tersembunyi (tanpa eksekusi) lalu
        // scan ulang isinya untuk memastikan benar-benar berbahaya atau tidak.
        val decoded = PayloadDecoder.decode(effective.inventory.scripts)
        val decodedFindings = DecodedPayloadAnalyzer.analyze(decoded, registry)

        val findings = (baseFindings + decodedFindings)
            .sortedWith(compareByDescending<Finding> { it.weight }.thenBy { it.file ?: "" })
        val score = ScoreCalculator.score(findings)
        val verdict = Verdict.fromScore(score, thresholds)

        return ScanResult.Success(
            module = effective.moduleInfo ?: ModuleInfo.UNKNOWN,
            findings = findings,
            score = score,
            verdict = verdict,
            zipSha256 = effective.zipSha256,
            inventory = effective.inventory,
        )
    }
}
