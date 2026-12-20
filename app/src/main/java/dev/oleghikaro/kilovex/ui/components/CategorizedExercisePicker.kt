package dev.oleghikaro.kilovex.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.ExerciseMuscleCrossRef
import dev.oleghikaro.kilovex.data.SeedData
import dev.oleghikaro.kilovex.ui.theme.KiloColors

data class MuscleCategory(
    val id: String,
    val nameRu: String,
    val muscleIds: Set<String>
)

// Exact anatomical top-to-bottom order matching user's GymUp screenshots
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

    // Map each category to matching exercises (primary link first; fallback to any link)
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
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (multiSelect && selectedIds.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(KiloColors.Crimson.copy(alpha = 0.18f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        "Выбрано: ${selectedIds.size}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KiloColors.Crimson
                    )
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Поиск упражнения...") },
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
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Упражнения не найдены", color = KiloColors.TextMuted, fontSize = 14.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false).fillMaxWidth(),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                fontSize = 16.sp,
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
                            MuscleCategoryBadge(categoryId = cat.id, size = 44.dp)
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
                                            .clickable {
                                                if (multiSelect) onToggleExercise(ex) else onPickSingle(ex)
                                            }
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        ExerciseThumb(ex.imageUrlsCsv, ex.name, size = 46.dp)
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
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        multiSelect && isSel -> KiloColors.Crimson
                                                        else -> KiloColors.Surface
                                                    }
                                                )
                                                .border(
                                                    1.dp,
                                                    if (multiSelect && isSel) KiloColors.Crimson else KiloColors.Hairline,
                                                    CircleShape
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (multiSelect && isSel) Icons.Default.Check else Icons.Default.Add,
                                                contentDescription = null,
                                                tint = if (multiSelect && isSel) Color.White else KiloColors.TextSecondary,
                                                modifier = Modifier.size(16.dp)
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
                    fontSize = 15.sp
                )
            }
        }
    }
}

/**
 * Minimalist circular anatomical mini-badge drawn via Canvas (GymUp style, zero image bloat).
 * Highlights the exact target muscle region in crisp crimson on a satin dark-graphite silhouette.
 */
