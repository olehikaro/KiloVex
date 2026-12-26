package dev.oleghikaro.kilovex.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.ExerciseMuscleCrossRef
import dev.oleghikaro.kilovex.data.TemplateExerciseEntity
import dev.oleghikaro.kilovex.data.WorkoutTemplateEntity
import dev.oleghikaro.kilovex.domain.TrainingMath
import dev.oleghikaro.kilovex.ui.components.CategorizedExercisePicker
import dev.oleghikaro.kilovex.ui.components.ExerciseThumb
import dev.oleghikaro.kilovex.ui.theme.KiloColors

data class PlannedExerciseDraft(
    val exerciseId: Long,
    val targetSets: Int = 3,
    val targetRepsMin: Int = 8,
    val targetRepsMax: Int = 12,
    val restSeconds: Int = 90,
    val targetWeightKg: Double = 0.0
)

data class DayDraft(
    val existingTemplateId: Long? = null,
    val name: String = "",
    val description: String = "",
    val exercises: List<PlannedExerciseDraft> = emptyList()
)

sealed class ProgramBuilderTarget {
    data object New : ProgramBuilderTarget()
    data class EditProgram(val programName: String) : ProgramBuilderTarget()
    data class EditSingle(val template: WorkoutTemplateEntity) : ProgramBuilderTarget()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramBuilderScreen(
    target: ProgramBuilderTarget,
    templates: List<WorkoutTemplateEntity>,
    allTemplateItems: List<TemplateExerciseEntity>,
    exercises: List<ExerciseEntity>,
    muscleLinks: List<ExerciseMuscleCrossRef>,
    defaultRestSec: Int,
    onBack: () -> Unit,
    onSave: (
        programName: String,
        deletedTemplateIds: List<Long>,
        days: List<DayDraft>
    ) -> Unit
) {
    val exById = remember(exercises) { exercises.associateBy { it.id } }

    val initialData = remember(target) {
        when (target) {
            is ProgramBuilderTarget.New -> "" to listOf(DayDraft(name = "День 1"))
            is ProgramBuilderTarget.EditSingle -> {
                val t = target.template
                val items = allTemplateItems
                    .filter { it.templateId == t.id }
                    .sortedBy { it.sortOrder }
                    .map {
                        PlannedExerciseDraft(
                            it.exerciseId, it.targetSets, it.targetRepsMin, it.targetRepsMax, it.restSeconds, it.targetWeightKg
                        )
                    }
                t.programName to listOf(DayDraft(t.id, t.name, t.description, items))
            }
            is ProgramBuilderTarget.EditProgram -> {
                val progTemplates = templates
                    .filter { it.programName == target.programName }
                    .sortedWith(compareBy({ it.dayOrder }, { it.id }))
                val drafts = progTemplates.map { t ->
                    val items = allTemplateItems
                        .filter { it.templateId == t.id }
                        .sortedBy { it.sortOrder }
                        .map {
                            PlannedExerciseDraft(
                                it.exerciseId, it.targetSets, it.targetRepsMin, it.targetRepsMax, it.restSeconds, it.targetWeightKg
                            )
                        }
                    DayDraft(t.id, t.name, t.description, items)
                }.ifEmpty { listOf(DayDraft(name = "День 1")) }
                target.programName to drafts
            }
        }
    }

    val originalIds = remember(initialData) {
        initialData.second.mapNotNull { it.existingTemplateId }.toSet()
    }

    var programName by remember { mutableStateOf(initialData.first) }
    val days = remember { mutableStateListOf<DayDraft>().apply { addAll(initialData.second) } }
    var activeDayIdx by remember { mutableIntStateOf(0) }
    var showPicker by remember { mutableStateOf(false) }

    val safeIdx = activeDayIdx.coerceIn(0, (days.size - 1).coerceAtLeast(0))
    val currentDay = days[safeIdx]
    val nonEmptyDays = days.filter { it.exercises.isNotEmpty() }
    val canSave = nonEmptyDays.isNotEmpty()

    fun updateCurrentDay(transform: (DayDraft) -> DayDraft) {
        days[safeIdx] = transform(days[safeIdx])
    }

    fun doSave() {
        if (nonEmptyDays.isEmpty()) return
        val normalizedDays = nonEmptyDays.mapIndexed { idx, d ->
            if (d.name.isBlank()) d.copy(name = "День ${idx + 1}") else d
        }
        val keptIds = normalizedDays.mapNotNull { it.existingTemplateId }.toSet()
        val deletedIds = (originalIds - keptIds).toList()
        val finalProgName = when {
            programName.isNotBlank() -> programName.trim()
            normalizedDays.size >= 2 -> "Моя программа"
            else -> ""
        }
        onSave(finalProgName, deletedIds, normalizedDays)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KiloColors.AmoledBlack)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A0D14))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", tint = Color.White)
                }
                Text(
                    when (target) {
                        is ProgramBuilderTarget.New -> "Новая программа / план"
                        is ProgramBuilderTarget.EditProgram -> "Редактировать программу"
                        is ProgramBuilderTarget.EditSingle -> "Редактировать план"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                "Сохранить",
                color = if (canSave) KiloColors.Crimson else KiloColors.TextMuted,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = canSave) { doSave() }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(KiloColors.Hairline))

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Program name
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("ПРОГРАММА (СЕРИЯ ДНЕЙ)", style = KiloColors.SectionCaps)
                    OutlinedTextField(
                        value = programName,
                        onValueChange = { programName = it },
                        placeholder = { Text("Напр. PPL 3 дня (необязательно для 1 плана)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Day Tabs Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    days.forEachIndexed { idx, d ->
                        val active = idx == safeIdx
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) Color(0xFF232B3B) else KiloColors.Card)
                                .border(
                                    1.dp,
                                    if (active) KiloColors.Crimson.copy(alpha = 0.7f) else KiloColors.Hairline,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { activeDayIdx = idx }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                d.name.ifBlank { "День ${idx + 1}" },
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) Color.White else KiloColors.TextSecondary,
                                maxLines = 1
                            )
                            if (days.size > 1) {
                                Icon(
                                    Icons.Default.Close,
                                    "Удалить день",
                                    tint = KiloColors.TextMuted,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable {
                                            days.removeAt(idx)
                                            activeDayIdx = activeDayIdx.coerceAtMost(days.size - 1)
                                        }
                                )
                            }
                        }
                    }

                    // + Add Day chip
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(KiloColors.CardElevated)
                            .border(1.dp, KiloColors.Hairline, RoundedCornerShape(12.dp))
                            .clickable {
                                days.add(DayDraft(name = "День ${days.size + 1}"))
                                activeDayIdx = days.lastIndex
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text("День", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
                }
            }

            // Reorder days row (only when >1 day)
            if (days.size > 1) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "День ${safeIdx + 1} из ${days.size} в цикле программы",
                            fontSize = 12.sp,
                            color = KiloColors.TextMuted
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(KiloColors.Card)
                                    .border(1.dp, KiloColors.Hairline, CircleShape)
                                    .clickable(enabled = safeIdx > 0) {
                                        val tmp = days[safeIdx - 1]
                                        days[safeIdx - 1] = days[safeIdx]
                                        days[safeIdx] = tmp
                                        activeDayIdx = safeIdx - 1
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    "Раньше",
                                    tint = if (safeIdx > 0) Color.White else KiloColors.TextMuted.copy(alpha = 0.4f),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(KiloColors.Card)
                                    .border(1.dp, KiloColors.Hairline, CircleShape)
                                    .clickable(enabled = safeIdx < days.lastIndex) {
                                        val tmp = days[safeIdx + 1]
                                        days[safeIdx + 1] = days[safeIdx]
                                        days[safeIdx] = tmp
                                        activeDayIdx = safeIdx + 1
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowForward,
                                    "Позже",
                                    tint = if (safeIdx < days.lastIndex) Color.White else KiloColors.TextMuted.copy(alpha = 0.4f),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Active Day details
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = currentDay.name,
                        onValueChange = { v -> updateCurrentDay { it.copy(name = v) } },
                        label = { Text("Название плана (напр. Грудь и трицепс)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = currentDay.description,
                        onValueChange = { v -> updateCurrentDay { it.copy(description = v) } },
                        label = { Text("Заметка (необязательно)") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "УПРАЖНЕНИЯ (${currentDay.exercises.size})",
                        style = KiloColors.SectionCaps
                    )
                    Text(
                        "${currentDay.exercises.sumOf { it.targetSets }} подх.",
                        fontSize = 12.sp,
                        color = KiloColors.TextMuted
                    )
                }
            }

            if (currentDay.exercises.isEmpty()) {
                item {
                    Surface(
                        color = KiloColors.Card,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("В этом дне пока нет упражнений", fontWeight = FontWeight.SemiBold, color = Color.White)
                            Text("Нажми кнопку ниже, чтобы выбрать по категориям мышц", fontSize = 12.sp, color = KiloColors.TextMuted)
                        }
                    }
                }
            } else {
                itemsIndexed(currentDay.exercises, key = { i, item -> "${safeIdx}_${i}_${item.exerciseId}" }) { idx, item ->
                    val ex = exById[item.exerciseId]
                    PlannedExerciseRow(
                        index = idx + 1,
                        exercise = ex,
                        targetSets = item.targetSets,
                        canMoveUp = idx > 0,
                        canMoveDown = idx < currentDay.exercises.lastIndex,
                        onMoveUp = {
                            updateCurrentDay { d ->
                                val m = d.exercises.toMutableList()
                                val t = m[idx - 1]; m[idx - 1] = m[idx]; m[idx] = t
                                d.copy(exercises = m)
                            }
                        },
                        onMoveDown = {
                            updateCurrentDay { d ->
                                val m = d.exercises.toMutableList()
                                val t = m[idx + 1]; m[idx + 1] = m[idx]; m[idx] = t
                                d.copy(exercises = m)
                            }
                        },
                        onChangeSets = { delta ->
                            updateCurrentDay { d ->
                                val m = d.exercises.toMutableList()
                                m[idx] = item.copy(targetSets = (item.targetSets + delta).coerceIn(1, 10))
                                d.copy(exercises = m)
                            }
                        },
                        targetWeightKg = item.targetWeightKg,
                        onChangeWeight = { newW ->
                            updateCurrentDay { d ->
                                val m = d.exercises.toMutableList()
                                m[idx] = item.copy(targetWeightKg = newW)
                                d.copy(exercises = m)
                            }
                        },
                        onRemove = {
                            updateCurrentDay { d ->
                                val m = d.exercises.toMutableList()
                                m.removeAt(idx)
                                d.copy(exercises = m)
                            }
                        }
                    )
                }
            }

            item {
                FilledTonalButton(
                    onClick = { showPicker = true },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Добавить упражнения по категориям", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Bottom sticky Save bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A0D14))
                .border(1.dp, KiloColors.Hairline)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Button(
                enabled = canSave,
                onClick = ::doSave,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF07090D))
            ) {
                Text(
                    if (nonEmptyDays.size >= 2) "Сохранить программу (${nonEmptyDays.size} дн.)" else "Сохранить план",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = LocalContentColor.current
                )
            }
        }
    }

    if (showPicker) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPicker = false },
            sheetState = sheetState,
            containerColor = KiloColors.Surface
        ) {
            CategorizedExercisePicker(
                exercises = exercises,
                muscleLinks = muscleLinks,
                selectedIds = currentDay.exercises.map { it.exerciseId },
                multiSelect = true,
                title = "Упражнения · ${currentDay.name.ifBlank { "День ${safeIdx + 1}" }}",
                onToggleExercise = { ex ->
                    updateCurrentDay { d ->
                        val exists = d.exercises.any { it.exerciseId == ex.id }
                        if (exists) {
                            d.copy(exercises = d.exercises.filterNot { it.exerciseId == ex.id })
                        } else {
                            d.copy(exercises = d.exercises + PlannedExerciseDraft(ex.id, targetSets = 3, restSeconds = defaultRestSec))
                        }
                    }
                },
                onDone = { showPicker = false }
            )
        }
    }
}

