package dev.tomoeisozaki.modguard.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.tomoeisozaki.modguard.core.model.AvDatabase
import dev.tomoeisozaki.modguard.core.model.ScanResult
import dev.tomoeisozaki.modguard.core.model.Verdict
import dev.tomoeisozaki.modguard.data.IgnoreStore
import dev.tomoeisozaki.modguard.data.IgnoredModule
import dev.tomoeisozaki.modguard.core.rules.ScanContext
import dev.tomoeisozaki.modguard.core.scanner.InvalidModuleException
import dev.tomoeisozaki.modguard.core.scanner.ModuleScanner
import dev.tomoeisozaki.modguard.core.scanner.ZipModuleReader
import dev.tomoeisozaki.modguard.core.vt.VtResult
import dev.tomoeisozaki.modguard.vt.VtRepository
import dev.tomoeisozaki.modguard.data.AvDatabaseStore
import dev.tomoeisozaki.modguard.data.AvUpdateResult
import dev.tomoeisozaki.modguard.data.ModGuardSettings
import dev.tomoeisozaki.modguard.data.SecureKeyStore
import dev.tomoeisozaki.modguard.data.SettingsStore
import dev.tomoeisozaki.modguard.diag.CrashLogger
import dev.tomoeisozaki.modguard.monitor.DiffResult
import dev.tomoeisozaki.modguard.monitor.MonitorRepository
import dev.tomoeisozaki.modguard.monitor.MonitorScheduler
import dev.tomoeisozaki.modguard.monitor.NotificationHelper
import dev.tomoeisozaki.modguard.root.InstallResult
import dev.tomoeisozaki.modguard.root.InstalledModule
import dev.tomoeisozaki.modguard.root.InstalledModulesRepository
import dev.tomoeisozaki.modguard.root.InstalledModulesResult
import dev.tomoeisozaki.modguard.root.ModuleBridge
import dev.tomoeisozaki.modguard.root.ModuleInstaller
import dev.tomoeisozaki.modguard.root.ModuleStatus
import dev.tomoeisozaki.modguard.root.ModuleSyncResult
import dev.tomoeisozaki.modguard.scan.ScannerFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Asal modul yang discan — menentukan apakah gate install ditampilkan. */
enum class ScanSource { PREINSTALL, INSTALLED }

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data object Scanning : ScanUiState
    data class Ready(
        val fileName: String,
        val source: ScanSource,
        val result: ScanResult.Success,
        /** Uri zip untuk install; null bila modul sudah terpasang. */
        val installUri: Uri?,
    ) : ScanUiState
    data class Failed(val fileName: String, val message: String) : ScanUiState
}

sealed interface InstalledUiState {
    data object Loading : InstalledUiState
    data object NoRoot : InstalledUiState
    data object Empty : InstalledUiState
    data class Error(val message: String) : InstalledUiState
    data class Loaded(val modules: List<InstalledModule>) : InstalledUiState
}

sealed interface InstallUiState {
    data object Idle : InstallUiState
    data object InProgress : InstallUiState
    data class Done(val result: InstallResult) : InstallUiState
}

sealed interface AvUpdateUiState {
    data object Idle : AvUpdateUiState
    data object Updating : AvUpdateUiState
    data class Done(val result: AvUpdateResult) : AvUpdateUiState
}

sealed interface MonitorUiState {
    data object Idle : MonitorUiState
    data object Working : MonitorUiState
    data class Result(val diff: DiffResult) : MonitorUiState
}

/** Modul yang terdeteksi berisiko (untuk menu Peringatan). */
data class ThreatModule(
    val id: String,
    val name: String,
    val verdict: Verdict,
    val score: Int,
    val version: String,
    val fingerprint: String,
)

sealed interface ThreatsUiState {
    data object Idle : ThreatsUiState
    data object Scanning : ThreatsUiState
    data class Loaded(val threats: List<ThreatModule>) : ThreatsUiState
}

/** Ringkasan keamanan root perangkat untuk beranda. */
data class DeviceSecurity(
    val score: Int,
    val total: Int,
    val dangerous: Int,
    val warning: Int,
    val ignored: Int,
)

