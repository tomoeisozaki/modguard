package dev.tomoeisozaki.modguard.monitor

import android.content.Context
import dev.tomoeisozaki.modguard.data.AvDatabaseStore
import dev.tomoeisozaki.modguard.data.SettingsStore
import dev.tomoeisozaki.modguard.root.InstalledModule
import dev.tomoeisozaki.modguard.root.InstalledModulesRepository
import dev.tomoeisozaki.modguard.root.InstalledModulesResult
import dev.tomoeisozaki.modguard.scan.ScannerFactory

/** Hasil pemeriksaan monitoring. */
sealed interface DiffResult {
    data object NoRoot : DiffResult
    data object NoBaseline : DiffResult
    data class Checked(val anomalies: List<ModuleAnomaly>) : DiffResult
}

/**
 * Baseline & diff modul terpasang. Event-driven: dipanggil saat app dibuka,
 * boot-completed, dan WorkManager periodik — bukan daemon polling.
 */
class MonitorRepository(context: Context) {

    private val appContext = context.applicationContext
    private val installedRepo = InstalledModulesRepository()
    private val baselineStore = BaselineStore(appContext)
    private val settingsStore = SettingsStore(appContext)
    private val avStore = AvDatabaseStore(appContext)

    fun baselineCount(): Int = baselineStore.count()
    fun hasBaseline(): Boolean = !baselineStore.isEmpty()

    /** Ambil snapshot semua modul terpasang sebagai baseline baru. Return jumlah, -1 jika tanpa root. */
    suspend fun captureBaseline(): Int {
        val modules = currentModules() ?: return -1
        val snapshots = modules.mapNotNull { buildSnapshot(it) }
        baselineStore.save(snapshots.associateBy { it.id })
        return snapshots.size
    }

    suspend fun runDiff(rescanSuspicious: Boolean = true): DiffResult {
        if (baselineStore.isEmpty()) return DiffResult.NoBaseline
        val modules = currentModules() ?: return DiffResult.NoRoot
        val baseline = baselineStore.load()

        val current = modules.mapNotNull { buildSnapshot(it) }.associateBy { it.id }
        val anomalies = computeAnomalies(baseline, current).toMutableList()

        if (rescanSuspicious) {
            val scanner = ScannerFactory.build(settingsStore.settings.value, avStore.db.value)
            for (i in anomalies.indices) {
                val a = anomalies[i]
                if (a.type == AnomalyType.REMOVED_MODULE) continue
                val ctx = installedRepo.buildScanContext(a.moduleId) ?: continue
                anomalies[i] = a.copy(rescanVerdict = scanner.scan(ctx).verdict)
            }
        }
        return DiffResult.Checked(anomalies)
    }

    private suspend fun currentModules(): List<InstalledModule>? =
        when (val r = installedRepo.listInstalled()) {
            is InstalledModulesResult.Modules -> r.modules
            InstalledModulesResult.Empty -> emptyList()
            else -> null
        }

    private suspend fun buildSnapshot(module: InstalledModule): ModuleSnapshot? {
        val ctx = installedRepo.buildScanContext(module.id) ?: return null
        return ModuleSnapshot(
            id = module.id,
            name = module.name,
            version = ctx.moduleInfo?.version ?: module.version,
            fingerprint = ctx.zipSha256,
            files = ctx.inventory.files.associate { it.path to it.sha256 },
        )
    }

    private fun computeAnomalies(
        baseline: Map<String, ModuleSnapshot>,
        current: Map<String, ModuleSnapshot>,
    ): List<ModuleAnomaly> {
        val anomalies = ArrayList<ModuleAnomaly>()
        for ((id, cur) in current) {
            val base = baseline[id]
            when {
                base == null -> anomalies += ModuleAnomaly(
                    id, cur.name, AnomalyType.NEW_MODULE, version = cur.version, fingerprint = cur.fingerprint,
                )
                base.fingerprint != cur.fingerprint -> {
                    val changed = changedFiles(base.files, cur.files)
                    val type = if (base.version != cur.version) {
                        AnomalyType.MODIFIED_WITH_VERSION_BUMP
                    } else {
                        AnomalyType.MODIFIED_WITHOUT_VERSION_BUMP
                    }
                    anomalies += ModuleAnomaly(
                        id, cur.name, type,
                        changedFiles = changed,
                        version = cur.version,
                        fingerprint = cur.fingerprint,
                        securityRelevant = changed.any { isSecurityRelevant(it) },
                    )
                }
            }
        }
        for ((id, base) in baseline) {
            if (id !in current) {
                anomalies += ModuleAnomaly(id, base.name, AnomalyType.REMOVED_MODULE)
            }
        }
        return anomalies
    }

    private val lifecycleScriptNames = setOf(
        "customize.sh", "post-fs-data.sh", "post-mount.sh",
        "service.sh", "boot-completed.sh", "uninstall.sh", "action.sh",
    )
    private val systemBinaryRegex = Regex("""(^|/)system/(bin|xbin|lib[^/]*)/[^/]+$""")

    /** Perubahan yang benar-benar relevan keamanan: skrip, module.prop, binary system. */
    private fun isSecurityRelevant(path: String): Boolean {
        val base = path.substringAfterLast('/')
        return base in lifecycleScriptNames || base == "module.prop" ||
            path.endsWith(".sh") || systemBinaryRegex.containsMatchIn(path)
    }

    private fun changedFiles(base: Map<String, String>, cur: Map<String, String>): List<String> {
        val changed = LinkedHashSet<String>()
        for ((path, hash) in cur) {
            if (base[path] != hash) changed += path
        }
        for (path in base.keys) {
            if (path !in cur) changed += path
        }
        return changed.toList()
    }
}
