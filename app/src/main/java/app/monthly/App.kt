package app.monthly

import android.app.Application
import app.monthly.data.AppDatabase
import app.monthly.data.Repository
import app.monthly.data.Settings
import app.monthly.notify.Alarms
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val repo: Repository by lazy { Repository(this, AppDatabase.open(this), Settings(this)) }

    override fun onCreate() {
        super.onCreate()
        // Seeds on first run (which also posts the notification); otherwise just keeps the alarms armed.
        scope.launch {
            repo.moveSavingsDone()
            if (repo.settings.seededV2) Alarms.scheduleAll(this@App, repo.settings) else repo.ensureSeeded()
        }
    }
}

val android.content.Context.app: App get() = applicationContext as App
