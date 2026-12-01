package de.entenmedia.entenmusic

import android.app.Application
import de.entenmedia.entenmusic.diagnostics.DiagnosticLog

class EntenMusicApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DiagnosticLog.initialize(this)
    }
}