@Composable
fun MuscleCategoryBadge(
    categoryId: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val bgColor = Color(0xFF10141E)
    val ringColor = Color(0x2EFFFFFF)
    val bodyStroke = Color(0xFF6B778C)
    val bodyFill = Color(0xFF1D2433)
    val hot = KiloColors.Crimson

    val isLowerFocus = categoryId in setOf("glutes", "quads", "adductors", "hamstrings", "calves")

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w * 0.5f

        // Outer badge circle
        drawCircle(color = bgColor)
        drawCircle(color = ringColor, style = Stroke(width = w * 0.032f))

        if (!isLowerFocus) {
            // === Upper-body silhouette ===
            // Head
            drawCircle(color = bodyFill, radius = w * 0.11f, center = Offset(cx, h * 0.19f))
            drawCircle(color = bodyStroke, radius = w * 0.11f, center = Offset(cx, h * 0.19f), style = Stroke(w * 0.025f))
            // Neck
            drawRoundRect(
                color = if (categoryId == "neck") hot else bodyFill,
                topLeft = Offset(cx - w * 0.055f, h * 0.28f),
                size = Size(w * 0.11f, h * 0.09f),
                cornerRadius = CornerRadius(w * 0.02f)
            )
            // Torso
            drawRoundRect(
                color = bodyFill,
                topLeft = Offset(cx - w * 0.20f, h * 0.36f),
                size = Size(w * 0.40f, h * 0.48f),
                cornerRadius = CornerRadius(w * 0.09f)
            )
            drawRoundRect(
                color = bodyStroke,
                topLeft = Offset(cx - w * 0.20f, h * 0.36f),
                size = Size(w * 0.40f, h * 0.48f),
                cornerRadius = CornerRadius(w * 0.09f),
                style = Stroke(w * 0.024f)
            )
            // Arms L & R
            drawRoundRect(color = bodyFill, topLeft = Offset(cx - w * 0.34f, h * 0.39f), size = Size(w * 0.12f, h * 0.44f), cornerRadius = CornerRadius(w * 0.06f))
            drawRoundRect(color = bodyFill, topLeft = Offset(cx + w * 0.22f, h * 0.39f), size = Size(w * 0.12f, h * 0.44f), cornerRadius = CornerRadius(w * 0.06f))
            drawRoundRect(color = bodyStroke, topLeft = Offset(cx - w * 0.34f, h * 0.39f), size = Size(w * 0.12f, h * 0.44f), cornerRadius = CornerRadius(w * 0.06f), style = Stroke(w * 0.022f))
            drawRoundRect(color = bodyStroke, topLeft = Offset(cx + w * 0.22f, h * 0.39f), size = Size(w * 0.12f, h * 0.44f), cornerRadius = CornerRadius(w * 0.06f), style = Stroke(w * 0.022f))

            // Crimson target overlays
            when (categoryId) {
                "traps" -> {
                    drawOval(color = hot, topLeft = Offset(cx - w * 0.18f, h * 0.31f), size = Size(w * 0.36f, h * 0.16f))
                }
                "shoulders" -> {
                    drawCircle(color = hot, radius = w * 0.095f, center = Offset(cx - w * 0.24f, h * 0.41f))
                    drawCircle(color = hot, radius = w * 0.095f, center = Offset(cx + w * 0.24f, h * 0.41f))
                }
                "chest" -> {
                    drawRoundRect(color = hot, topLeft = Offset(cx - w * 0.17f, h * 0.40f), size = Size(w * 0.155f, h * 0.14f), cornerRadius = CornerRadius(w * 0.04f))
                    drawRoundRect(color = hot, topLeft = Offset(cx + w * 0.015f, h * 0.40f), size = Size(w * 0.155f, h * 0.14f), cornerRadius = CornerRadius(w * 0.04f))
                }
                "lats" -> {
                    drawRoundRect(color = hot, topLeft = Offset(cx - w * 0.19f, h * 0.43f), size = Size(w * 0.11f, h * 0.26f), cornerRadius = CornerRadius(w * 0.05f))
                    drawRoundRect(color = hot, topLeft = Offset(cx + w * 0.08f, h * 0.43f), size = Size(w * 0.11f, h * 0.26f), cornerRadius = CornerRadius(w * 0.05f))
                }
                "mid_back" -> {
                    drawRoundRect(color = hot, topLeft = Offset(cx - w * 0.13f, h * 0.42f), size = Size(w * 0.26f, h * 0.22f), cornerRadius = CornerRadius(w * 0.05f))
                }
                "lower_back" -> {
                    drawRoundRect(color = hot, topLeft = Offset(cx - w * 0.15f, h * 0.63f), size = Size(w * 0.30f, h * 0.17f), cornerRadius = CornerRadius(w * 0.05f))
                }
                "biceps", "triceps" -> {
                    drawRoundRect(color = hot, topLeft = Offset(cx - w * 0.33f, h * 0.44f), size = Size(w * 0.105f, h * 0.19f), cornerRadius = CornerRadius(w * 0.05f))
                    drawRoundRect(color = hot, topLeft = Offset(cx + w * 0.225f, h * 0.44f), size = Size(w * 0.105f, h * 0.19f), cornerRadius = CornerRadius(w * 0.05f))
                }
                "forearms" -> {
                    drawRoundRect(color = hot, topLeft = Offset(cx - w * 0.33f, h * 0.63f), size = Size(w * 0.105f, h * 0.19f), cornerRadius = CornerRadius(w * 0.05f))
                    drawRoundRect(color = hot, topLeft = Offset(cx + w * 0.225f, h * 0.63f), size = Size(w * 0.105f, h * 0.19f), cornerRadius = CornerRadius(w * 0.05f))
                }
                "abs" -> {
                    for (r in 0..2) {
                        val y = h * (0.55f + r * 0.082f)
                        drawRoundRect(color = hot, topLeft = Offset(cx - w * 0.095f, y), size = Size(w * 0.082f, h * 0.068f), cornerRadius = CornerRadius(w * 0.02f))
                        drawRoundRect(color = hot, topLeft = Offset(cx + w * 0.013f, y), size = Size(w * 0.082f, h * 0.068f), cornerRadius = CornerRadius(w * 0.02f))
                    }
                }
            }
        } else {
            // === Lower-body silhouette ===
            // Waist / pelvis
            drawRoundRect(
                color = bodyFill,
                topLeft = Offset(cx - w * 0.21f, h * 0.16f),
                size = Size(w * 0.42f, h * 0.18f),
                cornerRadius = CornerRadius(w * 0.07f)
            )
            drawRoundRect(
                color = bodyStroke,
                topLeft = Offset(cx - w * 0.21f, h * 0.16f),
                size = Size(w * 0.42f, h * 0.18f),
                cornerRadius = CornerRadius(w * 0.07f),
                style = Stroke(w * 0.024f)
            )
            // Legs L & R
            drawRoundRect(color = bodyFill, topLeft = Offset(cx - w * 0.21f, h * 0.30f), size = Size(w * 0.18f, h * 0.56f), cornerRadius = CornerRadius(w * 0.08f))
            drawRoundRect(color = bodyFill, topLeft = Offset(cx + w * 0.03f, h * 0.30f), size = Size(w * 0.18f, h * 0.56f), cornerRadius = CornerRadius(w * 0.08f))
            drawRoundRect(color = bodyStroke, topLeft = Offset(cx - w * 0.21f, h * 0.30f), size = Size(w * 0.18f, h * 0.56f), cornerRadius = CornerRadius(w * 0.08f), style = Stroke(w * 0.023f))
            drawRoundRect(color = bodyStroke, topLeft = Offset(cx + w * 0.03f, h * 0.30f), size = Size(w * 0.18f, h * 0.56f), cornerRadius = CornerRadius(w * 0.08f), style = Stroke(w * 0.023f))

            when (categoryId) {
                "glutes" -> {
                    drawRoundRect(color = hot, topLeft = Offset(cx - w * 0.19f, h * 0.18f), size = Size(w * 0.17f, h * 0.18f), cornerRadius = CornerRadius(w * 0.07f))
                    drawRoundRect(color = hot, topLeft = Offset(cx + w * 0.02f, h * 0.18f), size = Size(w * 0.17f, h * 0.18f), cornerRadius = CornerRadius(w * 0.07f))
                }
                "quads", "hamstrings" -> {
                    drawRoundRect(color = hot, topLeft = Offset(cx - w * 0.195f, h * 0.33f), size = Size(w * 0.15f, h * 0.28f), cornerRadius = CornerRadius(w * 0.06f))
                    drawRoundRect(color = hot, topLeft = Offset(cx + w * 0.045f, h * 0.33f), size = Size(w * 0.15f, h * 0.28f), cornerRadius = CornerRadius(w * 0.06f))
                }
                "adductors" -> {
                    drawRoundRect(color = hot, topLeft = Offset(cx - w * 0.10f, h * 0.33f), size = Size(w * 0.075f, h * 0.23f), cornerRadius = CornerRadius(w * 0.035f))
                    drawRoundRect(color = hot, topLeft = Offset(cx + w * 0.025f, h * 0.33f), size = Size(w * 0.075f, h * 0.23f), cornerRadius = CornerRadius(w * 0.035f))
                }
                "calves" -> {
                    drawRoundRect(color = hot, topLeft = Offset(cx - w * 0.19f, h * 0.63f), size = Size(w * 0.14f, h * 0.19f), cornerRadius = CornerRadius(w * 0.06f))
                    drawRoundRect(color = hot, topLeft = Offset(cx + w * 0.05f, h * 0.63f), size = Size(w * 0.14f, h * 0.19f), cornerRadius = CornerRadius(w * 0.06f))
                }
            }
        }
    }
}
