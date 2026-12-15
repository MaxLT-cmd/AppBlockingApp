package app.focusblocker

import android.app.Application
import app.focusblocker.work.UsageSaveWorker

class FocusBlockerApp : Application() {
    override fun onCreate() {
        super.onCreate()
        UsageSaveWorker.schedule(this)
    }
}