@Composable
fun PlannedExerciseRow(
    index: Int,
    exercise: ExerciseEntity?,
    targetSets: Int,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onChangeSets: (Int) -> Unit,
    onRemove: () -> Unit,
    showReorderArrows: Boolean = true,
    targetWeightKg: Double = 0.0,
    onChangeWeight: ((Double) -> Unit)? = null
) {
    var editingWeight by remember { mutableStateOf(false) }
    if (editingWeight && onChangeWeight != null) {
        val maxW = TrainingMath.maxRealisticWeightKg(exercise?.name.orEmpty(), exercise?.equipment.orEmpty())
        var wDraft by remember(targetWeightKg) {
            mutableStateOf(if (targetWeightKg > 0.0) TrainingMath.formatWeight(targetWeightKg) else "")
        }
        AlertDialog(
            onDismissRequest = { editingWeight = false },
            containerColor = KiloColors.Surface,
            title = { Text("Целевой вес, кг", color = Color.White, fontSize = 16.sp) },
            text = {
                OutlinedTextField(
                    value = wDraft,
                    onValueChange = { wDraft = it.replace(',', '.') },
                    placeholder = { Text("0 — подставить из прошлых тренировок", fontSize = 12.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val parsed = wDraft.trim().toDoubleOrNull() ?: 0.0
                    onChangeWeight(TrainingMath.sanitizeWeight(parsed, maxW))
                    editingWeight = false
                }) {
                    Text("Сохранить", color = KiloColors.Mint, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingWeight = false }) {
                    Text("Отмена", color = KiloColors.TextSecondary)
                }
            }
        )
    }
    Surface(
        color = KiloColors.Card,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                index.toString(),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = KiloColors.TextMuted,
                modifier = Modifier.width(18.dp)
            )
            ExerciseThumb(exercise?.imageUrlsCsv.orEmpty(), exercise?.name.orEmpty(), size = 44.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    exercise?.name ?: "Упражнение",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 2
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(KiloColors.CardElevated)
                            .border(1.dp, KiloColors.Hairline, RoundedCornerShape(8.dp)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clickable { onChangeSets(-1) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Remove, null, tint = KiloColors.TextSecondary, modifier = Modifier.size(14.dp))
                        }
                        Text(
                            "$targetSets подх",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clickable { onChangeSets(1) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Add, null, tint = KiloColors.TextSecondary, modifier = Modifier.size(14.dp))
                        }
                    }
                    if (targetWeightKg > 0.0 || onChangeWeight != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    if (targetWeightKg > 0.0) KiloColors.Sky.copy(alpha = 0.14f) else KiloColors.CardElevated
                                )
                                .border(
                                    1.dp,
                                    if (targetWeightKg > 0.0) KiloColors.Sky.copy(alpha = 0.4f) else KiloColors.Hairline,
                                    RoundedCornerShape(7.dp)
                                )
                                .clickable(enabled = onChangeWeight != null) { editingWeight = true }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Text(
                                if (targetWeightKg > 0.0) "${TrainingMath.formatWeight(targetWeightKg)} кг" else "+ вес",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (targetWeightKg > 0.0) KiloColors.Sky else KiloColors.TextMuted,
                                maxLines = 1
                            )
                        }
                    }
                    if (!exercise?.resistanceProfile.isNullOrBlank()) {
                        Text(exercise.resistanceProfile, fontSize = 10.sp, color = Color(0xFF56D8F8), maxLines = 1)
                    }
                }
            }

            if (showReorderArrows) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.ArrowUpward,
                        "Выше",
                        tint = if (canMoveUp) Color.White else KiloColors.TextMuted.copy(alpha = 0.25f),
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .clickable(enabled = canMoveUp) { onMoveUp() }
                            .padding(2.dp)
                    )
                    Icon(
                        Icons.Default.ArrowDownward,
                        "Ниже",
                        tint = if (canMoveDown) Color.White else KiloColors.TextMuted.copy(alpha = 0.25f),
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .clickable(enabled = canMoveDown) { onMoveDown() }
                            .padding(2.dp)
                    )
                }
            }
            Icon(
                Icons.Default.Close,
                "Убрать",
                tint = KiloColors.Crimson.copy(alpha = 0.85f),
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable { onRemove() }
                    .padding(2.dp)
            )
        }
    }
}
