package dev.oleghikaro.kilovex.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.oleghikaro.kilovex.R
import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.ExerciseMuscleCrossRef
import dev.oleghikaro.kilovex.data.SeedData
import dev.oleghikaro.kilovex.ui.theme.KiloColors

data class MuscleCategory(
    val id: String,
    val nameRu: String,
    val muscleIds: Set<String>
)

// Exact anatomical top-to-bottom order
val MUSCLE_CATEGORIES = listOf(
    MuscleCategory("neck", "Шея", setOf("neck")),
    MuscleCategory("traps", "Трапеции", setOf("traps")),
    MuscleCategory("shoulders", "Плечи", setOf("front_delts", "side_delts", "rear_delts")),
    MuscleCategory("chest", "Грудь", setOf("chest")),
    MuscleCategory("lats", "Широчайшие", setOf("lats")),
    MuscleCategory("mid_back", "Середина спины", setOf("mid_back")),
    MuscleCategory("lower_back", "Поясница", setOf("lower_back")),
    MuscleCategory("biceps", "Бицепсы", setOf("biceps")),
    MuscleCategory("triceps", "Трицепсы", setOf("triceps")),
    MuscleCategory("forearms", "Предплечья", setOf("forearms")),
    MuscleCategory("abs", "Пресс", setOf("abs")),
    MuscleCategory("glutes", "Ягодицы", setOf("glutes")),
    MuscleCategory("quads", "Квадрицепсы", setOf("quads")),
    MuscleCategory("adductors", "Внутренняя часть бедра", setOf("adductors")),
    MuscleCategory("hamstrings", "Бицепсы бедра", setOf("hamstrings")),
    MuscleCategory("calves", "Икры", setOf("calves"))
)