sealed interface DeviceSecurityUiState {
    data object Idle : DeviceSecurityUiState
    data object Assessing : DeviceSecurityUiState
    data object NoRoot : DeviceSecurityUiState
    data class Loaded(val security: DeviceSecurity) : DeviceSecurityUiState
}

sealed interface ModuleStatusUiState {
    data object Idle : ModuleStatusUiState
    data object Loading : ModuleStatusUiState
    data class Loaded(val status: ModuleStatus) : ModuleStatusUiState
}

sealed interface VtKeySyncUiState {
    data object Idle : VtKeySyncUiState
    data object Syncing : VtKeySyncUiState
    data class Done(val result: ModuleSyncResult) : VtKeySyncUiState
}

sealed interface VtUiState {
    /** VT tidak dipakai (dinonaktifkan atau tanpa API key). */
    data object Disabled : VtUiState
    data object Checking : VtUiState
    data object Uploading : VtUiState
    data class Result(val result: VtResult, val canUpload: Boolean) : VtUiState
}

class ModGuardViewModel(app: Application) : AndroidViewModel(app) {

    private val settingsStore = SettingsStore(app)
    private val secureKeyStore = SecureKeyStore(app)
    private val installer = ModuleInstaller(app)
    private val installedRepo = InstalledModulesRepository()
    private val avStore = AvDatabaseStore(app)
    private val monitorRepo = MonitorRepository(app)
    private val vtRepo = VtRepository(app)
    private val ignoreStore = IgnoreStore(app)

    val settings: StateFlow<ModGuardSettings> = settingsStore.settings
    val avDatabase: StateFlow<AvDatabase> = avStore.db
    val ignoredModules: StateFlow<List<IgnoredModule>> = ignoreStore.entries

    private val _threats = MutableStateFlow<ThreatsUiState>(ThreatsUiState.Idle)
    val threats: StateFlow<ThreatsUiState> = _threats.asStateFlow()

    private val _deviceSecurity = MutableStateFlow<DeviceSecurityUiState>(DeviceSecurityUiState.Idle)
    val deviceSecurity: StateFlow<DeviceSecurityUiState> = _deviceSecurity.asStateFlow()

    private val _scan = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scan: StateFlow<ScanUiState> = _scan.asStateFlow()

    private val _install = MutableStateFlow<InstallUiState>(InstallUiState.Idle)
    val install: StateFlow<InstallUiState> = _install.asStateFlow()

    private val _installed = MutableStateFlow<InstalledUiState>(InstalledUiState.Loading)
    val installed: StateFlow<InstalledUiState> = _installed.asStateFlow()

    private val _avUpdate = MutableStateFlow<AvUpdateUiState>(AvUpdateUiState.Idle)
    val avUpdate: StateFlow<AvUpdateUiState> = _avUpdate.asStateFlow()

    private val _monitor = MutableStateFlow<MonitorUiState>(MonitorUiState.Idle)
    val monitor: StateFlow<MonitorUiState> = _monitor.asStateFlow()

    private val _vt = MutableStateFlow<VtUiState>(VtUiState.Disabled)
    val vt: StateFlow<VtUiState> = _vt.asStateFlow()

    private val _vtKeySync = MutableStateFlow<VtKeySyncUiState>(VtKeySyncUiState.Idle)
    val vtKeySync: StateFlow<VtKeySyncUiState> = _vtKeySync.asStateFlow()

    private val _moduleStatus = MutableStateFlow<ModuleStatusUiState>(ModuleStatusUiState.Idle)
    val moduleStatus: StateFlow<ModuleStatusUiState> = _moduleStatus.asStateFlow()

    private val _crashLog = MutableStateFlow("")
    val crashLog: StateFlow<String> = _crashLog.asStateFlow()

    fun loadCrashLog() { _crashLog.value = CrashLogger.read(getApplication()) }
    fun clearCrashLog() { CrashLogger.clear(getApplication()); _crashLog.value = "" }

    // Disimpan untuk kemungkinan upload manual ke VT.
    private var pendingBytes: ByteArray? = null
    private var pendingSha: String = ""
    private var pendingName: String = ""

