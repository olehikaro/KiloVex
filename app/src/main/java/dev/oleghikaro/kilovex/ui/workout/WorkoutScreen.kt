package dev.oleghikaro.kilovex.ui.workout

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import dev.oleghikaro.kilovex.AppGraph
import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.ExerciseMuscleCrossRef
import dev.oleghikaro.kilovex.data.SeedData
import dev.oleghikaro.kilovex.data.TemplateExerciseEntity
import dev.oleghikaro.kilovex.data.WorkoutSessionEntity
import dev.oleghikaro.kilovex.data.WorkoutSetEntity
import dev.oleghikaro.kilovex.data.WorkoutTemplateEntity
import dev.oleghikaro.kilovex.domain.MuscleIntensity
import dev.oleghikaro.kilovex.domain.TrainingMath
import dev.oleghikaro.kilovex.service.RestTimerBus
import dev.oleghikaro.kilovex.ui.components.Body3DView
import dev.oleghikaro.kilovex.ui.components.CategorizedExercisePicker
import dev.oleghikaro.kilovex.ui.components.ChartPoint
import dev.oleghikaro.kilovex.ui.components.ExerciseDetailSheet
import dev.oleghikaro.kilovex.ui.components.ExerciseThumb
import dev.oleghikaro.kilovex.ui.components.MuscleExercisesSheetContent
import dev.oleghikaro.kilovex.ui.components.TappedMuscle3D
import dev.oleghikaro.kilovex.ui.theme.KiloColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val SET_TYPES = listOf("N", "W", "D", "F")
private val SUPERSET_COLORS = listOf(KiloColors.Sky, KiloColors.Violet, KiloColors.Ember, KiloColors.Mint)
private val CYAN_ACCENT = Color(0xFF00E5FF)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(
    graph: AppGraph,
    onExploreMuscleExercises: (String) -> Unit = {},
    onAskAi: (String) -> Unit = {},
    onOpenAiProgramWizard: () -> Unit = {},
    onToast: (String) -> Unit = {},
    onUndoToast: (message: String, onUndo: () -> Unit) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val activeSession by graph.db.workoutDao().observeActiveSession().collectAsState(initial = null)
    val completedSessions by graph.db.workoutDao().observeCompletedSessions().collectAsState(initial = emptyList())
    val allSetsGlobal by graph.db.workoutDao().observeAllSets().collectAsState(initial = emptyList())
    val templates by graph.db.templateDao().observeTemplates().collectAsState(initial = emptyList())
    val allTemplateItems by graph.db.templateDao().observeAllTemplateExercises().collectAsState(initial = emptyList())
    val exercises by graph.db.exerciseDao().observeAllExercises().collectAsState(initial = emptyList())
    val muscleLinks by graph.db.exerciseDao().observeAllMuscleLinks().collectAsState(initial = emptyList())
    val timerState by RestTimerBus.state.collectAsState()
    val defaultRestSec by graph.prefs.defaultRestSec.collectAsState()
    val useLbs by graph.prefs.useLbs.collectAsState()

    val exById = remember(exercises) { exercises.associateBy { it.id } }

    var showExercisePicker by remember { mutableStateOf(false) }
    var showPreWorkout by remember { mutableStateOf(false) }
    var preWorkoutInitialTemplateId by remember { mutableStateOf<Long?>(null) }
    var programBuilderTarget by remember { mutableStateOf<ProgramBuilderTarget?>(null) }
    var finishResults by remember { mutableStateOf<WorkoutResultsData?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var focusRequest by remember { mutableStateOf<Long?>(null) } // superset partner to open after the set editor
    var editingSetPair by remember { mutableStateOf<Pair<ExerciseEntity, WorkoutSetEntity>?>(null) }
    var activeDetailExercise by remember { mutableStateOf<ExerciseEntity?>(null) }

    val recommendedTemplateId = remember(templates, completedSessions) {
        TrainingMath.pickNextTemplateId(templates, completedSessions.firstOrNull()?.templateId)
    }

    // Records are always derived from the current sets, so edits and deletions never leave a stale trophy
    suspend fun refreshRecords(sessionId: Long, exerciseId: Long) {
        val dao = graph.db.workoutDao()
        val history = dao.getHistoricalWorkingSets(exerciseId, sessionId)
        val exerciseSets = dao.getSetsForSession(sessionId).filter { it.exerciseId == exerciseId }
        val records = TrainingMath.findPersonalRecords(history, exerciseSets)
        exerciseSets.filter { it.isPR != (it.id in records) }.forEach { dao.updateSet(it.copy(isPR = it.id in records)) }
    }

    val session = activeSession
    if (finishResults != null) {
        BackHandler { finishResults = null }
        WorkoutResultsScreen(
            data = finishResults!!,
            onDone = { finishResults = null },
            onAskAi = { prompt ->
                finishResults = null
                onAskAi(prompt)
            },
            onDeleteSession = {
                val sId = finishResults!!.sessionId
                finishResults = null
                scope.launch {
                    graph.db.workoutDao().deleteSessionById(sId)
                    onToast("Тренировка удалена")
                }
            }
        )
        return
    }

    if (session == null && programBuilderTarget != null) {
        BackHandler { programBuilderTarget = null }
        ProgramBuilderScreen(
            target = programBuilderTarget!!,
            templates = templates,
            allTemplateItems = allTemplateItems,
            exercises = exercises,
            muscleLinks = muscleLinks,
            defaultRestSec = defaultRestSec,
            onBack = { programBuilderTarget = null },
            onSave = { progName, deletedIds, days ->
                programBuilderTarget = null
                scope.launch {
                    val payload = days.mapIndexed { dayIdx, d ->
                        val tpl = WorkoutTemplateEntity(
                            id = d.existingTemplateId ?: 0L,
                            name = d.name.trim(),
                            description = d.description.trim(),
                            programName = progName,
                            dayOrder = dayIdx
                        )
                        val items = d.exercises.mapIndexed { idx, ex ->
                            TemplateExerciseEntity(
                                templateId = tpl.id,
                                exerciseId = ex.exerciseId,
                                sortOrder = idx,
                                targetSets = ex.targetSets,
                                targetRepsMin = ex.targetRepsMin,
                                targetRepsMax = ex.targetRepsMax,
                                restSeconds = ex.restSeconds,
                                targetWeightKg = ex.targetWeightKg
                            )
                        }
                        tpl to items
                    }
                    graph.db.templateDao().saveProgramDays(deletedIds, payload)
                    onToast(if (days.size >= 2) "Программа сохранена (${days.size} дн.)" else "План сохранён")
                }
            }
        )
        return
    }

    if (session == null && showPreWorkout) {
        BackHandler { showPreWorkout = false }
        PreWorkoutScreen(
            templates = templates,
            allTemplateItems = allTemplateItems,
            exercises = exercises,
            muscleLinks = muscleLinks,
            recommendedTemplateId = recommendedTemplateId,
            initialTemplateId = preWorkoutInitialTemplateId,
            defaultRestSec = defaultRestSec,
            onBack = { showPreWorkout = false },
            onCreateProgram = { programBuilderTarget = ProgramBuilderTarget.New },
            onAskAiProgram = {
                showPreWorkout = false
                onOpenAiProgramWizard()
            },
            onEditTemplate = { tpl ->
                programBuilderTarget = if (tpl.programName.isNotBlank()) {
                    ProgramBuilderTarget.EditProgram(tpl.programName)
                } else {
                    ProgramBuilderTarget.EditSingle(tpl)
                }
            },
            onStartWorkout = { title, templateId, plannedList, saveChangesToTemplate ->
                showPreWorkout = false
                scope.launch {
                    if (saveChangesToTemplate && templateId != null) {
                        val existingTpl = templates.firstOrNull { it.id == templateId }
                        if (existingTpl != null) {
                            val updatedItems = plannedList.mapIndexed { idx, p ->
                                TemplateExerciseEntity(
                                    templateId = existingTpl.id,
                                    exerciseId = p.exerciseId,
                                    sortOrder = idx,
                                    targetSets = p.targetSets,
                                    targetRepsMin = p.targetRepsMin,
                                    targetRepsMax = p.targetRepsMax,
                                    restSeconds = p.restSeconds,
                                    targetWeightKg = p.targetWeightKg
                                )
                            }
                            graph.db.templateDao().saveTemplateWithExercises(existingTpl, updatedItems)
                        }
                    }

                    val sId = graph.db.workoutDao().insertSession(
                        WorkoutSessionEntity(
                            templateId = templateId,
                            title = title,
                            startedAt = System.currentTimeMillis(),
                            isActive = true
                        )
                    )
                    val setsToInsert = mutableListOf<WorkoutSetEntity>()
                    for (item in plannedList) {
                        val prev = graph.db.workoutDao().getPreviousCompletedSets(item.exerciseId)
                        val fallback = if (prev.isEmpty()) graph.db.workoutDao().getLastNonZeroSetForExercise(item.exerciseId) else null
                        val ex = exById[item.exerciseId]
                        val maxKg = TrainingMath.maxRealisticWeightKg(ex?.name.orEmpty(), ex?.equipment.orEmpty())
                        for (n in 1..item.targetSets) {
                            val hint = prev.getOrNull(n - 1) ?: prev.lastOrNull() ?: fallback
                            val plannedWeight = item.targetWeightKg.takeIf { it > 0.0 } ?: (hint?.weightKg ?: 0.0)
                            setsToInsert.add(
                                WorkoutSetEntity(
                                    sessionId = sId,
                                    exerciseId = item.exerciseId,
                                    setNumber = n,
                                    weightKg = TrainingMath.sanitizeWeight(plannedWeight, maxKg),
                                    reps = TrainingMath.sanitizeReps(hint?.reps ?: item.targetRepsMin),
                                    setType = "N",
                                    isCompleted = false,
                                    restSeconds = item.restSeconds
                                )
                            )
                        }
                    }
                    if (setsToInsert.isNotEmpty()) graph.db.workoutDao().insertSets(setsToInsert)
                }
            }
        )
        return
    }

    if (session == null) {
        WorkoutCalendarHome(
            templates = templates,
            allTemplateItems = allTemplateItems,
            completedSessions = completedSessions,
            recommendedTemplateId = recommendedTemplateId,
            onOpenPreWorkout = { tplId ->
                preWorkoutInitialTemplateId = tplId
                showPreWorkout = true
            },
            onEditTemplate = { tpl ->
                programBuilderTarget = if (tpl.programName.isNotBlank()) {
                    ProgramBuilderTarget.EditProgram(tpl.programName)
                } else {
                    ProgramBuilderTarget.EditSingle(tpl)
                }
            },
            onDeleteTemplate = { tpl ->
                scope.launch { graph.db.templateDao().deleteTemplate(tpl) }
            },
            onNewTemplate = {
                programBuilderTarget = ProgramBuilderTarget.New
            },
            onOpenSessionResults = { s ->
                val sSets = allSetsGlobal.filter { it.sessionId == s.id && it.isCompleted }
                finishResults = WorkoutResultsData.fromSession(
                    session = s,
                    sets = sSets,
                    exercisesById = exById,
                    muscleLinks = muscleLinks
                )
            },
            onDeleteSession = { s ->
                scope.launch {
                    graph.db.workoutDao().deleteSessionById(s.id)
                    onToast("Тренировка удалена")
                }
            }
        )
    } else {
        // null = not loaded yet; must not be confused with "no sets", or the saved order would be wiped
        val loadedSets by remember(session.id) { graph.db.workoutDao().observeSetsForSession(session.id) }
            .collectAsState(initial = null)
        val sets = loadedSets.orEmpty()

        // The rest timer is only visible in the shade / on the lock screen with this permission (Android 13+)
        val timerNotifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
        LaunchedEffect(session.id) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !graph.prefs.didAskTimerNotifications() &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                graph.prefs.markAskedTimerNotifications()
                timerNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val prevSetsCache = remember(session.id) { mutableStateMapOf<Long, List<WorkoutSetEntity>>() }
        var focusedExerciseId by remember(session.id) { mutableStateOf<Long?>(null) }
        LaunchedEffect(focusRequest) {
            focusRequest?.let {
                focusedExerciseId = it
                focusRequest = null
            }
        }

        val rawExerciseIds = remember(sets) {
            sets.map { it.exerciseId }.distinct()
        }
        val exerciseOrder = remember(session.id) { mutableStateListOf<Long>() }
        LaunchedEffect(session.id, loadedSets == null, rawExerciseIds) {
            if (loadedSets == null) return@LaunchedEffect
            val current = exerciseOrder.toList().ifEmpty { graph.prefs.getActiveExerciseOrder(session.id) }
            val merged = TrainingMath.mergeExerciseOrder(current, rawExerciseIds)
            if (merged != exerciseOrder.toList()) {
                exerciseOrder.clear()
                exerciseOrder.addAll(merged)
            }
            if (focusedExerciseId != null && focusedExerciseId !in exerciseOrder) {
                focusedExerciseId = null
            }
        }
        val groupedExerciseIds = exerciseOrder.toList()

        LaunchedEffect(groupedExerciseIds) {
            for (exId in groupedExerciseIds) {
                if (exId !in prevSetsCache) {
                    prevSetsCache[exId] = graph.db.workoutDao().getPreviousCompletedSets(exId)
                }
            }
        }

        var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(session.id) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }

        val elapsedSec = ((nowMs - session.startedAt) / 1000L).coerceAtLeast(0L)
        val liveVolume = TrainingMath.computeSessionVolume(sets)

        fun finishActiveWorkout() {
            scope.launch {
                val completed = sets.filter { it.isCompleted && (it.setType == "W" || it.reps > 0) }
                if (completed.isEmpty()) {
                    onToast("Отметь хотя бы один выполненный подход")
                    return@launch
                }
                val vol = TrainingMath.computeSessionVolume(completed)
                val dur = ((System.currentTimeMillis() - session.startedAt) / 1000L).coerceAtLeast(1L)
                val finishedSession = session.copy(
                    finishedAt = System.currentTimeMillis(),
                    durationSeconds = dur,
                    totalVolumeKg = vol,
                    isActive = false
                )
                graph.db.workoutDao().updateSession(finishedSession)
                RestTimerBus.skip(context)
                finishResults = WorkoutResultsData.fromSession(
                    session = finishedSession,
                    sets = completed,
                    exercisesById = exById,
                    muscleLinks = muscleLinks
                )
            }
        }

        val currentFocusedId = focusedExerciseId
        val focusedIdx = currentFocusedId?.let { groupedExerciseIds.indexOf(it) } ?: -1

        // Intercept system back gesture inside active workout so user never gets kicked out of the app!
        BackHandler(enabled = currentFocusedId != null) {
            focusedExerciseId = null
        }
        BackHandler(enabled = currentFocusedId == null) {
            confirmDiscard = true
        }

        Box(modifier = Modifier.fillMaxSize().background(KiloColors.AmoledBlack)) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Surface(color = KiloColors.Surface, tonalElevation = 4.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (currentFocusedId != null) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { focusedExerciseId = null }
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, "К списку", tint = Color.White, modifier = Modifier.size(18.dp))
                                Text("Список", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                            }
                        }
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
                            Text(
                                if (currentFocusedId != null && focusedIdx >= 0) {
                                    "Упр. ${focusedIdx + 1} из ${groupedExerciseIds.size}"
                                } else session.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    TrainingMath.formatDuration(elapsedSec),
                                    color = KiloColors.Crimson,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "${TrainingMath.formatWeight(liveVolume)} кг",
                                    color = KiloColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                if (timerState.isRunning) RestTimerBus.skip(context)
                                else RestTimerBus.start(context, defaultRestSec, exById[currentFocusedId]?.name.orEmpty())
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                Icons.Default.Timer,
                                "Таймер отдыха",
                                tint = if (timerState.isRunning) KiloColors.Crimson else KiloColors.TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (currentFocusedId == null) {
                            IconButton(onClick = { confirmDiscard = true }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Close, "Отменить", tint = KiloColors.TextMuted, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(2.dp))
                            Button(
                                onClick = ::finishActiveWorkout,
                                colors = ButtonDefaults.buttonColors(containerColor = KiloColors.Mint, contentColor = Color.Black),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Завершить", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = LocalContentColor.current)
                            }
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(KiloColors.Hairline))

                val timerOverlayPad = if (timerState.isRunning) 68 else 0

                if (currentFocusedId == null || focusedIdx < 0) {
                    // STAGE 1: Clean Drag-to-Reorder Exercise Queue
                    ActiveQueueStage(
                        exerciseIds = groupedExerciseIds,
                        exById = exById,
                        allSets = sets,
                        bottomOverlayPaddingDp = timerOverlayPad,
                        onSwapIndices = { from, to ->
                            if (from in exerciseOrder.indices && to in exerciseOrder.indices && from != to) {
                                val tmp = exerciseOrder[from]
                                exerciseOrder[from] = exerciseOrder[to]
                                exerciseOrder[to] = tmp
                                graph.prefs.saveActiveExerciseOrder(session.id, exerciseOrder.toList())
                            }
                        },
                        onOpenExercise = { exId -> focusedExerciseId = exId },
                        onAddExercise = { showExercisePicker = true },
                        onFinishWorkout = ::finishActiveWorkout,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    // STAGE 2: Focused Sequential Exercise Execution
                    val ex = exById[currentFocusedId]
                    val exSets = sets.filter { it.exerciseId == currentFocusedId }
                    val exLinks = muscleLinks.filter { it.exerciseId == currentFocusedId }
                    val prevSets = prevSetsCache[currentFocusedId].orEmpty()

                    FocusedExerciseStage(
                        exercise = ex,
                        muscleLinks = exLinks,
                        currentIdx = focusedIdx,
                        totalCount = groupedExerciseIds.size,
                        sets = exSets,
                        prevSets = prevSets,
                        useLbs = useLbs,
                        bottomOverlayPaddingDp = timerOverlayPad,
                        onOpenDetail = { if (ex != null) activeDetailExercise = ex },
                        onSaveNote = { note ->
                            scope.launch { graph.db.exerciseDao().updatePersonalNote(currentFocusedId, note) }
                        },
                        onOpenSetEditor = { ws -> if (ex != null) editingSetPair = ex to ws },
                        onUpdateSet = { updated ->
                            val maxKg = TrainingMath.maxRealisticWeightKg(ex?.name.orEmpty(), ex?.equipment.orEmpty())
                            val safe = updated.copy(
                                weightKg = TrainingMath.sanitizeWeight(updated.weightKg, maxKg),
                                reps = TrainingMath.sanitizeReps(updated.reps)
                            )
                            scope.launch {
                                graph.db.workoutDao().updateSet(safe)
                                refreshRecords(safe.sessionId, safe.exerciseId)
                            }
                        },
                        onToggleComplete = { ws ->
                            scope.launch {
                                val newDone = !ws.isCompleted
                                if (newDone && ws.setType != "W" && ws.reps <= 0) {
                                    onToast("Укажи количество повторений (> 0)")
                                    return@launch
                                }
                                graph.db.workoutDao().updateSet(ws.copy(isCompleted = newDone))
                                refreshRecords(ws.sessionId, ws.exerciseId)
                                if (newDone && ws.setType != "W") {
                                    val fresh = graph.db.workoutDao().getSetsForSession(session.id)
                                    val partner = TrainingMath.nextInSuperset(ws.exerciseId, exerciseOrder.toList(), fresh)
                                    if (partner != null) {
                                        // Superset: go straight to the paired exercise, rest only after the full round
                                        focusedExerciseId = partner
                                    } else {
                                        // Start rest timer for ALL completed working sets (including bodyweight!)
                                        val roundStart = TrainingMath.supersetRoundStart(ws.exerciseId, exerciseOrder.toList(), fresh)
                                        if (roundStart != null) focusedExerciseId = roundStart
                                        val nextName = exById[roundStart ?: ws.exerciseId]?.name.orEmpty()
                                        RestTimerBus.start(context, ws.restSeconds.takeIf { it > 0 } ?: defaultRestSec, nextName)
                                    }
                                }
                            }
                        },
                        onAddSet = {
                            scope.launch {
                                val last = exSets.lastOrNull()
                                val fallback = if (last == null || (last.weightKg == 0.0 && last.reps == 0)) {
                                    graph.db.workoutDao().getLastNonZeroSetForExercise(currentFocusedId)
                                } else null
                                val maxKg = TrainingMath.maxRealisticWeightKg(ex?.name.orEmpty(), ex?.equipment.orEmpty())
                                graph.db.workoutDao().insertSet(
                                    WorkoutSetEntity(
                                        sessionId = session.id,
                                        exerciseId = currentFocusedId,
                                        setNumber = exSets.size + 1,
                                        weightKg = TrainingMath.sanitizeWeight(last?.weightKg?.takeIf { it > 0 } ?: fallback?.weightKg ?: 0.0, maxKg),
                                        reps = TrainingMath.sanitizeReps(last?.reps?.takeIf { it > 0 } ?: fallback?.reps ?: 10),
                                        setType = "N",
                                        supersetGroup = last?.supersetGroup,
                                        restSeconds = last?.restSeconds ?: defaultRestSec
                                    )
                                )
                            }
                        },
                        onDeleteExercise = {
                            scope.launch {
                                val orderBefore = exerciseOrder.toList()
                                exSets.forEach { graph.db.workoutDao().deleteSet(it) }
                                focusedExerciseId = null
                                onUndoToast("Удалено: ${ex?.name ?: "упражнение"}") {
                                    // The saved ids are inserted back, so sets and the drag order return as they were
                                    graph.prefs.saveActiveExerciseOrder(session.id, orderBefore)
                                    exerciseOrder.clear()
                                    exerciseOrder.addAll(orderBefore)
                                    graph.appScope.launch {
                                        if (graph.db.workoutDao().getActiveSession()?.id == session.id) {
                                            graph.db.workoutDao().insertSets(exSets)
                                        }
                                    }
                                }
                            }
                        },
                        supersetPartners = exSets.firstOrNull()?.supersetGroup?.let { g ->
                            groupedExerciseIds.filter { id ->
                                id != currentFocusedId && sets.any { it.exerciseId == id && it.supersetGroup == g }
                            }.mapNotNull { exById[it]?.name }
                        }.orEmpty(),
                        nextExerciseName = groupedExerciseIds.getOrNull(focusedIdx + 1)?.let { exById[it]?.name },
                        onToggleSuperset = {
                            scope.launch {
                                graph.db.workoutDao().insertSets(
                                    TrainingMath.toggleSuperset(currentFocusedId, groupedExerciseIds.getOrNull(focusedIdx + 1), sets)
                                )
                            }
                        },
                        onPrev = if (focusedIdx > 0) ({ focusedExerciseId = groupedExerciseIds[focusedIdx - 1] }) else null,
                        onNext = if (focusedIdx < groupedExerciseIds.lastIndex) ({ focusedExerciseId = groupedExerciseIds[focusedIdx + 1] }) else null,
                        onFinishWorkout = ::finishActiveWorkout,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (timerState.isRunning) {
                RestTimerBanner(
                    timerState = timerState,
                    onAdjust = { RestTimerBus.adjust(context, it) },
                    onSkip = { RestTimerBus.skip(context) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 12.dp, end = 12.dp, bottom = 78.dp)
                )
            }
        }
    }

    if (showExercisePicker && session != null) {
        val pickerSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showExercisePicker = false },
            sheetState = pickerSheetState,
            containerColor = KiloColors.Surface
        ) {
            CategorizedExercisePicker(
                exercises = exercises,
                muscleLinks = muscleLinks,
                multiSelect = false,
                title = "Добавить упражнение",
                onPickSingle = { ex ->
                    showExercisePicker = false
                    scope.launch {
                        val prev = graph.db.workoutDao().getPreviousCompletedSets(ex.id)
                        val fallback = if (prev.isEmpty()) graph.db.workoutDao().getLastNonZeroSetForExercise(ex.id) else null
                        val hint = prev.firstOrNull() ?: fallback
                        val maxKg = TrainingMath.maxRealisticWeightKg(ex.name, ex.equipment)
                        graph.db.workoutDao().insertSets(
                            (1..3).map { n ->
                                val src = prev.getOrNull(n - 1) ?: hint
                                WorkoutSetEntity(
                                    sessionId = session.id,
                                    exerciseId = ex.id,
                                    setNumber = n,
                                    weightKg = TrainingMath.sanitizeWeight(src?.weightKg ?: 0.0, maxKg),
                                    reps = TrainingMath.sanitizeReps(src?.reps ?: 10),
                                    restSeconds = defaultRestSec
                                )
                            }
                        )
                    }
                }
            )
        }
    }

    editingSetPair?.let { (ex, ws) ->
        val setSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { editingSetPair = null },
            sheetState = setSheetState,
            containerColor = KiloColors.Surface
        ) {
            SetEditorSheetContent(
                exercise = ex,
                set = ws,
                useLbs = useLbs,
                onToggleUnit = { graph.prefs.setUseLbs(it) },
                onSave = { wKg, reps, type, rir ->
                    editingSetPair = null
                    scope.launch {
                        graph.db.workoutDao().updateSet(
                            ws.copy(weightKg = wKg, reps = reps, setType = type, rir = rir)
                        )
                        refreshRecords(ws.sessionId, ws.exerciseId)
                    }
                },
                onComplete = { wKg, reps, type, rir ->
                    editingSetPair = null
                    scope.launch {
                        if (type != "W" && reps <= 0) {
                            onToast("Укажи количество повторений (> 0)")
                            return@launch
                        }
                        graph.db.workoutDao().updateSet(
                            ws.copy(weightKg = wKg, reps = reps, setType = type, rir = rir, isCompleted = true)
                        )
                        refreshRecords(ws.sessionId, ws.exerciseId)
                        if (type != "W") {
                            val fresh = graph.db.workoutDao().getSetsForSession(ws.sessionId)
                            val order = TrainingMath.mergeExerciseOrder(
                                graph.prefs.getActiveExerciseOrder(ws.sessionId), fresh.map { it.exerciseId }.distinct()
                            )
                            val partner = TrainingMath.nextInSuperset(ws.exerciseId, order, fresh)
                            if (partner != null) {
                                focusRequest = partner
                            } else {
                                val roundStart = TrainingMath.supersetRoundStart(ws.exerciseId, order, fresh)
                                if (roundStart != null) focusRequest = roundStart
                                val nextName = exById[roundStart ?: ws.exerciseId]?.name ?: ex.name
                                RestTimerBus.start(context, ws.restSeconds.takeIf { it > 0 } ?: defaultRestSec, nextName)
                            }
                        }
                    }
                },
                onDelete = {
                    editingSetPair = null
                    scope.launch {
                        graph.db.workoutDao().deleteSet(ws)
                        refreshRecords(ws.sessionId, ws.exerciseId)
                        onUndoToast("Подход удалён") {
                            graph.appScope.launch {
                                if (graph.db.workoutDao().getActiveSession()?.id == ws.sessionId) {
                                    graph.db.workoutDao().insertSet(ws)
                                    refreshRecords(ws.sessionId, ws.exerciseId)
                                }
                            }
                        }
                    }
                }
            )
        }
    }

    activeDetailExercise?.let { ex ->
        val exLinks = muscleLinks.filter { it.exerciseId == ex.id }
        val sessionStarts = completedSessions.associate { it.id to it.startedAt }
        val fmt = DateTimeFormatter.ofPattern("dd.MM").withZone(ZoneId.systemDefault())
        val progressPts = allSetsGlobal
            .filter { it.exerciseId == ex.id && it.isCompleted && it.setType != "W" && it.sessionId in sessionStarts }
            .groupBy { it.sessionId }
            .mapNotNull { (sId, setsList) ->
                val ts = sessionStarts[sId] ?: return@mapNotNull null
                ts to setsList.maxOf { TrainingMath.epley1RM(it.weightKg, it.reps) }
            }
            .sortedBy { it.first }
            .map { ChartPoint(fmt.format(Instant.ofEpochMilli(it.first)), it.second) }

        ModalBottomSheet(
            onDismissRequest = { activeDetailExercise = null },
            containerColor = KiloColors.Surface
        ) {
            ExerciseDetailSheet(
                exercise = ex,
                muscleLinks = exLinks,
                progressPoints = progressPts,
                onSaveNote = { note ->
                    scope.launch { graph.db.exerciseDao().updatePersonalNote(ex.id, note) }
                    activeDetailExercise = ex.copy(personalNote = note)
                },
                onAskAiBiomechanics = { target ->
                    activeDetailExercise = null
                    onAskAi("Объясни биомеханику упражнения «${target.name}» простым языком: какие суставы работают, где пик нагрузки, как подстроить углы под моё тело и какие частые ошибки мешают росту.")
                },
                allExercises = exercises,
                allMuscleLinks = muscleLinks,
                onSelectAnalog = { activeDetailExercise = it }
            )
        }
    }

    if (confirmDiscard && session != null) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            containerColor = KiloColors.Card,
            title = { Text("Отменить тренировку?") },
            text = { Text("Текущие незавершённые подходы будут удалены.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    scope.launch {
                        graph.db.workoutDao().deleteSession(session)
                        RestTimerBus.skip(context)
                    }
                }) { Text("Удалить", color = KiloColors.Crimson) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Назад") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IdleWorkoutView(
    templates: List<WorkoutTemplateEntity>,
    allTemplateItems: List<TemplateExerciseEntity>,
    completedSessions: List<WorkoutSessionEntity>,
    allSets: List<WorkoutSetEntity>,
    exercises: List<ExerciseEntity>,
    muscleLinks: List<ExerciseMuscleCrossRef>,
    recommendedTemplateId: Long?,
    onOpenPreWorkout: (Long?) -> Unit,
    onEditTemplate: (WorkoutTemplateEntity) -> Unit,
    onDeleteTemplate: (WorkoutTemplateEntity) -> Unit,
    onNewTemplate: () -> Unit,
    onSaveExerciseNote: (Long, String) -> Unit,
    onAskAi: (String) -> Unit
) {
    val zone = ZoneId.systemDefault()
    val today = remember { LocalDate.now(zone) }
    val monday = remember(today) { today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
    val trainedDates = remember(completedSessions) {
        completedSessions.map { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }.toSet()
    }
    val weekDates = remember(monday) { (0L..6L).map { monday.plusDays(it) } }
    val trainedThisWeek = weekDates.count { it in trainedDates }
    val streakDays = remember(completedSessions) { TrainingMath.computeStreakDays(completedSessions.map { it.startedAt }) }
    val weekAgoMs = remember { System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000 }
    val weeklyVolume = remember(completedSessions) { completedSessions.filter { it.startedAt >= weekAgoMs }.sumOf { it.totalVolumeKg } }

    var heatmapMode by remember { mutableStateOf("WEEK") } // WEEK | LAST
    var tappedMuscle by remember { mutableStateOf<TappedMuscle3D?>(null) }
    var isolateMode by remember { mutableStateOf(false) }
    var selectWholeGroup by remember { mutableStateOf(false) }
    var cameraCommand by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var camNonce by remember { mutableIntStateOf(0) }
    var showMuscleExercisesSheet by remember { mutableStateOf(false) }
    var detailExercise by remember { mutableStateOf<ExerciseEntity?>(null) }

    val muscleLoad = remember(heatmapMode, completedSessions, allSets, muscleLinks) {
        val ids = when (heatmapMode) {
            "LAST" -> completedSessions.firstOrNull()?.let { setOf(it.id) } ?: emptySet()
            else -> completedSessions.filter { it.startedAt >= weekAgoMs }.map { it.id }.toSet()
        }
        val sets = allSets.filter { it.sessionId in ids && it.isCompleted && it.setType != "W" }
        TrainingMath.computeMuscleLoad(sets, muscleLinks)
    }
    val intensities = remember(muscleLoad, heatmapMode) {
        muscleLoad.mapValues { (_, eff) ->
            if (heatmapMode == "LAST") TrainingMath.intensityForWorkoutSets(eff)
            else TrainingMath.intensityForWeeklySets(eff)
        }
    }
    val loadedCount = remember(intensities) { intensities.count { it.value != MuscleIntensity.NONE } }

    val nextTemplate = remember(templates, recommendedTemplateId) {
        templates.firstOrNull { it.id == recommendedTemplateId } ?: templates.firstOrNull()
    }
    val routineAccents = remember { listOf(KiloColors.Crimson, KiloColors.Sky, KiloColors.Mint, KiloColors.Ember) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF05070B))
    ) {
        // === FULL-BLEED 3D ANATOMICAL HERO STAGE ===
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Body3DView(
                intensities = intensities,
                selectedGroupId = tappedMuscle?.groupId,
                isolateMode = isolateMode,
                selectWholeGroup = selectWholeGroup,
                cameraCommand = cameraCommand,
                onMuscleTapped = { m -> tappedMuscle = m },
                onMuscleCleared = {
                    tappedMuscle = null
                    isolateMode = false
                },
                modifier = Modifier.fillMaxSize()
            )

            // Soft bottom fade into dock
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0xFF0B0E15))
                        )
                    )
            )

            // Top floating translucent HUD
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Compact 7-day rhythm pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0x990D121D))
                        .border(1.dp, KiloColors.Hairline, RoundedCornerShape(20.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    weekDates.forEach { d ->
                        val trained = d in trainedDates
                        val isToday = d == today
                        Box(
                            modifier = Modifier
                                .size(if (isToday) 8.dp else 6.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        trained -> KiloColors.Crimson
                                        isToday -> Color.White.copy(alpha = 0.7f)
                                        else -> Color.White.copy(alpha = 0.18f)
                                    }
                                )
                        )
                    }
                    Spacer(Modifier.width(3.dp))
                    Text(
                        "$trainedThisWeek тр.",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KiloColors.TextPrimary
                    )
                }

                // Frosted 7д | Крайняя toggle (duplicate '+' removed — '+ Программа' sits in dock)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0x990D121D))
                        .border(1.dp, KiloColors.Hairline, RoundedCornerShape(20.dp))
                        .padding(2.dp)
                ) {
                    listOf("WEEK" to "7д", "LAST" to "Крайняя").forEach { (k, label) ->
                        val sel = heatmapMode == k
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (sel) Color(0x33FFFFFF) else Color.Transparent)
                                .clickable { heatmapMode = k }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                label,
                                fontSize = 11.sp,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (sel) Color.White else KiloColors.TextSecondary
                            )
                        }
                    }
                }
            }

            // Right-edge floating 3D controls
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HudCircleButton(
                    icon = Icons.Default.Sync,
                    contentDesc = "Повернуть",
                    active = false,
                    onClick = { camNonce++; cameraCommand = "flip" to camNonce }
                )
                HudCircleButton(
                    icon = Icons.Default.CenterFocusStrong,
                    contentDesc = "Изолировать",
                    active = isolateMode,
                    onClick = { if (tappedMuscle != null) isolateMode = !isolateMode }
                )
                HudCircleButton(
                    icon = Icons.Default.RestartAlt,
                    contentDesc = "Сброс камеры",
                    active = false,
                    onClick = {
                        isolateMode = false
                        camNonce++
                        cameraCommand = "reset" to camNonce
                    }
                )
            }

            // Subtle bottom-left legend / hint
            if (tappedMuscle == null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 14.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MiniLegendDot(Color(0xFFFF2A55), "Сильно")
                    MiniLegendDot(Color(0xFFFF6D00), "Средне")
                    MiniLegendDot(Color(0xFFFFB800), "Слабо")
                }
            }

            // Floating Frosted Muscle Inspector Popover (modeled on user's reference, sleek dark AAA glass!)
            androidx.compose.animation.AnimatedVisibility(
                visible = tappedMuscle != null,
                enter = fadeIn() + scaleIn(initialScale = 0.92f),
                exit = fadeOut() + scaleOut(targetScale = 0.92f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                tappedMuscle?.let { m ->
                    val effSets = muscleLoad[m.groupId] ?: 0f
                    val tierText = when (
                        if (heatmapMode == "LAST") TrainingMath.intensityForWorkoutSets(effSets)
                        else TrainingMath.intensityForWeeklySets(effSets)
                    ) {
                        MuscleIntensity.HIGH -> "Высокая нагрузка"
                        MuscleIntensity.MEDIUM -> "Средняя нагрузка"
                        MuscleIntensity.LOW -> "Лёгкая нагрузка"
                        MuscleIntensity.NONE -> "Восстановлена"
                    }
                    Surface(
                        color = Color(0xE0111622),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CYAN_ACCENT.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        m.nameRu,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                    if (m.funcRu.isNotBlank()) {
                                        Text(
                                            m.funcRu,
                                            fontSize = 11.sp,
                                            color = CYAN_ACCENT.copy(alpha = 0.88f),
                                            maxLines = 2
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        tappedMuscle = null
                                        isolateMode = false
                                    },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(Icons.Default.Close, "Закрыть", tint = KiloColors.TextSecondary, modifier = Modifier.size(16.dp))
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${String.format(Locale.US, "%.1f", effSets)} подх.  ·  $tierText",
                                    fontSize = 12.sp,
                                    color = KiloColors.TextSecondary
                                )
                                // Compact "Эта мышца | Вся группа" toggle chip
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(KiloColors.CardElevated)
                                        .border(1.dp, KiloColors.Hairline, RoundedCornerShape(8.dp))
                                        .padding(2.dp)
                                ) {
                                    listOf(false to "Эта мышца", true to "Вся группа").forEach { (whole, lbl) ->
                                        val act = selectWholeGroup == whole
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (act) CYAN_ACCENT.copy(alpha = 0.22f) else Color.Transparent)
                                                .clickable { selectWholeGroup = whole }
                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                        ) {
                                            Text(
                                                lbl,
                                                fontSize = 10.sp,
                                                fontWeight = if (act) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (act) CYAN_ACCENT else KiloColors.TextMuted
                                            )
                                        }
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isolateMode) CYAN_ACCENT.copy(alpha = 0.22f) else KiloColors.CardElevated)
                                        .border(
                                            1.dp,
                                            if (isolateMode) CYAN_ACCENT else KiloColors.Hairline,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { isolateMode = !isolateMode }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (isolateMode) "Показать всё" else "Изолировать",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isolateMode) CYAN_ACCENT else Color.White
                                    )
                                }
                                val muscleExercisesCount = remember(m.groupId, muscleLinks) {
                                    muscleLinks.filter { it.muscleId == m.groupId }.map { it.exerciseId }.distinct().size
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.White)
                                        .clickable { showMuscleExercisesSheet = true }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "Упражнения ($muscleExercisesCount)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.Black
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // === ELEVATED BOTTOM DOCK (Whoop + Hevy + GymUp polish) ===
        Surface(
            color = Color(0xFF0B0E15),
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(listOf(Color(0x22FFFFFF), Color.Transparent)),
                    shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Split primary CTA row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val hero = nextTemplate
                    Button(
                        onClick = { onOpenPreWorkout(hero?.id) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f).height(52.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Column(horizontalAlignment = Alignment.Start) {
                            val label = hero?.name?.substringBefore(" — ")?.trim()?.let { "Начать $it" } ?: "Начать тренировку"
                            Text(
                                label,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                color = LocalContentColor.current
                            )
                            if (hero != null) {
                                val items = allTemplateItems.filter { it.templateId == hero.id }
                                val setsN = items.sumOf { it.targetSets }
                                Text(
                                    "${items.size} упр · ~${(setsN * 2.8).toInt().coerceAtLeast(20)} мин",
                                    fontSize = 10.sp,
                                    color = Color.Black.copy(alpha = 0.62f),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .height(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(KiloColors.CardElevated)
                            .border(1.dp, KiloColors.Hairline, RoundedCornerShape(16.dp))
                            .clickable { onNewTemplate() }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text("Программа", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                    }
                }

                // Horizontal Routine Carousel
                if (templates.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        templates.forEachIndexed { idx, tpl ->
                            val items = allTemplateItems.filter { it.templateId == tpl.id }
                            val accent = routineAccents[idx % routineAccents.size]
                            var menuOpen by remember { mutableStateOf(false) }

                            Surface(
                                color = KiloColors.Card,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .width(164.dp)
                                    .border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
                                    .clickable { onOpenPreWorkout(tpl.id) }
                            ) {
                                Column {
                                    Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(accent))
                                    Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                tpl.name.substringBefore(" — ").trim(),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = KiloColors.TextPrimary,
                                                maxLines = 1,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Box {
                                                Icon(
                                                    Icons.Default.MoreVert,
                                                    "Меню",
                                                    tint = KiloColors.TextMuted,
                                                    modifier = Modifier
                                                        .size(18.dp)
                                                        .clickable { menuOpen = true }
                                                )
                                                DropdownMenu(
                                                    expanded = menuOpen,
                                                    onDismissRequest = { menuOpen = false },
                                                    containerColor = KiloColors.CardElevated
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text("Настроить и начать", color = KiloColors.TextPrimary) },
                                                        onClick = { menuOpen = false; onOpenPreWorkout(tpl.id) }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Редактировать", color = KiloColors.TextPrimary) },
                                                        leadingIcon = { Icon(Icons.Default.Edit, null, tint = KiloColors.TextSecondary, modifier = Modifier.size(16.dp)) },
                                                        onClick = { menuOpen = false; onEditTemplate(tpl) }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Удалить", color = KiloColors.Crimson) },
                                                        onClick = { menuOpen = false; onDeleteTemplate(tpl) }
                                                    )
                                                }
                                            }
                                        }
                                        val sub = if (tpl.programName.isNotBlank()) {
                                            "${tpl.programName} · День ${tpl.dayOrder + 1}"
                                        } else {
                                            tpl.name.substringAfter(" — ", tpl.description).trim()
                                        }
                                        if (sub.isNotBlank()) {
                                            Text(sub, fontSize = 10.sp, color = if (tpl.programName.isNotBlank()) Color(0xFF56D8F8) else KiloColors.TextSecondary, maxLines = 1)
                                        }
                                        Text(
                                            "${items.size} упр · ${items.sumOf { it.targetSets }} подх",
                                            fontSize = 10.sp,
                                            color = KiloColors.TextMuted,
                                            modifier = Modifier.padding(top = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Unified clean metric bar (replaces 3 separate boxed tiles)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF101521))
                        .border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InlineMetric("СТРИК", "$streakDays дн", KiloColors.Crimson, Modifier.weight(1f))
                    Box(modifier = Modifier.width(1.dp).height(24.dp).background(KiloColors.Hairline))
                    InlineMetric("ТОННАЖ 7Д", "${TrainingMath.formatWeight(weeklyVolume / 1000.0)} т", KiloColors.Sky, Modifier.weight(1f))
                    Box(modifier = Modifier.width(1.dp).height(24.dp).background(KiloColors.Hairline))
                    InlineMetric("МЫШЦЫ", "$loadedCount/18", KiloColors.Mint, Modifier.weight(1f))
                }
            }
        }
    }

    // In-place Muscle Exercises Sheet RIGHT OVER the 3D body!
    if (showMuscleExercisesSheet && tappedMuscle != null) {
        val tm = tappedMuscle!!
        val exById = remember(exercises) { exercises.associateBy { it.id } }
        val roleOrder = mapOf("PRIMARY" to 0, "SECONDARY" to 1, "STABILIZER" to 2)
        val listForMuscle = remember(tm.groupId, muscleLinks, exById) {
            muscleLinks
                .filter { it.muscleId == tm.groupId }
                .mapNotNull { ref -> exById[ref.exerciseId]?.let { it to ref.role } }
                .sortedBy { roleOrder[it.second] ?: 3 }
        }
        ModalBottomSheet(
            onDismissRequest = { showMuscleExercisesSheet = false },
            containerColor = KiloColors.Surface
        ) {
            MuscleExercisesSheetContent(
                muscleNameRu = tm.nameRu,
                funcRu = tm.funcRu,
                effectiveSets = muscleLoad[tm.groupId] ?: 0f,
                exercisesWithRole = listForMuscle,
                onPickExercise = { ex ->
                    showMuscleExercisesSheet = false
                    detailExercise = ex
                }
            )
        }
    }

    // Full Exercise Detail Sheet with Start/Finish technique photos & YouTube guide
    detailExercise?.let { ex ->
        val exLinks = muscleLinks.filter { it.exerciseId == ex.id }
        val sessionStarts = completedSessions.associate { it.id to it.startedAt }
        val fmt = DateTimeFormatter.ofPattern("dd.MM").withZone(ZoneId.systemDefault())
        val progressPts = allSets
            .filter { it.exerciseId == ex.id && it.isCompleted && it.setType != "W" && it.sessionId in sessionStarts }
            .groupBy { it.sessionId }
            .mapNotNull { (sId, sets) ->
                val ts = sessionStarts[sId] ?: return@mapNotNull null
                ts to sets.maxOf { TrainingMath.epley1RM(it.weightKg, it.reps) }
            }
            .sortedBy { it.first }
            .map { ChartPoint(fmt.format(Instant.ofEpochMilli(it.first)), it.second) }

        ModalBottomSheet(
            onDismissRequest = { detailExercise = null },
            containerColor = KiloColors.Surface
        ) {
            ExerciseDetailSheet(
                exercise = ex,
                muscleLinks = exLinks,
                progressPoints = progressPts,
                onSaveNote = { note ->
                    onSaveExerciseNote(ex.id, note)
                    detailExercise = ex.copy(personalNote = note)
                },
                onAskAiBiomechanics = { target ->
                    detailExercise = null
                    onAskAi("Объясни биомеханику упражнения «${target.name}» простым языком: какие суставы работают, где пик нагрузки, как подстроить углы под моё тело и какие частые ошибки мешают росту.")
                },
                allExercises = exercises,
                allMuscleLinks = muscleLinks,
                onSelectAnalog = { detailExercise = it }
            )
        }
    }
}

@Composable
private fun HudCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDesc: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (active) CYAN_ACCENT.copy(alpha = 0.24f) else Color(0x990D121D))
            .border(1.dp, if (active) CYAN_ACCENT else KiloColors.Hairline, CircleShape)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDesc, tint = if (active) CYAN_ACCENT else Color.White.copy(alpha = 0.9f), modifier = Modifier.size(19.dp))
    }
}

