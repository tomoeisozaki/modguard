package dev.tomoeisozaki.modguard

import android.app.Application
import dev.tomoeisozaki.modguard.diag.CrashLogger

class ModGuardApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLogger.install(this)
    }
}