    /** Dipanggil sekali saat app dibuka: cek anomali bila monitoring aktif. */
    fun onAppStart() {
        if (settings.value.realtimeMonitoring && monitorRepo.hasBaseline()) {
            runMonitorCheck(silent = true)
        }
    }

    fun scanUri(uri: Uri) {
        _install.value = InstallUiState.Idle
        _vt.value = VtUiState.Disabled
        _scan.value = ScanUiState.Scanning
        pendingBytes = null
        viewModelScope.launch {
            val fileName = queryDisplayName(uri)
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            if (bytes == null) {
                _scan.value = ScanUiState.Failed(fileName, "Tidak bisa membaca berkas yang dipilih.")
                return@launch
            }

            // Bangun context dari zip; zip rusak → gagal.
            val artifacts = withContext(Dispatchers.Default) {
                runCatching { ZipModuleReader.read(bytes) }
            }.getOrElse {
                val msg = (it as? InvalidModuleException)?.message ?: "Modul tidak valid."
                _scan.value = ScanUiState.Failed(fileName, msg)
                return@launch
            }

            var context = ScanContext(
                moduleInfo = artifacts.moduleInfo,
                inventory = artifacts.inventory,
                zipSha256 = artifacts.zipSha256,
                hasModuleProp = artifacts.hasModuleProp,
            )
            // Scan lokal dulu (cepat, offline).
            var success = withContext(Dispatchers.Default) { buildScanner().scan(context) }
            _scan.value = ScanUiState.Ready(fileName, ScanSource.PREINSTALL, success, uri)

            // Enrichment VirusTotal (hash-first) bila diaktifkan.
            if (settings.value.vtEnabled && vtRepo.hasApiKey()) {
                pendingBytes = bytes
                pendingSha = artifacts.zipSha256
                pendingName = fileName
                _vt.value = VtUiState.Checking
                val vtResult = vtRepo.lookup(artifacts.zipSha256)
                _vt.value = VtUiState.Result(vtResult, canUpload = vtResult is VtResult.NotFound)
                if (vtResult is VtResult.Found) {
                    context = context.copy(vtStats = vtResult.stats)
                    success = withContext(Dispatchers.Default) { buildScanner().scan(context) }
                    _scan.value = ScanUiState.Ready(fileName, ScanSource.PREINSTALL, success, uri)
                }
            }
        }
    }

    fun uploadToVirusTotal() {
        val bytes = pendingBytes ?: return
        _vt.value = VtUiState.Uploading
        viewModelScope.launch {
            val result = vtRepo.upload(bytes, pendingName, pendingSha)
            _vt.value = VtUiState.Result(result, canUpload = false)
            if (result is VtResult.Found) {
                val current = _scan.value
                if (current is ScanUiState.Ready && current.source == ScanSource.PREINSTALL) {
                    val context = ScanContext(
                        moduleInfo = current.result.module,
                        inventory = current.result.inventory,
                        zipSha256 = current.result.zipSha256,
                        hasModuleProp = true,
                        vtStats = result.stats,
                    )
                    val rescored = withContext(Dispatchers.Default) { buildScanner().scan(context) }
                    _scan.value = current.copy(result = rescored)
                }
            }
        }
    }

    fun loadInstalledModules() {
        _installed.value = InstalledUiState.Loading
        viewModelScope.launch {
            _installed.value = when (val r = installedRepo.listInstalled()) {
                is InstalledModulesResult.Modules -> InstalledUiState.Loaded(r.modules)
                InstalledModulesResult.NoRoot -> InstalledUiState.NoRoot
                InstalledModulesResult.Empty -> InstalledUiState.Empty
                is InstalledModulesResult.Error -> InstalledUiState.Error(r.message)
            }
        }
    }

    fun scanInstalled(module: InstalledModule) {
        _install.value = InstallUiState.Idle
        _vt.value = VtUiState.Disabled
        _scan.value = ScanUiState.Scanning
        viewModelScope.launch {
            val context = installedRepo.buildScanContext(module.id)
            if (context == null) {
                _scan.value = ScanUiState.Failed(module.name, "Tidak bisa membaca modul terpasang (butuh root).")
                return@launch
            }
            val result = withContext(Dispatchers.Default) { buildScanner().scan(context) }
            _scan.value = ScanUiState.Ready(module.name, ScanSource.INSTALLED, result, installUri = null)
        }
    }

