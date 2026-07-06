package dev.tomoeisozaki.modguard.scan

import dev.tomoeisozaki.modguard.core.model.AvDatabase
import dev.tomoeisozaki.modguard.core.rules.BUILTIN_RULES
import dev.tomoeisozaki.modguard.core.rules.RuleRegistry
import dev.tomoeisozaki.modguard.core.rules.signatureRules
import dev.tomoeisozaki.modguard.core.scanner.ModuleScanner
import dev.tomoeisozaki.modguard.data.ModGuardSettings

/** Membangun [ModuleScanner] dari pengaturan + database antivirus lokal. */
object ScannerFactory {
    fun build(settings: ModGuardSettings, db: AvDatabase): ModuleScanner {
        val registry = RuleRegistry(
            rules = BUILTIN_RULES + signatureRules(db.signatures),
            config = settings.ruleConfig,
        )
        return ModuleScanner(
            registry = registry,
            thresholds = settings.thresholds,
            knownBadHashes = db.badHashes,
        )
    }
}
