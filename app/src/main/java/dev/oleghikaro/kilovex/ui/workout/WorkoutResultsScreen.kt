package dev.oleghikaro.kilovex.ui.workout

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.ExerciseMuscleCrossRef
import dev.oleghikaro.kilovex.data.SeedData
import dev.oleghikaro.kilovex.data.WorkoutSessionEntity
import dev.oleghikaro.kilovex.data.WorkoutSetEntity
import dev.oleghikaro.kilovex.domain.MuscleIntensity
import dev.oleghikaro.kilovex.domain.TrainingMath
import dev.oleghikaro.kilovex.ui.components.Body3DView
import dev.oleghikaro.kilovex.ui.theme.KiloColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class SessionExerciseBioSummary(
    val exercise: ExerciseEntity,
    val setsCount: Int,
    val totalReps: Int,
    val bestWeightKg: Double,
    val bestReps: Int,
    val best1RmKg: Double,
    val totalVolumeKg: Double,
    val primaryMusclesRu: List<String>,
    val sets: List<WorkoutSetEntity> = emptyList()
)

data class WorkoutResultsData(
    val sessionId: Long,
    val sessionTitle: String,
    val startedAt: Long,
    val durationSec: Long,
    val totalVolumeKg: Double,
    val exerciseCount: Int,
    val workingSetsCount: Int,
    val totalReps: Int,
    val prCount: Int,
    val avgEffortPct: Int,
    val intensityTonsPerHour: Double,
    val muscleIntensities: Map<String, MuscleIntensity>,
    val muscleLoadMap: Map<String, Float>,
    val exerciseSummaries: List<SessionExerciseBioSummary>
) {
    companion object {
        fun fromSession(
            session: WorkoutSessionEntity,
            sets: List<WorkoutSetEntity>,
            exercisesById: Map<Long, ExerciseEntity>,
            muscleLinks: List<ExerciseMuscleCrossRef>
        ): WorkoutResultsData {
            val completed = sets.filter { it.isCompleted }
            val working = completed.filter { it.setType != "W" && it.reps > 0 }
            val load = TrainingMath.computeMuscleLoad(working, muscleLinks)
            val intensities = load.mapValues { (_, eff) -> TrainingMath.intensityForWorkoutSets(eff) }
            val volume = TrainingMath.computeSessionVolume(completed)
            // Clamp denominator to >= 60s so ultra-short test workouts don't display absurd t/h (e.g. 1080 t/h)
            val duration = session.durationSeconds.coerceAtLeast(60L)
            val hours = duration / 3600.0
            val tonsPerHour = if (hours > 0.0) (volume / 1000.0) / hours else 0.0
            val linksByEx = muscleLinks.groupBy { it.exerciseId }

            val summaries = completed.groupBy { it.exerciseId }.mapNotNull { (exId, exAllSets) ->
                val ex = exercisesById[exId] ?: return@mapNotNull null
                val sortedSets = exAllSets.sortedBy { it.setNumber }
                val exWorking = sortedSets.filter { it.setType != "W" && it.reps > 0 }
                val refSets = exWorking.ifEmpty { sortedSets }
                val best = refSets.maxByOrNull { TrainingMath.epley1RM(it.weightKg, it.reps) } ?: sortedSets.first()
                val primNames = linksByEx[exId].orEmpty()
                    .filter { it.role == "PRIMARY" }
                    .mapNotNull { SeedData.muscleNameMap[it.muscleId] }
                SessionExerciseBioSummary(
                    exercise = ex,
                    setsCount = exWorking.size.takeIf { it > 0 } ?: sortedSets.size,
                    totalReps = exWorking.sumOf { it.reps },
                    bestWeightKg = best.weightKg,
                    bestReps = best.reps,
                    best1RmKg = TrainingMath.epley1RM(best.weightKg, best.reps),
                    totalVolumeKg = sortedSets.sumOf { TrainingMath.computeSetVolume(it.weightKg, it.reps, it.setType) },
                    primaryMusclesRu = primNames,
                    sets = sortedSets
                )
            }

            return WorkoutResultsData(
                sessionId = session.id,
                sessionTitle = session.title,
                startedAt = session.startedAt,
                durationSec = session.durationSeconds,
                totalVolumeKg = volume,
                exerciseCount = summaries.size,
                workingSetsCount = working.size,
                totalReps = working.sumOf { it.reps },
                prCount = completed.count { it.isPR },
                avgEffortPct = TrainingMath.computeAvgEffortPercent(completed),
                intensityTonsPerHour = tonsPerHour,
                muscleIntensities = intensities,
                muscleLoadMap = load,
                exerciseSummaries = summaries
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkoutResultsScreen(
    data: WorkoutResultsData,
    onDone: () -> Unit,
    onAskAi: ((String) -> Unit)? = null,
    onDeleteSession: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var showConfirmDelete by remember { mutableStateOf(false) }
    var cameraCmd by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var cmdNonce by remember { mutableIntStateOf(0) }

    val dateStr = remember(data.startedAt) {
        DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.forLanguageTag("ru"))
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(data.startedAt))
    }

    val durationFmt = remember(data.durationSec) {
        val s = data.durationSec.coerceAtLeast(0L)
        String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
    }

    val tonnageValue = if (data.totalVolumeKg >= 1000.0) {
        String.format(Locale.US, "%.2f", data.totalVolumeKg / 1000.0)
    } else {
        TrainingMath.formatWeight(data.totalVolumeKg)
    }
    val tonnageLabel = if (data.totalVolumeKg >= 1000.0) "Тоннаж, т" else "Тоннаж, кг"

    val profileBreakdown = remember(data.exerciseSummaries) {
        val counts = linkedMapOf(
            "В растяжении" to 0,
            "В середине" to 0,
            "В сокращении" to 0,
            "Равномерно" to 0
        )
        for (item in data.exerciseSummaries) {
            val key = item.exercise.resistanceProfile.ifBlank { "Равномерно" }
            counts[key] = (counts[key] ?: 0) + item.setsCount
        }
        counts.filterValues { it > 0 }
    }

    val sortedMuscles = remember(data.muscleLoadMap) {
        data.muscleLoadMap.entries.sortedByDescending { it.value }
    }

    val phaseInsight = remember(profileBreakdown) {
        val total = profileBreakdown.values.sum().coerceAtLeast(1)
        val stretch = profileBreakdown["В растяжении"] ?: 0
        val peak = profileBreakdown["В сокращении"] ?: 0
        val mid = profileBreakdown["В середине"] ?: 0
        when {
            stretch.toFloat() / total >= 0.5f ->
                "Упор на работу в растяжении ($stretch из $total подх.) — мощный стимул для гипертрофии. Давай мышцам больше отдыха на восстановление."
            peak.toFloat() / total >= 0.5f ->
                "Много нагрузки в пиковом сокращении ($peak из $total подх.) — хорошо пробивает форму и связь мозг–мышца, в следующий раз добавь упражнение на растяжение."
            mid.toFloat() / total >= 0.5f ->
                "Основной объём пришёлся на середину амплитуды ($mid из $total подх.) — сбалансированная силовая нагрузка с низким риском для суставов."
            else ->
                "Сбалансированный профиль нагрузки: мышцы получили стимул и в растяжении, и в середине, и в пиковом сокращении."
        }
    }

    fun shareText(): String = buildString {
        appendLine("KiloVex · ${data.sessionTitle} ($dateStr)")
        appendLine("Длительность: $durationFmt")
        appendLine("$tonnageLabel: $tonnageValue | Интенсивность: ${String.format(Locale.US, "%.2f", data.intensityTonsPerHour)} т/ч")
        appendLine("Упражнений: ${data.exerciseCount} | Подходов: ${data.workingSetsCount} | Повторений: ${data.totalReps} | Усилие: ${data.avgEffortPct}%")
        if (data.prCount > 0) appendLine("Новые личные рекорды: ${data.prCount}")
        if (sortedMuscles.isNotEmpty()) {
            appendLine()
            appendLine("Задействованные мышцы: " + sortedMuscles.take(6).joinToString(", ") {
                SeedData.muscleNameMap[it.key] ?: it.key
            })
        }
        if (data.exerciseSummaries.isNotEmpty()) {
            appendLine()
            appendLine("Упражнения и подходы:")
            data.exerciseSummaries.forEach { s ->
                appendLine("• ${s.exercise.name} (${s.exercise.resistanceProfile.ifBlank { "Равномерно" }})")
                s.sets.forEach { ws ->
                    val typeTag = when (ws.setType) {
                        "W" -> "Р"
                        "D" -> "Д"
                        "F" -> "О"
                        else -> "#${ws.setNumber}"
                    }
                    val loadTxt = if (ws.weightKg > 0.0) {
                        "${TrainingMath.formatWeight(ws.weightKg)}×${ws.reps}"
                    } else {
                        "Свой вес × ${ws.reps}"
                    }
                    val rirTxt = ws.rir?.let { " · RIR $it" }.orEmpty()
                    val prTxt = if (ws.isPR) " · ЛР" else ""
                    appendLine("  $typeTag: $loadTxt$rirTxt$prTxt")
                }
            }
        }
    }

    if (showConfirmDelete && onDeleteSession != null) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            containerColor = KiloColors.Surface,
            title = { Text("Удалить тренировку?", color = Color.White) },
            text = {
                Text(
                    "«${data.sessionTitle}» ($dateStr) и все её подходы будут удалены без возможности восстановления.",
                    color = KiloColors.TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showConfirmDelete = false
                    onDeleteSession()
                }) {
                    Text("Удалить", color = KiloColors.Crimson, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) {
                    Text("Отмена", color = KiloColors.TextSecondary)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KiloColors.AmoledBlack)
    ) {
        // Top header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A0D14))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(onClick = onDone) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", tint = Color.White)
                }
                Column {
                    Text("Результаты тренировки", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("${data.sessionTitle} · $dateStr", fontSize = 11.sp, color = KiloColors.TextMuted)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onDeleteSession != null) {
                    IconButton(onClick = { showConfirmDelete = true }) {
                        Icon(Icons.Default.DeleteOutline, "Удалить тренировку", tint = KiloColors.Crimson.copy(alpha = 0.85f))
                    }
                }
                Text(
                    "Готово",
                    color = KiloColors.Crimson,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onDone() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(KiloColors.Hairline))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 2-column GymUp-inspired tabular Metrics Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile("Длительность", durationFmt, Color.White, Modifier.weight(1f))
                        MetricTile(tonnageLabel, tonnageValue, KiloColors.Ember, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile(
                            "Интенсивность, т/ч",
                            String.format(Locale.US, "%.2f", data.intensityTonsPerHour),
                            Color.White,
                            Modifier.weight(1f)
                        )
                        MetricTile("Усилие, %", "${data.avgEffortPct}%", Color(0xFF56D8F8), Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile("Упражнений", data.exerciseCount.toString(), Color.White, Modifier.weight(1f))
                        MetricTile("Подходов", data.workingSetsCount.toString(), Color.White, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MetricTile("Повторений", data.totalReps.toString(), Color.White, Modifier.weight(1f))
                        MetricTile(
                            "Рекорды (ЛР)",
                            data.prCount.toString(),
                            if (data.prCount > 0) KiloColors.Amber else KiloColors.TextMuted,
                            Modifier.weight(1f)
                        )
                    }
                }
            }

            // Share button + local saved badge
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText())
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, "Поделиться результатами"))
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Share, null, modifier = Modifier.size(16.dp), tint = KiloColors.Ember)
                        Spacer(Modifier.width(8.dp))
                        Text("ПОДЕЛИТЬСЯ РЕЗУЛЬТАТАМИ", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = KiloColors.Ember)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, null, tint = KiloColors.Mint, modifier = Modifier.size(15.dp))
                        Text("Тренировка сохранена локально на устройстве", fontSize = 12.sp, color = KiloColors.TextMuted)
                    }
                }
            }

            // Worked muscles 3D preview
            item {
                Surface(
                    color = KiloColors.Card,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(18.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Схема задействованных мышц", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(290.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
                        ) {
                            Body3DView(
                                intensities = data.muscleIntensities,
                                selectedGroupId = null,
                                isolateMode = false,
                                selectWholeGroup = false,
                                allowParentVerticalScroll = true,
                                cameraCommand = cameraCmd,
                                onMuscleTapped = {},
                                onMuscleCleared = {},
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xB80E121B))
                                    .border(1.dp, KiloColors.Hairline, CircleShape)
                                    .clickable {
                                        cmdNonce++
                                        cameraCmd = "flip" to cmdNonce
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Sync, "Повернуть на 180°", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }

                        if (sortedMuscles.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                sortedMuscles.forEach { (mId, eff) ->
                                    val intensity = TrainingMath.intensityForWorkoutSets(eff)
                                    val chipColor = when (intensity) {
                                        MuscleIntensity.HIGH -> KiloColors.Crimson
                                        MuscleIntensity.MEDIUM -> KiloColors.Ember
                                        MuscleIntensity.LOW -> KiloColors.Amber
                                        MuscleIntensity.NONE -> KiloColors.TextMuted
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(chipColor.copy(alpha = 0.16f))
                                            .border(1.dp, chipColor.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            "${SeedData.muscleNameMap[mId] ?: mId} · ${String.format(Locale.US, "%.1f", eff)}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = chipColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Biomechanics Section ("что, как и для чего")
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Биомеханика тренировки",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Что, как и для чего было сделано сегодня",
                        fontSize = 12.sp,
                        color = KiloColors.TextSecondary
                    )
                }
            }

            // Resistance profile balance card
            if (profileBreakdown.isNotEmpty()) {
                item {
                    val totalSets = profileBreakdown.values.sum().coerceAtLeast(1)
                    Surface(
                        color = KiloColors.Card,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("ПРОФИЛЬ НАГРУЗКИ ПО ФАЗАМ", style = KiloColors.SectionCaps)

                            // Proportional bar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(KiloColors.CardElevated)
                            ) {
                                profileBreakdown.forEach { (label, count) ->
                                    Box(
                                        modifier = Modifier
                                            .weight(count.toFloat() / totalSets.toFloat())
                                            .fillMaxSize()
                                            .background(profileColor(label))
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                profileBreakdown.forEach { (label, count) ->
                                    val c = profileColor(label)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(c))
                                        Text("$label: $count подх.", fontSize = 12.sp, color = KiloColors.TextPrimary)
                                    }
                                }
                            }

                            Text(phaseInsight, fontSize = 12.sp, color = KiloColors.TextSecondary)
                        }
                    }
                }
            }

            // Per-exercise biomechanics breakdown cards
            items(data.exerciseSummaries, key = { it.exercise.id }) { summary ->
                val ex = summary.exercise
                val pColor = profileColor(ex.resistanceProfile)
                Surface(
                    color = KiloColors.Card,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(16.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ex.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Color.White)
                                val bestLabel = if (summary.bestWeightKg > 0.0) {
                                    "${TrainingMath.formatWeight(summary.bestWeightKg)}×${summary.bestReps}"
                                } else {
                                    "Свой вес × ${summary.bestReps}"
                                }
                                Text(
                                    "Тоннаж ${TrainingMath.formatWeight(summary.totalVolumeKg)} кг" +
                                        (if (summary.best1RmKg > 0.0) " · 1ПМ ${TrainingMath.formatWeight(summary.best1RmKg)} кг" else "") +
                                        " · лучш. $bestLabel",
                                    fontSize = 12.sp,
                                    color = KiloColors.TextMuted
                                )
                            }
                            if (ex.resistanceProfile.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(pColor.copy(alpha = 0.16f))
                                        .border(1.dp, pColor.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(ex.resistanceProfile, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = pColor)
                                }
                            }
                        }

                        if (summary.sets.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(KiloColors.CardElevated)
                                    .border(1.dp, KiloColors.Hairline, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                summary.sets.forEach { ws ->
                                    val (badge, badgeColor) = when (ws.setType) {
                                        "W" -> "Р" to KiloColors.Amber
                                        "D" -> "Д" to KiloColors.Sky
                                        "F" -> "О" to KiloColors.Crimson
                                        else -> "#${ws.setNumber}" to KiloColors.TextSecondary
                                    }
                                    val loadTxt = if (ws.weightKg > 0.0) {
                                        "${TrainingMath.formatWeight(ws.weightKg)} кг × ${ws.reps}"
                                    } else {
                                        "Свой вес × ${ws.reps}"
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(badgeColor.copy(alpha = 0.16f))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(badge, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = badgeColor)
                                            }
                                            Text(
                                                loadTxt,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (ws.setType == "W") KiloColors.TextSecondary else Color.White
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            ws.rir?.let {
                                                Text("RIR $it", fontSize = 11.sp, color = KiloColors.TextMuted)
                                            }
                                            if (ws.isPR) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(5.dp))
                                                        .background(KiloColors.Mint.copy(alpha = 0.18f))
                                                        .padding(horizontal = 6.dp, vertical = 1.dp)
                                                ) {
                                                    Text("ЛР", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = KiloColors.Mint)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (ex.biomechanicsJoint.isNotBlank()) {
                            Text("Что и как работало", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = KiloColors.TextMuted)
                            Text(ex.biomechanicsJoint, fontSize = 13.sp, color = KiloColors.TextPrimary)
                        }

                        val whyText = buildString {
                            if (summary.primaryMusclesRu.isNotEmpty()) {
                                append("Цель: ${summary.primaryMusclesRu.joinToString(", ")}. ")
                            }
                            if (ex.biomechanicsAngles.isNotBlank()) {
                                append(ex.biomechanicsAngles)
                            }
                        }
                        if (whyText.isNotBlank()) {
                            Text("Для чего это упражнение", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = KiloColors.TextMuted, modifier = Modifier.padding(top = 2.dp))
                            Text(whyText, fontSize = 12.sp, color = KiloColors.TextSecondary)
                        }
                    }
                }
            }

            // Bottom AI deep-dive + Done buttons
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp, bottom = 18.dp)) {
                    if (onAskAi != null) {
                        val prompt = buildString {
                            append("Разбери биомеханику моей тренировки «${data.sessionTitle}» ($dateStr): ")
                            append("${data.exerciseCount} упр., ${data.workingSetsCount} подх., тоннаж ${tonnageValue} ${if (data.totalVolumeKg >= 1000) "т" else "кг"}. ")
                            append("Упражнения: ")
                            append(data.exerciseSummaries.joinToString("; ") {
                                "${it.exercise.name} (${it.setsCount} подх., лучш. ${TrainingMath.formatWeight(it.bestWeightKg)}×${it.bestReps}, профиль: ${it.exercise.resistanceProfile.ifBlank { "равномерно" }})"
                            })
                            append(". Объясни простым языком: что сработало отлично, какие углы или профили сопротивления упущены и что добавить в следующую сессию.")
                        }
                        OutlinedButton(
                            onClick = { onAskAi(prompt) },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Разобрать тренировку с ИИ-тренером →", fontSize = 13.sp)
                        }
                    }
                    Button(
                        onClick = onDone,
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF07090D))
                    ) {
                        Text("Готово", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = LocalContentColor.current)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = KiloColors.Card,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(label, fontSize = 11.sp, color = KiloColors.TextMuted, maxLines = 1)
            Text(
                value,
                style = TextStyle(
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = valueColor,
                    fontFeatureSettings = "tnum",
                    textAlign = TextAlign.Center
                ),
                maxLines = 1
            )
        }
    }
}

private fun profileColor(profile: String): Color = when (profile) {
    "В растяжении" -> KiloColors.Crimson
    "В середине" -> KiloColors.Ember
    "В сокращении" -> KiloColors.Amber
    else -> KiloColors.Sky
}
