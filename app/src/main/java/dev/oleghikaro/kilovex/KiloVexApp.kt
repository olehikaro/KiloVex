package dev.oleghikaro.kilovex

import android.app.Application
import dev.oleghikaro.kilovex.ai.CoachSession
import dev.oleghikaro.kilovex.ai.GeminiClient
import dev.oleghikaro.kilovex.data.BackupManager
import dev.oleghikaro.kilovex.data.KiloVexDatabase
import dev.oleghikaro.kilovex.data.SecurePrefs
import dev.oleghikaro.kilovex.data.WorkoutSetEntity
import dev.oleghikaro.kilovex.domain.ExerciseMatcher
import dev.oleghikaro.kilovex.domain.TrainingMath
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
    val coach = CoachSession(db, prefs, gemini, appScope)

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    init {
        appScope.launch {
            db.ensureSeeded(app)
            if (!prefs.didCleanStarterTemplates()) {
                db.templateDao().deleteByExactNames(dev.oleghikaro.kilovex.data.SeedData.legacyStarterTemplateNames)
                prefs.markStarterTemplatesCleaned()
            }
            if (!prefs.didSanitizeCheatData()) {
                sanitizeCheatData()
                prefs.markSanitizedCheatData()
            }
            if (!prefs.didFixAiEquipment()) {
                fixAiExerciseEquipment()
                prefs.markAiEquipmentFixed()
            }
            if (!prefs.didRecomputePrs()) {
                recomputeAllPrs()
                prefs.markPrsRecomputed()
            }
            _ready.value = true
            ReminderWorker.schedule(app, prefs.reminders.value.enabled)
        }
    }

    /** Exercises created by the AI before the fix were all saved as "Свой вес". */
    private suspend fun fixAiExerciseEquipment() {
        val dao = db.exerciseDao()
        dao.getAllExercises()
            .filter { it.isCustom && it.equipment == "Свой вес" && it.instructions == ExerciseMatcher.AI_EXERCISE_NOTE }
            .forEach { ex ->
                val equipment = ExerciseMatcher.inferEquipment(ex.name)
                if (equipment != ex.equipment) dao.updateEquipment(ex.id, equipment)
            }
    }

    /** Several sets of one workout used to be counted as separate records; recount the history once. */
    private suspend fun recomputeAllPrs() {
        val wDao = db.workoutDao()
        val order = wDao.getAllCompletedSessions().sortedBy { it.startedAt }.map { it.id }
        val bySession = wDao.getAllSets().groupBy { it.sessionId }
        val history = mutableMapOf<Long, MutableList<WorkoutSetEntity>>()
        for (sessionId in order) {
            for ((exId, sets) in bySession[sessionId].orEmpty().groupBy { it.exerciseId }) {
                val past = history.getOrPut(exId) { mutableListOf() }
                val records = TrainingMath.findPersonalRecords(past, sets)
                sets.filter { it.isPR != (it.id in records) }.forEach { wDao.updateSet(it.copy(isPR = it.id in records)) }
                past.addAll(sets.filter { it.isCompleted && it.setType != "W" })
            }
        }
    }

    private suspend fun sanitizeCheatData() {
        val wDao = db.workoutDao()
        val allSets = wDao.getAllSets()
        val touchedSessionIds = mutableSetOf<Long>()
        for (s in allSets) {
            val badWeight = s.weightKg.isNaN() || s.weightKg.isInfinite() ||
                s.weightKg < 0.0 || s.weightKg > dev.oleghikaro.kilovex.domain.TrainingMath.MAX_GLOBAL_WEIGHT_KG
            val badReps = s.reps < 0 || s.reps > dev.oleghikaro.kilovex.domain.TrainingMath.MAX_REPS_PER_SET
            if (badWeight || badReps) {
                val cleanWeight = if (badWeight) 0.0 else s.weightKg
                val cleanReps = s.reps.coerceIn(0, dev.oleghikaro.kilovex.domain.TrainingMath.MAX_REPS_PER_SET)
                wDao.updateSet(s.copy(weightKg = cleanWeight, reps = cleanReps, isPR = false))
                touchedSessionIds.add(s.sessionId)
            }
        }
        val sessions = wDao.getAllCompletedSessions()
        for (sess in sessions) {
            val sessSets = wDao.getSetsForSession(sess.id)
            val recomputed = dev.oleghikaro.kilovex.domain.TrainingMath.computeSessionVolume(sessSets)
            if (sess.id in touchedSessionIds || kotlin.math.abs(sess.totalVolumeKg - recomputed) > 0.01) {
                wDao.updateSession(sess.copy(totalVolumeKg = recomputed))
            }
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
