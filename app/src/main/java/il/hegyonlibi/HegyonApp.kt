package il.hegyonlibi

import android.app.Application
import kotlin.concurrent.thread

class HegyonApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        // reminders after an update; reads settings and zmanim, so off the main thread
        thread(name = "start") { runCatching { Reminders.schedule(this) } }
    }
}