private fun badgeDrawableForCategory(categoryId: String): Int = when (categoryId) {
    "neck" -> R.drawable.cat_neck
    "traps" -> R.drawable.cat_traps
    "shoulders" -> R.drawable.cat_shoulders
    "chest" -> R.drawable.cat_chest
    "lats" -> R.drawable.cat_lats
    "mid_back" -> R.drawable.cat_mid_back
    "lower_back" -> R.drawable.cat_lower_back
    "biceps" -> R.drawable.cat_biceps
    "triceps" -> R.drawable.cat_triceps
    "forearms" -> R.drawable.cat_forearms
    "abs" -> R.drawable.cat_abs
    "glutes" -> R.drawable.cat_glutes
    "quads" -> R.drawable.cat_quads
    "adductors" -> R.drawable.cat_adductors
    "hamstrings" -> R.drawable.cat_hamstrings
    "calves" -> R.drawable.cat_calves
    else -> R.drawable.cat_chest
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategorizedExercisePicker(
    exercises: List<ExerciseEntity>,
    muscleLinks: List<ExerciseMuscleCrossRef>,
    selectedIds: List<Long> = emptyList(),
    multiSelect: Boolean = true,
    title: String = "Выбор упражнений",
    onToggleExercise: (ExerciseEntity) -> Unit = {},
    onPickSingle: (ExerciseEntity) -> Unit = {},
    onDone: () -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var equipmentFilter by remember { mutableStateOf("Все") }
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    var inspectingExercise by remember { mutableStateOf<ExerciseEntity?>(null) }

    val linksByExercise = remember(muscleLinks) {
        muscleLinks.groupBy { it.exerciseId }
    }

    val filtered = remember(exercises, searchQuery, equipmentFilter) {
        exercises.filter { ex ->
            val matchEq = equipmentFilter == "Все" || ex.equipment == equipmentFilter
            val matchQ = searchQuery.isBlank() || ex.name.contains(searchQuery, ignoreCase = true)
            matchEq && matchQ
        }
    }

    val grouped = remember(filtered, linksByExercise) {
        MUSCLE_CATEGORIES.mapNotNull { cat ->
            val list = filtered.filter { ex ->
                val refs = linksByExercise[ex.id].orEmpty()
                val primMatch = refs.any { it.role == "PRIMARY" && it.muscleId in cat.muscleIds }
                if (primMatch) true
                else {
                    val hasPrimaryElsewhere = refs.any { it.role == "PRIMARY" }
                    !hasPrimaryElsewhere && refs.any { it.muscleId in cat.muscleIds }
                }
            }
            if (list.isEmpty()) null else cat to list
        }
    }

    val selectedSet = remember(selectedIds) { selectedIds.toSet() }
    val forceExpand = searchQuery.isNotBlank() || equipmentFilter != "Все"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(bottom = 16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Нажми на упражнение для разбора · на «+» для быстрого выбора", fontSize = 11.sp, color = KiloColors.TextMuted)
            }
            if (multiSelect && selectedIds.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(KiloColors.Crimson.copy(alpha = 0.18f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        "${selectedIds.size}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = KiloColors.Crimson
                    )
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Поиск из ${exercises.size} упражнений...") },
            leadingIcon = { Icon(Icons.Default.Search, null, tint = KiloColors.TextMuted) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Default.Close, "Очистить", tint = KiloColors.TextMuted, modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SeedData.equipmentFilters.forEach { eq ->
                FilterChip(
                    selected = equipmentFilter == eq,
                    onClick = { equipmentFilter = eq },
                    label = { Text(eq, fontSize = 12.sp) }
                )
            }
        }

        if (grouped.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().height(180.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Упражнения не найдены", color = KiloColors.TextMuted, fontSize = 14.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(grouped, key = { it.first.id }) { (cat, list) ->
                    val isOpen = forceExpand || (expanded[cat.id] == true)
                    val selectedInCat = if (multiSelect) list.count { it.id in selectedSet } else 0

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(KiloColors.Card)
                            .border(
                                1.dp,
                                if (isOpen) Color(0x33FFFFFF) else KiloColors.Hairline,
                                RoundedCornerShape(14.dp)
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expanded[cat.id] = !(expanded[cat.id] == true) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (isOpen) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = KiloColors.TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = cat.nameRu,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            if (selectedInCat > 0) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(KiloColors.Crimson.copy(alpha = 0.22f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        "+$selectedInCat",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = KiloColors.Crimson
                                    )
                                }
                            }
                            Text(
                                text = list.size.toString(),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = KiloColors.TextMuted
                            )
                            MuscleCategoryBadge(categoryId = cat.id, size = 48.dp)
                        }

                        AnimatedVisibility(visible = isOpen) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                list.forEach { ex ->
                                    val isSel = ex.id in selectedSet
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSel && multiSelect) KiloColors.Crimson.copy(alpha = 0.14f) else KiloColors.CardElevated)
                                            .border(
                                                1.dp,
                                                if (isSel && multiSelect) KiloColors.Crimson.copy(alpha = 0.55f) else KiloColors.Hairline,
                                                RoundedCornerShape(12.dp)
                                            )
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        // Tap photo/title -> inspect full details, 3D muscle map & analogs!
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { inspectingExercise = ex },
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            ExerciseThumb(ex.imageUrlsCsv, ex.name, size = 48.dp)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    ex.name,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White,
                                                    maxLines = 2
                                                )
                                                Text(
                                                    buildString {
                                                        append(ex.equipment)
                                                        if (ex.resistanceProfile.isNotBlank()) append(" · ${ex.resistanceProfile}")
                                                    },
                                                    fontSize = 11.sp,
                                                    color = KiloColors.TextMuted
                                                )
                                            }
                                        }
                                        // Tap + / ✓ -> instant add/toggle!
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (multiSelect && isSel) KiloColors.Crimson else KiloColors.Surface
                                                )
                                                .border(
                                                    1.dp,
                                                    if (multiSelect && isSel) KiloColors.Crimson else KiloColors.Hairline,
                                                    CircleShape
                                                )
                                                .clickable {
                                                    if (multiSelect) onToggleExercise(ex) else onPickSingle(ex)
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (multiSelect && isSel) Icons.Default.Check else Icons.Default.Add,
                                                contentDescription = if (multiSelect && isSel) "Убрать" else "Добавить",
                                                tint = if (multiSelect && isSel) Color.White else KiloColors.TextSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (multiSelect) {
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = onDone,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF07090D))
            ) {
                Text(
                    if (selectedIds.isEmpty()) "Готово" else "Готово (${selectedIds.size})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = LocalContentColor.current
                )
            }
        }
    }

    inspectingExercise?.let { ex ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val isSel = ex.id in selectedSet
        ModalBottomSheet(
            onDismissRequest = { inspectingExercise = null },
            sheetState = sheetState,
            containerColor = KiloColors.Surface
        ) {
            ExerciseDetailSheet(
                exercise = ex,
                muscleLinks = linksByExercise[ex.id].orEmpty(),
                progressPoints = emptyList(),
                onSaveNote = {},
                allExercises = exercises,
                allMuscleLinks = muscleLinks,
                onSelectAnalog = { inspectingExercise = it },
                actionButtonLabel = when {
                    multiSelect && isSel -> "Убрать из плана"
                    multiSelect -> "+ Добавить в план"
                    else -> "+ Добавить в тренировку"
                },
                onActionClick = {
                    if (multiSelect) {
                        onToggleExercise(ex)
                        inspectingExercise = null
                    } else {
                        onPickSingle(ex)
                        inspectingExercise = null
                    }
                }
            )
        }
    }
}

/**
 * Real studio 3D anatomical muscle badge rendered in Blender 5.2 directly from KiloVex's body.glb.
 */
@Composable
fun MuscleCategoryBadge(
    categoryId: String,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier
) {
    val resId = remember(categoryId) { badgeDrawableForCategory(categoryId) }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFF0B0F18))
            .border(1.dp, Color(0x30FFFFFF), CircleShape)
    ) {
        Image(
            painter = painterResource(resId),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}
