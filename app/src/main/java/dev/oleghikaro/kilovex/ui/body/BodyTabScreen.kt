package dev.oleghikaro.kilovex.ui.body

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.oleghikaro.kilovex.AppGraph
import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.domain.MuscleIntensity
import dev.oleghikaro.kilovex.domain.TrainingMath
import dev.oleghikaro.kilovex.ui.components.Body3DView
import dev.oleghikaro.kilovex.ui.components.ChartPoint
import dev.oleghikaro.kilovex.ui.components.ExerciseDetailSheet
import dev.oleghikaro.kilovex.ui.components.MuscleExercisesSheetContent
import dev.oleghikaro.kilovex.ui.components.TappedMuscle3D
import dev.oleghikaro.kilovex.ui.stats.StatsScreen
import dev.oleghikaro.kilovex.ui.theme.KiloColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val CYAN_ACCENT = Color(0xFF00E5FF)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BodyTabScreen(
    graph: AppGraph,
    onAskAi: (String) -> Unit = {},
    onAddExerciseToWorkout: (ExerciseEntity, String) -> Unit = { _, _ -> }
) {
    val scope = rememberCoroutineScope()
    var subTab by remember { mutableStateOf("MAP") } // MAP | STATS

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF05070B))
    ) {
        // Top segmented switcher: Карта мышц | Прогресс
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF090C12))
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(KiloColors.Card)
                    .border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
                    .padding(3.dp)
            ) {
                listOf("MAP" to "Карта мышц", "STATS" to "Прогресс").forEach { (key, label) ->
                    val sel = subTab == key
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (sel) KiloColors.CardElevated else Color.Transparent)
                            .clickable { subTab = key }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            fontSize = 13.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) Color.White else KiloColors.TextMuted
                        )
                    }
                }
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(KiloColors.Hairline))

        if (subTab == "STATS") {
            StatsScreen(
                graph = graph,
                onAskAi = onAskAi,
                showCalendar = false,
                showTitle = false
            )
            return@Column
        }

        // === DEDICATED 3D BODY MAP ===
        val completedSessions by graph.db.workoutDao().observeCompletedSessions().collectAsState(initial = emptyList())
        val allSets by graph.db.workoutDao().observeAllSets().collectAsState(initial = emptyList())
        val exercises by graph.db.exerciseDao().observeAllExercises().collectAsState(initial = emptyList())
        val muscleLinks by graph.db.exerciseDao().observeAllMuscleLinks().collectAsState(initial = emptyList())

        var heatmapMode by remember { mutableStateOf("WEEK") } // WEEK | LAST
        var tappedMuscle by remember { mutableStateOf<TappedMuscle3D?>(null) }
        var isolateMode by remember { mutableStateOf(false) }
        var selectWholeGroup by remember { mutableStateOf(false) }
        var cameraCommand by remember { mutableStateOf<Pair<String, Int>?>(null) }
        var camNonce by remember { mutableIntStateOf(0) }
        var showMuscleExercisesSheet by remember { mutableStateOf(false) }
        var isolationOnlySheet by remember { mutableStateOf(false) }
        var detailExercise by remember { mutableStateOf<ExerciseEntity?>(null) }

        val weekAgoMs = remember { System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000 }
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

        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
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

            // Soft bottom fade
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(52.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF05070B))))
            )

            // Top HUD: Loaded count pill + 7д | Крайняя toggle
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0x990D121D))
                        .border(1.dp, KiloColors.Hairline, RoundedCornerShape(20.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        "$loadedCount / 18 мышц",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (loadedCount > 0) KiloColors.Mint else KiloColors.TextSecondary
                    )
                }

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
                                .padding(horizontal = 11.dp, vertical = 5.dp)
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

            // Right-edge fixed view controls (ONLY 180° flip + Isolate when muscle tapped; NO reset button)
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xAA0D121D))
                        .border(1.dp, KiloColors.Hairline, CircleShape)
                        .clickable { camNonce++; cameraCommand = "flip" to camNonce },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Sync, "Повернуть 180°", tint = Color.White, modifier = Modifier.size(20.dp))
                }
                if (tappedMuscle != null) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (isolateMode) CYAN_ACCENT.copy(alpha = 0.25f) else Color(0xAA0D121D))
                            .border(1.dp, if (isolateMode) CYAN_ACCENT else KiloColors.Hairline, CircleShape)
                            .clickable { isolateMode = !isolateMode },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.CenterFocusStrong,
                            "Изолировать",
                            tint = if (isolateMode) CYAN_ACCENT else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Bottom legend (when no muscle selected)
            if (tappedMuscle == null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(Color(0xFFFF2A55), "Сильно")
                    LegendDot(Color(0xFFFF6D00), "Средне")
                    LegendDot(Color(0xFFFFB800), "Слабо")
                }
            }

            // Frosted Muscle Inspector Popover
            androidx.compose.animation.AnimatedVisibility(
                visible = tappedMuscle != null,
                enter = fadeIn() + scaleIn(initialScale = 0.94f),
                exit = fadeOut() + scaleOut(targetScale = 0.94f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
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
                        color = Color(0xE8111622),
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
                                    Text(m.nameRu, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                                    if (m.funcRu.isNotBlank()) {
                                        Text(m.funcRu, fontSize = 11.sp, color = CYAN_ACCENT.copy(alpha = 0.88f), maxLines = 2)
                                    }
                                }
                                IconButton(
                                    onClick = { tappedMuscle = null; isolateMode = false },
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
                                val primaryCount = remember(m.groupId, muscleLinks) {
                                    muscleLinks.filter { it.muscleId == m.groupId && it.role == "PRIMARY" }.map { it.exerciseId }.distinct().size
                                }
                                val count = remember(m.groupId, muscleLinks) {
                                    muscleLinks.filter { it.muscleId == m.groupId }.map { it.exerciseId }.distinct().size
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(CYAN_ACCENT.copy(alpha = 0.16f))
                                        .border(1.dp, CYAN_ACCENT.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                        .clickable {
                                            isolationOnlySheet = true
                                            showMuscleExercisesSheet = true
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "Изоляция ($primaryCount)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = CYAN_ACCENT
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color.White)
                                        .clickable {
                                            isolationOnlySheet = false
                                            showMuscleExercisesSheet = true
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "Все упр. ($count)",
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

        if (showMuscleExercisesSheet && tappedMuscle != null) {
            val tm = tappedMuscle!!
            val exById = remember(exercises) { exercises.associateBy { it.id } }
            val roleOrder = mapOf("PRIMARY" to 0, "SECONDARY" to 1, "STABILIZER" to 2)
            val listForMuscle = remember(tm.groupId, muscleLinks, exById, isolationOnlySheet) {
                if (isolationOnlySheet) {
                    // Prioritize pure isolation (single primary muscle & fewest secondary muscles)
                    val primaryCountsByEx = muscleLinks.filter { it.role == "PRIMARY" }.groupingBy { it.exerciseId }.eachCount()
                    val secCountsByEx = muscleLinks.filter { it.role == "SECONDARY" }.groupingBy { it.exerciseId }.eachCount()
                    muscleLinks
                        .filter { it.muscleId == tm.groupId && it.role == "PRIMARY" }
                        .mapNotNull { ref -> exById[ref.exerciseId]?.let { it to ref.role } }
                        .sortedWith(compareBy({ primaryCountsByEx[it.first.id] ?: 1 }, { secCountsByEx[it.first.id] ?: 0 }, { it.first.name }))
                } else {
                    muscleLinks
                        .filter { it.muscleId == tm.groupId }
                        .mapNotNull { ref -> exById[ref.exerciseId]?.let { it to ref.role } }
                        .sortedBy { roleOrder[it.second] ?: 3 }
                }
            }
            ModalBottomSheet(
                onDismissRequest = { showMuscleExercisesSheet = false },
                containerColor = KiloColors.Surface
            ) {
                MuscleExercisesSheetContent(
                    muscleNameRu = if (isolationOnlySheet) "Изоляция: ${tm.nameRu}" else tm.nameRu,
                    funcRu = tm.funcRu,
                    effectiveSets = muscleLoad[tm.groupId] ?: 0f,
                    exercisesWithRole = listForMuscle,
                    subtitleOverride = if (isolationOnlySheet) "${listForMuscle.size} прицельных упр. · жми «+», чтобы добавить в треню" else null,
                    onPickExercise = { ex ->
                        showMuscleExercisesSheet = false
                        detailExercise = ex
                    },
                    onAddToWorkout = { ex ->
                        showMuscleExercisesSheet = false
                        onAddExerciseToWorkout(ex, tm.nameRu)
                    }
                )
            }
        }

        detailExercise?.let { ex ->
            val exLinks = muscleLinks.filter { it.exerciseId == ex.id }
            val sessionStarts = completedSessions.associate { it.id to it.startedAt }
            val fmt = DateTimeFormatter.ofPattern("dd.MM").withZone(ZoneId.systemDefault())
            val progressPts = allSets
                .filter { it.exerciseId == ex.id && it.isCompleted && it.setType != "W" && it.sessionId in sessionStarts }
                .groupBy { it.sessionId }
                .mapNotNull { (sId, setsList) ->
                    val ts = sessionStarts[sId] ?: return@mapNotNull null
                    ts to setsList.maxOf { TrainingMath.epley1RM(it.weightKg, it.reps) }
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
                        scope.launch { graph.db.exerciseDao().updatePersonalNote(ex.id, note) }
                        detailExercise = ex.copy(personalNote = note)
                    },
                    onAskAiBiomechanics = { target ->
                        detailExercise = null
                        onAskAi("Объясни биомеханику упражнения «${target.name}» простым языком: какие суставы работают, где пик нагрузки, как подстроить углы и какие частые ошибки мешают росту.")
                    },
                    allExercises = exercises,
                    allMuscleLinks = muscleLinks,
                    onSelectAnalog = { detailExercise = it }
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(color))
        Text(label, fontSize = 11.sp, color = KiloColors.TextSecondary)
    }
}
