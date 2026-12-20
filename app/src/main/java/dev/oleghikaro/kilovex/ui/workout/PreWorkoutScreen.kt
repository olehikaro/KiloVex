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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.ExerciseMuscleCrossRef
import dev.oleghikaro.kilovex.data.TemplateExerciseEntity
import dev.oleghikaro.kilovex.data.WorkoutTemplateEntity
import dev.oleghikaro.kilovex.ui.components.CategorizedExercisePicker
import dev.oleghikaro.kilovex.ui.theme.KiloColors

private const val GROUP_STANDALONE = "__standalone__"
private const val GROUP_FREE = "__free__"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreWorkoutScreen(
    templates: List<WorkoutTemplateEntity>,
    allTemplateItems: List<TemplateExerciseEntity>,
    exercises: List<ExerciseEntity>,
    muscleLinks: List<ExerciseMuscleCrossRef>,
    recommendedTemplateId: Long?,
    initialTemplateId: Long?,
    defaultRestSec: Int,
    onBack: () -> Unit,
    onCreateProgram: () -> Unit,
    onEditTemplate: (WorkoutTemplateEntity) -> Unit,
    onStartWorkout: (
        title: String,
        templateId: Long?,
        plannedExercises: List<PlannedExerciseDraft>,
        saveChangesToTemplate: Boolean
    ) -> Unit
) {
    val exById = remember(exercises) { exercises.associateBy { it.id } }

    // Group templates by programName
    val programNames = remember(templates) {
        templates.map { it.programName }.filter { it.isNotBlank() }.distinct()
    }
    val standaloneTemplates = remember(templates) {
        templates.filter { it.programName.isBlank() }
    }

    var selectedTemplateId by remember(initialTemplateId) { mutableStateOf(initialTemplateId) }
    var selectedGroupKey by remember(initialTemplateId, templates) {
        val t = templates.firstOrNull { it.id == initialTemplateId }
        mutableStateOf(
            when {
                t != null && t.programName.isNotBlank() -> t.programName
                t != null -> GROUP_STANDALONE
                programNames.isNotEmpty() -> GROUP_FREE
                standaloneTemplates.isNotEmpty() -> GROUP_FREE
                else -> GROUP_FREE
            }
        )
    }

    val planned = remember { mutableStateListOf<PlannedExerciseDraft>() }
    var baselineList by remember { mutableStateOf<List<PlannedExerciseDraft>>(emptyList()) }
    var saveToTemplate by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }

    fun loadTemplate(tId: Long?) {
        selectedTemplateId = tId
        saveToTemplate = false
        planned.clear()
        if (tId != null) {
            val loaded = allTemplateItems
                .filter { it.templateId == tId }
                .sortedBy { it.sortOrder }
                .map { PlannedExerciseDraft(it.exerciseId, it.targetSets, it.targetRepsMin, it.targetRepsMax, it.restSeconds) }
            planned.addAll(loaded)
            baselineList = loaded
        } else {
            baselineList = emptyList()
        }
    }

    LaunchedEffect(initialTemplateId, allTemplateItems.size) {
        if (planned.isEmpty() && initialTemplateId != null && selectedTemplateId == initialTemplateId) {
            loadTemplate(initialTemplateId)
        }
    }

    val selectedTemplate = remember(selectedTemplateId, templates) {
        templates.firstOrNull { it.id == selectedTemplateId }
    }
    val isModified = selectedTemplate != null && planned.toList() != baselineList
    val totalSets = planned.sumOf { it.targetSets }
    val estMinutes = (totalSets * 2.8).toInt().coerceAtLeast(if (planned.isEmpty()) 0 else 15)

    val dayCards = remember(selectedGroupKey, templates) {
        when (selectedGroupKey) {
            GROUP_FREE -> emptyList()
            GROUP_STANDALONE -> standaloneTemplates
            else -> templates.filter { it.programName == selectedGroupKey }.sortedWith(compareBy({ it.dayOrder }, { it.id }))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KiloColors.AmoledBlack)
    ) {
        // Header (timer has NOT started yet!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A0D14))
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("План на сегодня", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("Таймер — после нажатия «Начать»", fontSize = 11.sp, color = KiloColors.TextMuted, maxLines = 1)
                }
            }
            Spacer(Modifier.width(8.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(KiloColors.CardElevated)
                    .border(1.dp, KiloColors.Hairline, RoundedCornerShape(10.dp))
                    .clickable { onCreateProgram() }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(15.dp))
                Text("Программа", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, softWrap = false)
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(KiloColors.Hairline))

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Program selector chips
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ВЫБЕРИ ПРОГРАММУ ИЛИ ПЛАН", style = KiloColors.SectionCaps)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        programNames.forEach { pName ->
                            val act = selectedGroupKey == pName
                            GroupChip(pName, act) {
                                selectedGroupKey = pName
                                val firstDay = templates
                                    .filter { it.programName == pName }
                                    .sortedWith(compareBy({ it.dayOrder }, { it.id }))
                                val rec = firstDay.firstOrNull { it.id == recommendedTemplateId } ?: firstDay.firstOrNull()
                                loadTemplate(rec?.id)
                            }
                        }
                        if (standaloneTemplates.isNotEmpty()) {
                            GroupChip("Мои планы", selectedGroupKey == GROUP_STANDALONE) {
                                selectedGroupKey = GROUP_STANDALONE
                                val rec = standaloneTemplates.firstOrNull { it.id == recommendedTemplateId } ?: standaloneTemplates.firstOrNull()
                                loadTemplate(rec?.id)
                            }
                        }
                        GroupChip("Свободная", selectedGroupKey == GROUP_FREE) {
                            selectedGroupKey = GROUP_FREE
                            loadTemplate(null)
                        }
                    }
                }
            }

            // Empty onboarding when user has no programs yet
            if (templates.isEmpty()) {
                item {
                    Surface(
                        color = KiloColors.Card,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("У тебя пока нет программ", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                            Text(
                                "Создай программу из нескольких дней (например: Верх / Низ или PPL) или просто добавь упражнения на сегодня.",
                                fontSize = 13.sp,
                                color = KiloColors.TextSecondary
                            )
                            TextButton(
                                onClick = onCreateProgram,
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Icon(Icons.Default.Add, null, tint = KiloColors.Crimson, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Создать первую программу", color = KiloColors.Crimson, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Day / Plan Cards carousel
            if (dayCards.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        dayCards.forEachIndexed { idx, tpl ->
                            val isSelected = tpl.id == selectedTemplateId
                            val isRec = tpl.id == recommendedTemplateId
                            val itemsCount = allTemplateItems.count { it.templateId == tpl.id }

                            Surface(
                                color = if (isSelected) Color(0xFF1C2333) else KiloColors.Card,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .width(172.dp)
                                    .border(
                                        1.dp,
                                        when {
                                            isSelected -> KiloColors.Crimson
                                            isRec -> Color(0x5500E5FF)
                                            else -> KiloColors.Hairline
                                        },
                                        RoundedCornerShape(14.dp)
                                    )
                                    .clickable { loadTemplate(tpl.id) }
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isRec) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0x2900E5FF))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text("На сегодня", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF56D8F8))
                                            }
                                        } else if (tpl.programName.isNotBlank()) {
                                            Text("День ${idx + 1}", fontSize = 10.sp, color = KiloColors.TextMuted)
                                        } else {
                                            Spacer(Modifier.width(1.dp))
                                        }
                                        Icon(
                                            Icons.Default.Edit,
                                            "Редактировать",
                                            tint = KiloColors.TextMuted,
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { onEditTemplate(tpl) }
                                        )
                                    }
                                    Text(
                                        tpl.name,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                    Text(
                                        "$itemsCount упр.",
                                        fontSize = 11.sp,
                                        color = KiloColors.TextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Today's queue header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (planned.isEmpty()) "УПРАЖНЕНИЯ НА СЕГОДНЯ"
                        else "УПРАЖНЕНИЯ · ${planned.size} упр · $totalSets подх · ~$estMinutes мин",
                        style = KiloColors.SectionCaps
                    )
                    if (isModified) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { loadTemplate(selectedTemplateId) }
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Refresh, null, tint = Color(0xFF56D8F8), modifier = Modifier.size(14.dp))
                            Text("Сброс", fontSize = 11.sp, color = Color(0xFF56D8F8))
                        }
                    }
                }
            }

            if (planned.isEmpty()) {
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
                            Text("Список упражнений пуст", fontWeight = FontWeight.SemiBold, color = Color.White)
                            Text(
                                "Выбери план выше или добавь упражнения по категориям мышц — их можно менять местами до старта.",
                                fontSize = 12.sp,
                                color = KiloColors.TextMuted
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(planned, key = { i, p -> "${i}_${p.exerciseId}" }) { idx, item ->
                    PlannedExerciseRow(
                        index = idx + 1,
                        exercise = exById[item.exerciseId],
                        targetSets = item.targetSets,
                        canMoveUp = idx > 0,
                        canMoveDown = idx < planned.lastIndex,
                        onMoveUp = {
                            val t = planned[idx - 1]; planned[idx - 1] = planned[idx]; planned[idx] = t
                        },
                        onMoveDown = {
                            val t = planned[idx + 1]; planned[idx + 1] = planned[idx]; planned[idx] = t
                        },
                        onChangeSets = { delta ->
                            planned[idx] = item.copy(targetSets = (item.targetSets + delta).coerceIn(1, 10))
                        },
                        onRemove = { planned.removeAt(idx) }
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
                    Text("Добавить упражнения (по категориям)", fontWeight = FontWeight.SemiBold)
                }
            }

            if (isModified) {
                item {
                    Surface(
                        color = KiloColors.Card,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(12.dp))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Сохранить изменения в шаблон", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White)
                                Text("Обновит порядок и список в «${selectedTemplate.name}»", fontSize = 11.sp, color = KiloColors.TextMuted)
                            }
                            Switch(checked = saveToTemplate, onCheckedChange = { saveToTemplate = it })
                        }
                    }
                }
            }
        }

        // Bottom sticky Launch Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A0D14))
                .border(1.dp, KiloColors.Hairline)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (planned.isNotEmpty()) {
                Button(
                    onClick = {
                        val title = selectedTemplate?.name ?: "Свободная тренировка"
                        onStartWorkout(title, selectedTemplate?.id, planned.toList(), saveToTemplate && isModified)
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF07090D))
                ) {
                    Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Начать тренировку", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            } else {
                Button(
                    onClick = { showPicker = true },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF07090D))
                ) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Выбрать упражнения", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                TextButton(
                    onClick = { onStartWorkout("Свободная тренировка", null, emptyList(), false) },
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    Text("Начать пустую без плана", fontSize = 12.sp, color = KiloColors.TextMuted)
                }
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
                selectedIds = planned.map { it.exerciseId },
                multiSelect = true,
                title = "Добавить упражнения",
                onToggleExercise = { ex ->
                    val idx = planned.indexOfFirst { it.exerciseId == ex.id }
                    if (idx >= 0) planned.removeAt(idx)
                    else planned.add(PlannedExerciseDraft(ex.id, targetSets = 3, restSeconds = defaultRestSec))
                },
                onDone = { showPicker = false }
            )
        }
    }
}

@Composable
private fun GroupChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) Color.White else KiloColors.Card)
            .border(1.dp, if (active) Color.White else KiloColors.Hairline, RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) Color(0xFF07090D) else KiloColors.TextSecondary,
            maxLines = 1
        )
    }
}