@Composable
private fun MiniLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(label, fontSize = 10.sp, color = Color.White.copy(alpha = 0.62f))
    }
}

@Composable
private fun InlineMetric(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
        Text(label, fontSize = 9.sp, letterSpacing = 0.8.sp, color = KiloColors.TextMuted, maxLines = 1)
    }
}

@Composable
internal fun ActiveExerciseCard(
    exercise: ExerciseEntity?,
    sets: List<WorkoutSetEntity>,
    prevSets: List<WorkoutSetEntity>,
    supersetGroup: Int?,
    useLbs: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onOpenDetail: () -> Unit,
    onDeleteExercise: () -> Unit,
    onOpenSetEditor: (WorkoutSetEntity) -> Unit,
    onSaveNote: (String) -> Unit,
    onToggleSuperset: () -> Unit,
    onUpdateSet: (WorkoutSetEntity) -> Unit,
    onToggleComplete: (WorkoutSetEntity) -> Unit,
    onDeleteSet: (WorkoutSetEntity) -> Unit,
    onAddSet: () -> Unit,
    showHeader: Boolean = true
) {
    var editingNote by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var noteDraft by remember(exercise?.personalNote) { mutableStateOf(exercise?.personalNote.orEmpty()) }
    val stripeColor = supersetGroup?.let { SUPERSET_COLORS[(it - 1) % SUPERSET_COLORS.size] }
    val unitHeader = if (useLbs) "LB" else "КГ"

    Surface(
        color = KiloColors.Card,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, stripeColor?.copy(alpha = 0.7f) ?: KiloColors.Hairline, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (showHeader) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenDetail() }
                        .padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ExerciseThumb(exercise?.imageUrlsCsv.orEmpty(), exercise?.name.orEmpty(), size = 40.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (supersetGroup != null) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(stripeColor ?: KiloColors.Sky)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("СС$supersetGroup", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                                }
                            }
                            Text(exercise?.name ?: "Упражнение", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = KiloColors.TextPrimary, maxLines = 1)
                        }
                        if (!exercise?.personalNote.isNullOrBlank() && !editingNote) {
                            Text(exercise.personalNote, fontSize = 11.sp, color = KiloColors.Amber, maxLines = 1)
                        } else if (!exercise?.resistanceProfile.isNullOrBlank()) {
                            Text(exercise.resistanceProfile, fontSize = 10.sp, color = KiloColors.TextMuted)
                        }
                    }
                }
                IconButton(onClick = onToggleSuperset, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.Link, "Суперсет", tint = stripeColor ?: KiloColors.TextMuted, modifier = Modifier.size(18.dp))
                }
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.MoreVert, "Меню", tint = KiloColors.TextMuted, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = KiloColors.CardElevated
                    ) {
                        if (canMoveUp) {
                            DropdownMenuItem(
                                text = { Text("Поднять выше", color = KiloColors.TextPrimary) },
                                onClick = { menuOpen = false; onMoveUp() }
                            )
                        }
                        if (canMoveDown) {
                            DropdownMenuItem(
                                text = { Text("Опустить ниже", color = KiloColors.TextPrimary) },
                                onClick = { menuOpen = false; onMoveDown() }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Техника и биомеханика", color = KiloColors.TextPrimary) },
                            onClick = { menuOpen = false; onOpenDetail() }
                        )
                        DropdownMenuItem(
                            text = { Text("Заметка", color = KiloColors.TextPrimary) },
                            onClick = { menuOpen = false; editingNote = !editingNote }
                        )
                        DropdownMenuItem(
                            text = { Text("Удалить упражнение", color = KiloColors.Crimson) },
                            onClick = { menuOpen = false; onDeleteExercise() }
                        )
                    }
                }
            }
            }

            if (editingNote) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it },
                        placeholder = { Text("Высота сиденья 4, хват шире плеч...", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = {
                        onSaveNote(noteDraft.trim())
                        editingNote = false
                    }) {
                        Icon(Icons.Default.Check, null, tint = KiloColors.Mint)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("СЕТ", fontSize = 10.sp, color = KiloColors.TextMuted, modifier = Modifier.width(34.dp), textAlign = TextAlign.Center)
                Text("БЫЛО", fontSize = 10.sp, color = KiloColors.TextMuted, modifier = Modifier.width(66.dp), textAlign = TextAlign.Center)
                Text(unitHeader, fontSize = 10.sp, color = KiloColors.TextMuted, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                Text("ПОВТ", fontSize = 10.sp, color = KiloColors.TextMuted, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                Text("RIR", fontSize = 10.sp, color = KiloColors.TextMuted, modifier = Modifier.width(38.dp), textAlign = TextAlign.Center)
                Spacer(Modifier.width(38.dp))
            }

            sets.forEachIndexed { idx, ws ->
                val prev = prevSets.getOrNull(idx)
                val prevShown = prev?.let {
                    val pw = if (useLbs) TrainingMath.kgToLb(it.weightKg) else it.weightKg
                    "${TrainingMath.formatWeight(pw)}×${it.reps}"
                } ?: "—"
                SetRow(
                    set = ws,
                    index = idx + 1,
                    prevText = prevShown,
                    useLbs = useLbs,
                    onCopyPrevious = if (prev != null) {
                        { onUpdateSet(ws.copy(weightKg = prev.weightKg, reps = prev.reps)) }
                    } else null,
                    onOpenEditor = { onOpenSetEditor(ws) },
                    onUpdate = onUpdateSet,
                    onToggleComplete = { onToggleComplete(ws) }
                )
            }

            TextButton(onClick = onAddSet, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Добавить подход", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SetRow(
    set: WorkoutSetEntity,
    index: Int,
    prevText: String,
    useLbs: Boolean,
    onCopyPrevious: (() -> Unit)?,
    onOpenEditor: () -> Unit,
    onUpdate: (WorkoutSetEntity) -> Unit,
    onToggleComplete: () -> Unit
) {
    val shownWeight = if (useLbs) TrainingMath.kgToLb(set.weightKg) else set.weightKg
    val rowBg = if (set.isCompleted) KiloColors.Mint.copy(alpha = 0.12f) else KiloColors.CardElevated
    val typeColor = when (set.setType) {
        "W" -> KiloColors.Amber
        "D" -> KiloColors.Sky
        "F" -> KiloColors.Crimson
        else -> KiloColors.TextSecondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(rowBg)
            .clickable { onOpenEditor() }
            .padding(horizontal = 4.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .width(30.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(KiloColors.Surface)
                .clickable {
                    val next = SET_TYPES[(SET_TYPES.indexOf(set.setType) + 1) % SET_TYPES.size]
                    onUpdate(set.copy(setType = next))
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (set.setType == "N") index.toString() else set.setType,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = typeColor
            )
        }

        Box(
            modifier = Modifier
                .width(64.dp)
                .clip(RoundedCornerShape(6.dp))
                .then(if (onCopyPrevious != null) Modifier.clickable { onCopyPrevious() } else Modifier)
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = prevText,
                fontSize = 11.sp,
                color = if (onCopyPrevious != null) Color(0xFF56D8F8) else KiloColors.TextMuted,
                textAlign = TextAlign.Center
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(KiloColors.Surface),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (set.weightKg == 0.0) "0" else TrainingMath.formatWeight(shownWeight),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (set.weightKg == 0.0) KiloColors.TextMuted else KiloColors.TextPrimary
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(KiloColors.Surface),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (set.reps == 0) "0" else set.reps.toString(),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (set.reps == 0) KiloColors.TextMuted else KiloColors.TextPrimary
            )
        }

        Box(
            modifier = Modifier
                .width(34.dp)
                .height(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(KiloColors.Surface)
                .clickable {
                    val next = when (set.rir) {
                        null -> 2
                        2 -> 1
                        1 -> 0
                        0 -> 3
                        3 -> 4
                        else -> null
                    }
                    onUpdate(set.copy(rir = next))
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = set.rir?.toString() ?: "—",
                fontSize = 12.sp,
                color = if (set.rir == 0) KiloColors.Crimson else KiloColors.TextSecondary,
                fontWeight = FontWeight.SemiBold
            )
        }

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (set.isCompleted) KiloColors.Mint else KiloColors.Surface)
                .clickable { onToggleComplete() },
            contentAlignment = Alignment.Center
        ) {
            if (set.isPR) {
                Icon(Icons.Default.EmojiEvents, "PR", tint = Color.Black, modifier = Modifier.size(18.dp))
            } else {
                Icon(
                    Icons.Default.Check,
                    "Готово",
                    tint = if (set.isCompleted) Color.Black else KiloColors.TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
