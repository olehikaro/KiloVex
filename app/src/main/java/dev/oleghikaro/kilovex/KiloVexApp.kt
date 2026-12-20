package dev.oleghikaro.kilovex

import android.app.Application
import dev.oleghikaro.kilovex.ai.GeminiClient
import dev.oleghikaro.kilovex.data.BackupManager
import dev.oleghikaro.kilovex.data.KiloVexDatabase
import dev.oleghikaro.kilovex.data.SecurePrefs
import dev.oleghikaro.kilovex.service.ReminderWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AppGraph(app: Application) {
    val db = KiloVexDatabase.getInstance(app)
    val prefs = SecurePrefs(app)
    val gemini = GeminiClient(app)
    val backup = BackupManager(app, db)
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    init {
        appScope.launch {
            db.ensureSeeded()
            if (!prefs.didCleanStarterTemplates()) {
                db.templateDao().deleteByExactNames(dev.oleghikaro.kilovex.data.SeedData.legacyStarterTemplateNames)
                prefs.markStarterTemplatesCleaned()
            }
            _ready.value = true
            ReminderWorker.schedule(app, prefs.reminders.value.enabled)
        }
    }
}

class KiloVexApp : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
    }
}
