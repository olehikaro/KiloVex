package dev.oleghikaro.kilovex.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.oleghikaro.kilovex.AppGraph
import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.TemplateExerciseEntity
import dev.oleghikaro.kilovex.data.WorkoutSessionEntity
import dev.oleghikaro.kilovex.data.WorkoutSetEntity
import dev.oleghikaro.kilovex.data.WorkoutTemplateEntity
import dev.oleghikaro.kilovex.domain.MuscleIntensity
import dev.oleghikaro.kilovex.domain.TrainingMath
import dev.oleghikaro.kilovex.service.RestTimerBus
import dev.oleghikaro.kilovex.ui.components.MuscleHeatmap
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(graph: AppGraph) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val activeSession by graph.db.workoutDao().observeActiveSession().collectAsState(initial = null)
    val completedSessions by graph.db.workoutDao().observeCompletedSessions().collectAsState(initial = emptyList())
    val templates by graph.db.templateDao().observeTemplates().collectAsState(initial = emptyList())
    val allTemplateItems by graph.db.templateDao().observeAllTemplateExercises().collectAsState(initial = emptyList())
    val exercises by graph.db.exerciseDao().observeAllExercises().collectAsState(initial = emptyList())
    val muscleLinks by graph.db.exerciseDao().observeAllMuscleLinks().collectAsState(initial = emptyList())
    val timerState by RestTimerBus.state.collectAsState()
    val defaultRestSec by graph.prefs.defaultRestSec.collectAsState()

    val exById = remember(exercises) { exercises.associateBy { it.id } }

    var showExercisePicker by remember { mutableStateOf(false) }
    var showCreateTemplate by remember { mutableStateOf(false) }
    var finishSummary by remember { mutableStateOf<FinishSummary?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }

    val session = activeSession
    if (session == null) {
        IdleWorkoutView(
            templates = templates,
            allTemplateItems = allTemplateItems,
            completedSessions = completedSessions,
            onQuickStart = {
                scope.launch {
                    graph.db.workoutDao().insertSession(
                        WorkoutSessionEntity(
                            title = "Свободная тренировка",
                            startedAt = System.currentTimeMillis(),
                            isActive = true
                        )
                    )
                }
            },
            onStartTemplate = { tpl ->
                scope.launch {
                    val items = graph.db.templateDao().getExercisesForTemplate(tpl.id)
                    val sId = graph.db.workoutDao().insertSession(
                        WorkoutSessionEntity(
                            templateId = tpl.id,
                            title = tpl.name,
                            startedAt = System.currentTimeMillis(),
                            isActive = true
                        )
                    )
                    val sets = mutableListOf<WorkoutSetEntity>()
                    for (item in items) {
                        val prev = graph.db.workoutDao().getPreviousCompletedSets(item.exerciseId)
                        for (n in 1..item.targetSets) {
                            val hint = prev.getOrNull(n - 1) ?: prev.lastOrNull()
                            sets.add(
                                WorkoutSetEntity(
                                    sessionId = sId,
                                    exerciseId = item.exerciseId,
                                    setNumber = n,
                                    weightKg = hint?.weightKg ?: 0.0,
                                    reps = hint?.reps ?: item.targetRepsMin,
                                    setType = "N",
                                    supersetGroup = item.supersetGroup,
                                    isCompleted = false,
                                    restSeconds = item.restSeconds
                                )
                            )
                        }
                    }
                    if (sets.isNotEmpty()) graph.db.workoutDao().insertSets(sets)
                }
            },
            onDeleteTemplate = { tpl ->
                scope.launch { graph.db.templateDao().deleteTemplate(tpl) }
            },
            onNewTemplate = { showCreateTemplate = true }
        )
    } else {
        val sets by graph.db.workoutDao().observeSetsForSession(session.id).collectAsState(initial = emptyList())
        val prevSetsCache = remember(session.id) { mutableStateMapOf<Long, List<WorkoutSetEntity>>() }

        val groupedExerciseIds = remember(sets) {
            sets.map { it.exerciseId }.distinct()
        }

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

        Box(modifier = Modifier.fillMaxSize().background(KiloColors.AmoledBlack)) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Sticky header
                Surface(color = KiloColors.Surface, tonalElevation = 4.dp) {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(session.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        TrainingMath.formatDuration(elapsedSec),
                                        color = KiloColors.Crimson,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "Тоннаж: ${TrainingMath.formatWeight(liveVolume)} кг",
                                        color = KiloColors.TextSecondary,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                            TextButton(onClick = { confirmDiscard = true }) {
                                Icon(Icons.Default.Close, null, tint = KiloColors.TextMuted, modifier = Modifier.size(18.dp))
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        val completed = sets.filter { it.isCompleted }
                                        val vol = TrainingMath.computeSessionVolume(completed)
                                        val dur = ((System.currentTimeMillis() - session.startedAt) / 1000L).coerceAtLeast(1L)
                                        val load = TrainingMath.computeMuscleLoad(completed, muscleLinks)
                                        val intensities = load.mapValues { TrainingMath.intensityForWorkoutSets(it.value) }
                                        val prCount = completed.count { it.isPR }
                                        graph.db.workoutDao().updateSession(
                                            session.copy(
                                                finishedAt = System.currentTimeMillis(),
                                                durationSeconds = dur,
                                                totalVolumeKg = vol,
                                                isActive = false
                                            )
                                        )
                                        RestTimerBus.skip(context)
                                        finishSummary = FinishSummary(session.title, dur, vol, completed.size, prCount, intensities)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = KiloColors.Mint, contentColor = Color.Black),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text("Завершить", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = if (timerState.isRunning) 96.dp else 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(groupedExerciseIds, key = { it }) { exId ->
                        val ex = exById[exId]
                        val exSets = sets.filter { it.exerciseId == exId }
                        val prevSets = prevSetsCache[exId].orEmpty()
                        val ssGroup = exSets.firstOrNull()?.supersetGroup

                        ActiveExerciseCard(
                            exercise = ex,
                            sets = exSets,
                            prevSets = prevSets,
                            supersetGroup = ssGroup,
                            onSaveNote = { note ->
                                scope.launch { graph.db.exerciseDao().updatePersonalNote(exId, note) }
                            },
                            onToggleSuperset = {
                                scope.launch {
                                    val next = when (ssGroup) {
                                        null -> 1
                                        1 -> 2
                                        2 -> 3
                                        else -> null
                                    }
                                    exSets.forEach { graph.db.workoutDao().updateSet(it.copy(supersetGroup = next)) }
                                }
                            },
                            onUpdateSet = { updated ->
                                scope.launch { graph.db.workoutDao().updateSet(updated) }
                            },
                            onToggleComplete = { ws ->
                                scope.launch {
                                    val newDone = !ws.isCompleted
                                    var isPr = false
                                    if (newDone && ws.setType != "W" && ws.weightKg > 0 && ws.reps > 0) {
                                        val history = graph.db.workoutDao().getHistoricalWorkingSets(ws.exerciseId, session.id)
                                        val prev1RM = history.maxOfOrNull { TrainingMath.epley1RM(it.weightKg, it.reps) } ?: 0.0
                                        val prevMaxW = history.maxOfOrNull { it.weightKg } ?: 0.0
                                        isPr = TrainingMath.isNewPR(ws.weightKg, ws.reps, ws.setType, prev1RM, prevMaxW)
                                        RestTimerBus.start(context, ws.restSeconds.takeIf { it > 0 } ?: defaultRestSec, ex?.name.orEmpty())
                                    }
                                    graph.db.workoutDao().updateSet(ws.copy(isCompleted = newDone, isPR = isPr))
                                }
                            },
                            onDeleteSet = { ws ->
                                scope.launch { graph.db.workoutDao().deleteSet(ws) }
                            },
                            onAddSet = {
                                scope.launch {
                                    val last = exSets.lastOrNull()
                                    graph.db.workoutDao().insertSet(
                                        WorkoutSetEntity(
                                            sessionId = session.id,
                                            exerciseId = exId,
                                            setNumber = exSets.size + 1,
                                            weightKg = last?.weightKg ?: 0.0,
                                            reps = last?.reps ?: 10,
                                            setType = "N",
                                            supersetGroup = ssGroup,
                                            restSeconds = last?.restSeconds ?: defaultRestSec
                                        )
                                    )
                                }
                            }
                        )
                    }

                    item {
                        FilledTonalButton(
                            onClick = { showExercisePicker = true },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.Add, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Добавить упражнение", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Floating rest timer banner
            if (timerState.isRunning) {
                Surface(
                    color = KiloColors.CardElevated,
                    shape = RoundedCornerShape(18.dp),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .fillMaxWidth()
                        .border(1.dp, KiloColors.Crimson.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Timer, null, tint = KiloColors.Crimson)
                            Column {
                                Text(
                                    TrainingMath.formatDuration(timerState.remainingSeconds.toLong()),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = KiloColors.TextPrimary
                                )
                                if (timerState.exerciseName.isNotBlank()) {
                                    Text(timerState.exerciseName, fontSize = 11.sp, color = KiloColors.TextSecondary, maxLines = 1)
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { RestTimerBus.adjust(context, -15) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                Text("-15с", color = KiloColors.TextSecondary)
                            }
                            TextButton(onClick = { RestTimerBus.adjust(context, 15) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                Text("+15с", color = KiloColors.Ember, fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = { RestTimerBus.skip(context) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                Text("Пропустить", color = KiloColors.Crimson, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExercisePicker && session != null) {
        ModalBottomSheet(
            onDismissRequest = { showExercisePicker = false },
            containerColor = KiloColors.Surface
        ) {
            ExercisePickerSheetContent(
                exercises = exercises,
                onPick = { ex ->
                    showExercisePicker = false
                    scope.launch {
                        val prev = graph.db.workoutDao().getPreviousCompletedSets(ex.id)
                        val hint = prev.firstOrNull()
                        graph.db.workoutDao().insertSets(
                            (1..3).map { n ->
                                WorkoutSetEntity(
                                    sessionId = session.id,
                                    exerciseId = ex.id,
                                    setNumber = n,
                                    weightKg = prev.getOrNull(n - 1)?.weightKg ?: hint?.weightKg ?: 0.0,
                                    reps = prev.getOrNull(n - 1)?.reps ?: hint?.reps ?: 10,
                                    restSeconds = defaultRestSec
                                )
                            }
                        )
                    }
                }
            )
        }
    }

    if (showCreateTemplate) {
        CreateTemplateDialog(
            exercises = exercises,
            defaultRestSec = defaultRestSec,
            onDismiss = { showCreateTemplate = false },
            onSave = { name, desc, pickedIds ->
                showCreateTemplate = false
                scope.launch {
                    val items = pickedIds.mapIndexed { idx, exId ->
                        TemplateExerciseEntity(
                            templateId = 0,
                            exerciseId = exId,
                            sortOrder = idx,
                            targetSets = 3,
                            targetRepsMin = 8,
                            targetRepsMax = 12,
                            restSeconds = defaultRestSec
                        )
                    }
                    graph.db.templateDao().saveTemplateWithExercises(
                        WorkoutTemplateEntity(name = name, description = desc),
                        items
                    )
                }
            }
        )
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

    finishSummary?.let { summary ->
        AlertDialog(
            onDismissRequest = { finishSummary = null },
            containerColor = KiloColors.Card,
            title = { Text("Тренировка завершена! 💪") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(summary.title, fontWeight = FontWeight.SemiBold, color = KiloColors.TextPrimary)
                    Text(
                        "Время: ${TrainingMath.formatDuration(summary.durationSec)} • Тоннаж: ${TrainingMath.formatWeight(summary.volumeKg)} кг\nПодходов: ${summary.setsCount} • Рекордов (PR): ${summary.prCount}",
                        color = KiloColors.TextSecondary,
                        fontSize = 13.sp
                    )
                    MuscleHeatmap(
                        intensities = summary.muscleIntensities,
                        showLegend = false,
                        modifier = Modifier.fillMaxWidth().height(190.dp)
                    )
                }
            },
            confirmButton = {
                Button(onClick = { finishSummary = null }) { Text("Отлично") }
            }
        )
    }
}

private data class FinishSummary(
    val title: String,
    val durationSec: Long,
    val volumeKg: Double,
    val setsCount: Int,
    val prCount: Int,
    val muscleIntensities: Map<String, MuscleIntensity>
)

@Composable
private fun IdleWorkoutView(
    templates: List<WorkoutTemplateEntity>,
    allTemplateItems: List<TemplateExerciseEntity>,
    completedSessions: List<WorkoutSessionEntity>,
    onQuickStart: () -> Unit,
    onStartTemplate: (WorkoutTemplateEntity) -> Unit,
    onDeleteTemplate: (WorkoutTemplateEntity) -> Unit,
    onNewTemplate: () -> Unit
) {
    val zone = ZoneId.systemDefault()
    val ru = remember { Locale.forLanguageTag("ru") }
    val today = remember { LocalDate.now(zone) }
    val dateHeader = remember(today) {
        today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", ru)).uppercase(ru)
    }

    // Current Mon..Sun week rhythm
    val monday = remember(today) { today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
    val trainedDates = remember(completedSessions) {
        completedSessions.map { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }.toSet()
    }
    val weekDates = remember(monday) { (0L..6L).map { monday.plusDays(it) } }
    val trainedThisWeek = weekDates.count { it in trainedDates }

    // Rotate next suggested workout based on last completed template
    val nextTemplate = remember(templates, completedSessions) {
        if (templates.isEmpty()) return@remember null
        val lastTplId = completedSessions.firstOrNull()?.templateId
        val lastIdx = templates.indexOfFirst { it.id == lastTplId }
        if (lastIdx >= 0) templates[(lastIdx + 1) % templates.size] else templates.first()
    }
    val routineAccents = remember { listOf(KiloColors.Crimson, KiloColors.Sky, KiloColors.Mint, KiloColors.Ember) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(KiloColors.AmoledBlack),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Editorial athletic header (date eyebrow + bold title + circular + button)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(dateHeader, style = KiloColors.SectionCaps)
                    Text("Тренировка", style = MaterialTheme.typography.headlineMedium)
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(KiloColors.Card)
                        .border(1.dp, KiloColors.Hairline, CircleShape)
                        .clickable { onNewTemplate() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Add, "Новый шаблон", tint = KiloColors.TextPrimary, modifier = Modifier.size(22.dp))
                }
            }
        }

        // Weekly Rhythm Strip
        item {
            val dayLabels = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
            Surface(
                color = KiloColors.Card,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ЭТА НЕДЕЛЯ", style = KiloColors.SectionCaps)
                        Text(
                            "$trainedThisWeek тр.",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (trainedThisWeek > 0) KiloColors.Crimson else KiloColors.TextMuted
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        weekDates.forEachIndexed { idx, date ->
                            val trained = date in trainedDates
                            val isToday = date == today
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isToday) KiloColors.CardElevated else Color.Transparent)
                                    .padding(vertical = 6.dp)
                            ) {
                                Text(
                                    dayLabels[idx],
                                    fontSize = 11.sp,
                                    color = if (isToday) KiloColors.TextPrimary else KiloColors.TextMuted,
                                    fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal
                                )
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                trained -> KiloColors.Crimson
                                                isToday -> KiloColors.TextSecondary
                                                else -> KiloColors.Border
                                            }
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }

        // Next Suggested Workout Hero Card
        nextTemplate?.let { hero ->
            item {
                val heroItems = allTemplateItems.filter { it.templateId == hero.id }
                val setsTotal = heroItems.sumOf { it.targetSets }
                val estMin = (setsTotal * 2.8).toInt().coerceAtLeast(20)
                val shortName = hero.name.substringBefore(" — ").trim()
                val muscleTag = hero.name.substringAfter(" — ", hero.description).trim()

                Surface(
                    color = KiloColors.Card,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(20.dp))
                ) {
                    Column {
                        // Subtle top crimson focus bar (2dp)
                        Box(modifier = Modifier.fillMaxWidth().height(3.dp).background(KiloColors.Crimson))
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("СЛЕДУЮЩАЯ ПО ПЛАНУ", style = KiloColors.SectionCaps, color = KiloColors.Crimson)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(shortName, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, color = KiloColors.TextPrimary)
                                if (muscleTag.isNotBlank()) {
                                    Text(muscleTag, fontSize = 14.sp, color = KiloColors.TextSecondary)
                                }
                            }
                            Text(
                                "${heroItems.size} упр.  ·  $setsTotal подх.  ·  ~$estMin мин",
                                fontSize = 12.sp,
                                color = KiloColors.TextMuted,
                                fontWeight = FontWeight.Medium
                            )
                            Button(
                                onClick = { onStartTemplate(hero) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Начать тренировку", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            }
                        }
                    }
                }
            }
        }

        // Secondary quick start row
        item {
            Surface(
                color = KiloColors.Card,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, KiloColors.Hairline, RoundedCornerShape(16.dp))
                    .clickable { onQuickStart() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(KiloColors.CardElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Add, null, tint = KiloColors.TextPrimary, modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text("Пустая тренировка", fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = KiloColors.TextPrimary)
                            Text("Добавляй упражнения по ходу", fontSize = 12.sp, color = KiloColors.TextMuted)
                        }
                    }
                    Text("→", fontSize = 16.sp, color = KiloColors.TextMuted)
                }
            }
        }

        // Grouped Routines List inside a single matte container with hairline dividers
        if (templates.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("МОИ ПРОГРАММЫ", style = KiloColors.SectionCaps, modifier = Modifier.padding(horizontal = 4.dp))
                    Surface(
                        color = KiloColors.Card,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(18.dp))
                    ) {
                        Column {
                            templates.forEachIndexed { idx, tpl ->
                                val items = allTemplateItems.filter { it.templateId == tpl.id }
                                val accent = routineAccents[idx % routineAccents.size]
                                var menuOpen by remember { mutableStateOf(false) }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onStartTemplate(tpl) }
                                        .padding(start = 14.dp, end = 8.dp, top = 13.dp, bottom = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .height(34.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(accent)
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            tpl.name.substringBefore(" — ").trim(),
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                            color = KiloColors.TextPrimary,
                                            maxLines = 1
                                        )
                                        val sub = tpl.name.substringAfter(" — ", "").trim()
                                        Text(
                                            "${if (sub.isNotBlank()) "$sub · " else ""}${items.size} упр. · ${items.sumOf { it.targetSets }} подх.",
                                            fontSize = 12.sp,
                                            color = KiloColors.TextMuted,
                                            maxLines = 1
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(KiloColors.CardElevated)
                                            .clickable { onStartTemplate(tpl) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.PlayArrow, "Старт", tint = KiloColors.TextPrimary, modifier = Modifier.size(18.dp))
                                    }
                                    Box {
                                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(34.dp)) {
                                            Icon(Icons.Default.MoreVert, "Меню", tint = KiloColors.TextMuted, modifier = Modifier.size(18.dp))
                                        }
                                        DropdownMenu(
                                            expanded = menuOpen,
                                            onDismissRequest = { menuOpen = false },
                                            containerColor = KiloColors.CardElevated
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Начать", color = KiloColors.TextPrimary) },
                                                onClick = { menuOpen = false; onStartTemplate(tpl) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Удалить", color = KiloColors.Crimson) },
                                                onClick = { menuOpen = false; onDeleteTemplate(tpl) }
                                            )
                                        }
                                    }
                                }
                                if (idx < templates.lastIndex) {
                                    HorizontalDivider(color = KiloColors.Hairline, modifier = Modifier.padding(start = 29.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveExerciseCard(
    exercise: ExerciseEntity?,
    sets: List<WorkoutSetEntity>,
    prevSets: List<WorkoutSetEntity>,
    supersetGroup: Int?,
    onSaveNote: (String) -> Unit,
    onToggleSuperset: () -> Unit,
    onUpdateSet: (WorkoutSetEntity) -> Unit,
    onToggleComplete: (WorkoutSetEntity) -> Unit,
    onDeleteSet: (WorkoutSetEntity) -> Unit,
    onAddSet: () -> Unit
) {
    var editingNote by remember { mutableStateOf(false) }
    var noteDraft by remember(exercise?.personalNote) { mutableStateOf(exercise?.personalNote.orEmpty()) }
    val stripeColor = supersetGroup?.let { SUPERSET_COLORS[(it - 1) % SUPERSET_COLORS.size] }

    Surface(
        color = KiloColors.Card,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, stripeColor?.copy(alpha = 0.7f) ?: KiloColors.Border, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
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
                        Text(exercise?.name ?: "Упражнение", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = KiloColors.TextPrimary)
                    }
                    if (!exercise?.personalNote.isNullOrBlank() && !editingNote) {
                        Text("📌 ${exercise.personalNote}", fontSize = 12.sp, color = KiloColors.Amber, modifier = Modifier.padding(top = 2.dp))
                    }
                }
                IconButton(onClick = onToggleSuperset, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Link, "Суперсет", tint = stripeColor ?: KiloColors.TextMuted, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { editingNote = !editingNote }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.EditNote, "Заметка", tint = if (editingNote) KiloColors.Amber else KiloColors.TextMuted, modifier = Modifier.size(20.dp))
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

            // Table header
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("СЕТ", fontSize = 10.sp, color = KiloColors.TextMuted, modifier = Modifier.width(34.dp), textAlign = TextAlign.Center)
                Text("ПРОШЛЫЙ", fontSize = 10.sp, color = KiloColors.TextMuted, modifier = Modifier.width(66.dp), textAlign = TextAlign.Center)
                Text("КГ", fontSize = 10.sp, color = KiloColors.TextMuted, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                Text("ПОВТ", fontSize = 10.sp, color = KiloColors.TextMuted, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                Text("RIR", fontSize = 10.sp, color = KiloColors.TextMuted, modifier = Modifier.width(38.dp), textAlign = TextAlign.Center)
                Spacer(Modifier.width(38.dp))
            }

            sets.forEachIndexed { idx, ws ->
                val prev = prevSets.getOrNull(idx)
                SetRow(
                    set = ws,
                    index = idx + 1,
                    prevText = prev?.let { "${TrainingMath.formatWeight(it.weightKg)}×${it.reps}" } ?: "—",
                    onUpdate = onUpdateSet,
                    onToggleComplete = { onToggleComplete(ws) },
                    onDelete = { onDeleteSet(ws) }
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
    onUpdate: (WorkoutSetEntity) -> Unit,
    onToggleComplete: () -> Unit,
    onDelete: () -> Unit
) {
    var weightText by remember(set.id) { mutableStateOf(if (set.weightKg == 0.0) "" else TrainingMath.formatWeight(set.weightKg)) }
    var repsText by remember(set.id) { mutableStateOf(if (set.reps == 0) "" else set.reps.toString()) }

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
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Set type badge (tap cycles N -> W -> D -> F)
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

        // Previous workout ghost reference
        Text(
            text = prevText,
            fontSize = 11.sp,
            color = KiloColors.TextMuted,
            modifier = Modifier.width(64.dp),
            textAlign = TextAlign.Center
        )

        // Weight input
        CompactNumberBox(
            value = weightText,
            hint = "0",
            decimal = true,
            modifier = Modifier.weight(1f),
            onValueChange = { raw ->
                weightText = raw
                raw.replace(',', '.').toDoubleOrNull()?.let { onUpdate(set.copy(weightKg = it)) }
            }
        )

        // Reps input
        CompactNumberBox(
            value = repsText,
            hint = "0",
            decimal = false,
            modifier = Modifier.weight(1f),
            onValueChange = { raw ->
                repsText = raw
                raw.toIntOrNull()?.let { onUpdate(set.copy(reps = it)) }
            }
        )

        // RIR quick cycle button (— -> 0 -> 1 -> 2 -> 3 -> 4 -> —)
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

        // Complete button + PR badge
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

@Composable
private fun CompactNumberBox(
    value: String,
    hint: String,
    decimal: Boolean,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit
) {
    Box(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(KiloColors.Surface)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            cursorBrush = SolidColor(KiloColors.Crimson),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number
            ),
            textStyle = TextStyle(
                color = KiloColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            ),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                    if (value.isEmpty()) Text(hint, color = KiloColors.TextMuted, fontSize = 13.sp)
                    inner()
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ExercisePickerSheetContent(
    exercises: List<ExerciseEntity>,
    onPick: (ExerciseEntity) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(exercises, query) {
        if (query.isBlank()) exercises else exercises.filter { it.name.contains(query, ignoreCase = true) }
    }
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
        Text("Выбери упражнение", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Поиск...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
        )
        LazyColumn(modifier = Modifier.height(360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(filtered, key = { it.id }) { ex ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(KiloColors.Card)
                        .clickable { onPick(ex) }
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(ex.name, color = KiloColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(ex.equipment, color = KiloColors.TextMuted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun CreateTemplateDialog(
    exercises: List<ExerciseEntity>,
    defaultRestSec: Int,
    onDismiss: () -> Unit,
    onSave: (String, String, List<Long>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf(listOf<Long>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KiloColors.Card,
        title = { Text("Новый шаблон") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название (напр. Верх тела)") }, singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Описание") }, singleLine = true)
                Text("Упражнения (${picked.size}):", fontSize = 12.sp, color = KiloColors.TextSecondary)
                LazyColumn(modifier = Modifier.height(220.dp)) {
                    items(exercises, key = { it.id }) { ex ->
                        val checked = ex.id in picked
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { picked = if (checked) picked - ex.id else picked + ex.id }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { picked = if (checked) picked - ex.id else picked + ex.id },
                                colors = CheckboxDefaults.colors(checkedColor = KiloColors.Crimson)
                            )
                            Text(ex.name, fontSize = 13.sp, color = KiloColors.TextPrimary)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && picked.isNotEmpty(),
                onClick = { onSave(name.trim(), desc.trim(), picked) }
            ) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