    fun resetScan() {
        _scan.value = ScanUiState.Idle
        _install.value = InstallUiState.Idle
        _vt.value = VtUiState.Disabled
        pendingBytes = null
    }

    fun install(uri: Uri) {
        _install.value = InstallUiState.InProgress
        viewModelScope.launch {
            val result = installer.install(uri)
            _install.value = InstallUiState.Done(result)
        }
    }

    fun updateSettings(transform: (ModGuardSettings) -> ModGuardSettings) =
        settingsStore.update(transform)

    var virusTotalApiKey: String?
        get() = secureKeyStore.virusTotalApiKey
        set(value) {
            secureKeyStore.virusTotalApiKey = value
        }

    // --- Status APatch module / service watcher ---

    fun loadModuleStatus() {
        _moduleStatus.value = ModuleStatusUiState.Loading
        viewModelScope.launch {
            _moduleStatus.value = ModuleStatusUiState.Loaded(ModuleBridge.getStatus())
        }
    }

    fun restartWatcher() {
        _moduleStatus.value = ModuleStatusUiState.Loading
        viewModelScope.launch {
            ModuleBridge.restartWatcher()
            _moduleStatus.value = ModuleStatusUiState.Loaded(ModuleBridge.getStatus())
        }
    }

    /** Simpan API key di app (terenkripsi) sekaligus sinkron ke APatch module via root. */
    fun saveVtApiKey(key: String?) {
        val normalized = key?.trim()?.ifBlank { null }
        secureKeyStore.virusTotalApiKey = normalized
        _vtKeySync.value = VtKeySyncUiState.Syncing
        viewModelScope.launch {
            val result = ModuleBridge.syncVtApiKey(normalized)
            _vtKeySync.value = VtKeySyncUiState.Done(result)
        }
    }

    // --- Database antivirus ---

    fun updateAvDatabaseNow() {
        _avUpdate.value = AvUpdateUiState.Updating
        viewModelScope.launch {
            val result = avStore.updateFromUrl(settings.value.avUpdateUrl)
            _avUpdate.value = AvUpdateUiState.Done(result)
        }
    }

    fun resetAvDatabase() {
        avStore.resetToSeed()
        _avUpdate.value = AvUpdateUiState.Idle
    }

    // --- Monitoring (baseline & diff) ---

    fun setMonitoring(enabled: Boolean) {
        updateSettings { it.copy(realtimeMonitoring = enabled) }
        val app = getApplication<Application>()
        if (enabled) {
            NotificationHelper.ensureChannel(app)
            MonitorScheduler.schedule(app, settings.value.monitorIntervalHours)
            if (!monitorRepo.hasBaseline()) captureBaseline()
        } else {
            MonitorScheduler.cancel(app)
        }
    }

    fun rescheduleMonitoring() {
        if (settings.value.realtimeMonitoring) {
            MonitorScheduler.schedule(getApplication(), settings.value.monitorIntervalHours)
        }
    }

    fun captureBaseline() {
        _monitor.value = MonitorUiState.Working
        viewModelScope.launch {
            monitorRepo.captureBaseline()
            _monitor.value = MonitorUiState.Idle
        }
    }

    fun runMonitorCheck(silent: Boolean = false) {
        if (!silent) _monitor.value = MonitorUiState.Working
        viewModelScope.launch {
            val diff = monitorRepo.runDiff(rescanSuspicious = true)
            _monitor.value = MonitorUiState.Result(diff)
            if (diff is DiffResult.Checked) {
                val suspicious = diff.anomalies.filter {
                    it.isSuspicious && !ignoreStore.isIgnored(it.moduleId, it.version)
                }
                if (suspicious.isNotEmpty()) {
                    NotificationHelper.notifyAnomalies(getApplication(), suspicious)
                }
            }
        }
    }

    fun hasBaseline(): Boolean = monitorRepo.hasBaseline()
    fun baselineCount(): Int = monitorRepo.baselineCount()

    // --- Abaikan peringatan / daftar ancaman ---

    /** True bila modul yang sedang ditampilkan sudah diabaikan. */
    fun isCurrentModuleIgnored(): Boolean {
        val s = _scan.value as? ScanUiState.Ready ?: return false
        return ignoreStore.isIgnored(s.result.module.id.ifBlank { s.fileName }, s.result.module.version)
    }

    /** Tandai modul hasil scan saat ini sebagai aman (abaikan peringatan). */
    fun ignoreCurrentModule() {
        val s = _scan.value as? ScanUiState.Ready ?: return
        val r = s.result
        ignoreStore.add(
            IgnoredModule(
                id = r.module.id.ifBlank { s.fileName },
                version = r.module.version,
                fingerprint = r.zipSha256,
                name = r.module.name.ifBlank { s.fileName },
                verdict = r.verdict.name,
                score = r.score,
                ignoredAt = System.currentTimeMillis(),
            ),
        )
        syncIgnoreToModule()
    }

    fun unignore(entry: IgnoredModule) {
        ignoreStore.remove(entry.id, entry.version)
        syncIgnoreToModule()
        // Perbarui daftar ancaman bila sedang ditampilkan.
        val cur = _threats.value
        if (cur is ThreatsUiState.Loaded) scanThreats()
    }

    fun ignoreThreat(t: ThreatModule) {
        ignoreStore.add(
            IgnoredModule(
                id = t.id, version = t.version, fingerprint = t.fingerprint,
                name = t.name, verdict = t.verdict.name, score = t.score,
                ignoredAt = System.currentTimeMillis(),
            ),
        )
        syncIgnoreToModule()
        val cur = _threats.value
        if (cur is ThreatsUiState.Loaded) {
            _threats.value = ThreatsUiState.Loaded(cur.threats.filterNot { it.id == t.id })
        }
    }

    private fun syncIgnoreToModule() {
        viewModelScope.launch { ModuleBridge.syncIgnoreList(ignoreStore.asModuleLines()) }
    }

    fun scanThreats() = assessDevice()

    /**
     * Pindai semua modul terpasang SEKALI: hitung skor keamanan perangkat dan
     * kumpulkan modul berisiko yang belum diabaikan.
     */
    fun assessDevice() {
        _deviceSecurity.value = DeviceSecurityUiState.Assessing
        _threats.value = ThreatsUiState.Scanning
        viewModelScope.launch {
            val modules = when (val r = installedRepo.listInstalled()) {
                is InstalledModulesResult.Modules -> r.modules
                InstalledModulesResult.Empty -> emptyList()
                else -> null
            }
            if (modules == null) {
                _deviceSecurity.value = DeviceSecurityUiState.NoRoot
                _threats.value = ThreatsUiState.Loaded(emptyList())
                return@launch
            }
            val scanner = buildScanner()
            val found = ArrayList<ThreatModule>()
            var dangerous = 0
            var warning = 0
            var ignoredCount = 0
            for (m in modules) {
                val ctx = installedRepo.buildScanContext(m.id) ?: continue
                val version = ctx.moduleInfo?.version.orEmpty()
                val res = withContext(Dispatchers.Default) { scanner.scan(ctx) }
                when {
                    ignoreStore.isIgnored(m.id, version) -> ignoredCount++
                    res.verdict == Verdict.DANGER -> {
                        dangerous++
                        found += ThreatModule(m.id, m.name, res.verdict, res.score, version, ctx.zipSha256)
                    }
                    res.verdict == Verdict.WARNING -> {
                        warning++
                        found += ThreatModule(m.id, m.name, res.verdict, res.score, version, ctx.zipSha256)
                    }
                }
            }
            val score = (100 - (dangerous * 40 + warning * 15)).coerceIn(0, 100)
            _deviceSecurity.value = DeviceSecurityUiState.Loaded(
                DeviceSecurity(score, modules.size, dangerous, warning, ignoredCount),
            )
            _threats.value = ThreatsUiState.Loaded(found.sortedByDescending { it.score })
        }
    }

    private fun buildScanner(): ModuleScanner =
        ScannerFactory.build(settings.value, avStore.db.value)

    private fun queryDisplayName(uri: Uri): String {
        val resolver = getApplication<Application>().contentResolver
        return runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: "modul.zip"
    }
}
