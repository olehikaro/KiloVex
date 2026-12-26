package dev.oleghikaro.kilovex.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.SubcomposeAsyncImage
import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.ExerciseMuscleCrossRef
import dev.oleghikaro.kilovex.data.SeedData
import dev.oleghikaro.kilovex.data.WorkoutSetEntity
import dev.oleghikaro.kilovex.ui.components.ExerciseThumb
import dev.oleghikaro.kilovex.ui.theme.KiloColors

/**
 * Stage 1 of Active Workout: clean compact exercise queue with real drag-and-drop reordering.
 * No cluttered set tables here — tap any exercise (or "Продолжить") to focus on it step-by-step.
 */
@Composable
fun ActiveQueueStage(
    exerciseIds: List<Long>,
    exById: Map<Long, ExerciseEntity>,
    allSets: List<WorkoutSetEntity>,
    bottomOverlayPaddingDp: Int,
    onSwapIndices: (Int, Int) -> Unit,
    onOpenExercise: (Long) -> Unit,
    onAddExercise: () -> Unit,
    onFinishWorkout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScrollState()
    val gapPx = with(density) { 10.dp.toPx() }
    var rowHeightPx by remember { mutableFloatStateOf(with(density) { 78.dp.toPx() }) }
    var draggingExId by remember { mutableStateOf<Long?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val latestExerciseIds by rememberUpdatedState(exerciseIds)
    val latestOnSwapIndices by rememberUpdatedState(onSwapIndices)

    val nextUnfinishedId = remember(exerciseIds, allSets) {
        exerciseIds.firstOrNull { id ->
            val list = allSets.filter { it.exerciseId == id }
            list.isEmpty() || list.any { !it.isCompleted }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState, enabled = draggingExId == null)
                .padding(
                    start = 14.dp,
                    end = 14.dp,
                    top = 12.dp,
                    bottom = (16 + bottomOverlayPaddingDp).dp
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (exerciseIds.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.FitnessCenter, null, tint = KiloColors.TextMuted.copy(alpha = 0.5f), modifier = Modifier.size(36.dp))
                    Text("Добавь упражнения, чтобы начать", fontSize = 14.sp, color = KiloColors.TextMuted)
                }
            } else {
                Text(
                    "ПОТЯНИ ЗА «≡», ЧТОБЫ ПОМЕНЯТЬ ПОРЯДОК",
                    style = KiloColors.SectionCaps,
                    fontSize = 10.sp
                )

                exerciseIds.forEachIndexed { idx, exId ->
                    key(exId) {
                        val ex = exById[exId]
                        val exSets = allSets.filter { it.exerciseId == exId }
                        val doneCount = exSets.count { it.isCompleted }
                        val supersetLabel = exSets.firstOrNull()?.supersetGroup
                            ?.takeIf { g -> allSets.any { it.supersetGroup == g && it.exerciseId != exId } }
                            ?.let { "Суперсет $it" }
                        val totalCount = exSets.size
                        val allDone = totalCount > 0 && doneCount == totalCount
                        val isDragging = draggingExId == exId

                        Surface(
                            color = if (isDragging) Color(0xFF1E2638) else KiloColors.Card,
                            shape = RoundedCornerShape(14.dp),
                            shadowElevation = if (isDragging) 12.dp else 0.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { size ->
                                    if (size.height > 0) rowHeightPx = size.height.toFloat() + gapPx
                                }
                                .zIndex(if (isDragging) 10f else 0f)
                                .graphicsLayer {
                                    translationY = if (isDragging) dragOffsetY else 0f
                                    scaleX = if (isDragging) 1.02f else 1f
                                    scaleY = if (isDragging) 1.02f else 1f
                                }
                                .border(
                                    1.dp,
                                    when {
                                        isDragging -> KiloColors.Crimson
                                        allDone -> KiloColors.Mint.copy(alpha = 0.45f)
                                        else -> KiloColors.Hairline
                                    },
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable { onOpenExercise(exId) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                // Drag handle — reads latestExerciseIds via rememberUpdatedState so swaps never go stale
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .pointerInput(exId) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    draggingExId = exId
                                                    dragOffsetY = 0f
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                },
                                                onDragEnd = {
                                                    draggingExId = null
                                                    dragOffsetY = 0f
                                                },
                                                onDragCancel = {
                                                    draggingExId = null
                                                    dragOffsetY = 0f
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetY += dragAmount.y
                                                    val list = latestExerciseIds
                                                    val curIdx = list.indexOf(exId)
                                                    val step = rowHeightPx.coerceAtLeast(48f)
                                                    if (curIdx >= 0) {
                                                        if (dragOffsetY > step * 0.55f && curIdx < list.lastIndex) {
                                                            latestOnSwapIndices(curIdx, curIdx + 1)
                                                            dragOffsetY -= step
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        } else if (dragOffsetY < -step * 0.55f && curIdx > 0) {
                                                            latestOnSwapIndices(curIdx, curIdx - 1)
                                                            dragOffsetY += step
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    }
                                                }
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.DragHandle,
                                        "Перетащить",
                                        tint = if (isDragging) KiloColors.Crimson else KiloColors.TextMuted,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }

                                ExerciseThumb(ex?.imageUrlsCsv.orEmpty(), ex?.name.orEmpty(), size = 46.dp)

                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        ex?.name ?: "Упражнение",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${supersetLabel ?: ex?.equipment ?: "Зал"} · ${doneCount}/${totalCount} подх.",
                                        fontSize = 11.sp,
                                        color = if (allDone) KiloColors.Mint else KiloColors.TextMuted,
                                        maxLines = 1
                                    )
                                }

                                if (allDone) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(KiloColors.Mint.copy(alpha = 0.16f))
                                            .padding(horizontal = 7.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Default.Check, null, tint = KiloColors.Mint, modifier = Modifier.size(14.dp))
                                    }
                                } else {
                                    Text(
                                        "${idx + 1}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = KiloColors.TextMuted
                                    )
                                }
                                Icon(Icons.Default.ChevronRight, null, tint = KiloColors.TextMuted, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }

            FilledTonalButton(
                onClick = onAddExercise,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Добавить упражнение", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            }
        }

        // Bottom Sticky CTA
        Surface(color = Color(0xFF0A0D14)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, KiloColors.Hairline)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                when {
                    exerciseIds.isEmpty() -> {
                        Button(
                            onClick = onAddExercise,
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF07090D)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Выбрать упражнения", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = LocalContentColor.current)
                        }
                    }
                    nextUnfinishedId != null -> {
                        val nextName = exById[nextUnfinishedId]?.name?.substringBefore(" (") ?: "Упражнение"
                        Button(
                            onClick = { onOpenExercise(nextUnfinishedId) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF07090D)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Продолжить · $nextName", fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = LocalContentColor.current)
                        }
                    }
                    else -> {
                        Button(
                            onClick = onFinishWorkout,
                            colors = ButtonDefaults.buttonColors(containerColor = KiloColors.Mint, contentColor = Color.Black),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Все готово · Завершить", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = LocalContentColor.current)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Stage 2 of Active Workout: focused single-exercise execution with technique photos,
 * target muscles, interactive sets table, and sequential Prev / Next navigation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusedExerciseStage(
    exercise: ExerciseEntity?,
    muscleLinks: List<ExerciseMuscleCrossRef>,
    currentIdx: Int,
    totalCount: Int,
    sets: List<WorkoutSetEntity>,
    prevSets: List<WorkoutSetEntity>,
    useLbs: Boolean,
    bottomOverlayPaddingDp: Int,
    onOpenDetail: () -> Unit,
    onSaveNote: (String) -> Unit,
    onOpenSetEditor: (WorkoutSetEntity) -> Unit,
    onUpdateSet: (WorkoutSetEntity) -> Unit,
    onToggleComplete: (WorkoutSetEntity) -> Unit,
    onAddSet: () -> Unit,
    onDeleteExercise: () -> Unit,
    supersetPartners: List<String>,
    nextExerciseName: String?,
    onToggleSuperset: () -> Unit,
    onPrev: (() -> Unit)?,
    onNext: (() -> Unit)?,
    onFinishWorkout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val images = remember(exercise?.imageUrlsCsv) {
        exercise?.imageUrlsCsv.orEmpty().split(",").map { it.trim() }.filter { it.isNotBlank() }.take(2)
    }
    val primaryMuscles = remember(muscleLinks) {
        muscleLinks.filter { it.role == "PRIMARY" }.map { SeedData.muscleNameMap[it.muscleId] ?: it.muscleId }
    }
    val secondaryMuscles = remember(muscleLinks) {
        muscleLinks.filter { it.role == "SECONDARY" }.map { SeedData.muscleNameMap[it.muscleId] ?: it.muscleId }
    }
    val doneCount = sets.count { it.isCompleted }
    val note = exercise?.personalNote.orEmpty()
    var editingNote by remember(exercise?.id) { mutableStateOf(false) }
    var noteDraft by remember(exercise?.id, note) { mutableStateOf(note) }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(
                    start = 14.dp,
                    end = 14.dp,
                    top = 12.dp,
                    bottom = (16 + bottomOverlayPaddingDp).dp
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Exercise Details Card
            Surface(
                color = KiloColors.Card,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                exercise?.name ?: "Упражнение",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            val meta = buildString {
                                append(exercise?.equipment ?: "")
                                val prof = exercise?.resistanceProfile.orEmpty()
                                if (prof.isNotBlank()) {
                                    if (isNotEmpty()) append(" · ")
                                    append(prof)
                                }
                            }
                            if (meta.isNotBlank()) {
                                Text(meta, fontSize = 12.sp, color = Color(0xFF56D8F8))
                            }
                        }
                        IconButton(onClick = onDeleteExercise, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Delete, "Удалить", tint = KiloColors.TextMuted, modifier = Modifier.size(18.dp))
                        }
                    }

                    if (images.isNotEmpty()) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            images.forEach { url ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1.45f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(KiloColors.Surface)
                                        .clickable { onOpenDetail() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    SubcomposeAsyncImage(
                                        model = url,
                                        contentDescription = exercise?.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }

                    if (primaryMuscles.isNotEmpty() || secondaryMuscles.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            primaryMuscles.forEach { m ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(KiloColors.Crimson.copy(alpha = 0.16f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) { Text(m, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = KiloColors.Crimson) }
                            }
                            secondaryMuscles.forEach { m ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(KiloColors.Ember.copy(alpha = 0.14f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) { Text(m, fontSize = 11.sp, color = KiloColors.Ember) }
                            }
                        }
                    }

                    if (editingNote) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = noteDraft,
                                onValueChange = { noteDraft = it },
                                placeholder = { Text("Высота сиденья 4, хват шире плеч...", fontSize = 12.sp) },
                                maxLines = 3,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = {
                                onSaveNote(noteDraft.trim())
                                editingNote = false
                            }) {
                                Icon(Icons.Default.Check, "Сохранить заметку", tint = KiloColors.Mint)
                            }
                        }
                    } else if (note.isNotBlank()) {
                        Text(
                            note,
                            fontSize = 13.sp,
                            color = KiloColors.Amber,
                            modifier = Modifier.fillMaxWidth().clickable { editingNote = true }
                        )
                    }

                    if (supersetPartners.isNotEmpty() || nextExerciseName != null) {
                        val linked = supersetPartners.isNotEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (linked) KiloColors.Sky.copy(alpha = 0.14f) else KiloColors.Surface)
                                .clickable { onToggleSuperset() }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                if (linked) Icons.Default.LinkOff else Icons.Default.Link,
                                null,
                                tint = if (linked) KiloColors.Sky else KiloColors.TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                if (linked) "Суперсет: ${supersetPartners.joinToString(", ")}" else "Суперсет с «$nextExerciseName»",
                                fontSize = 12.sp,
                                color = if (linked) KiloColors.Sky else KiloColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (linked) Text("Убрать", fontSize = 12.sp, color = KiloColors.TextSecondary)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onOpenDetail,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Default.Info, null, modifier = Modifier.size(16.dp), tint = Color(0xFF56D8F8))
                            Spacer(Modifier.width(5.dp))
                            Text("Подробнее · 3D и техника", fontSize = 12.sp, color = Color(0xFF56D8F8), fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(
                            onClick = { editingNote = !editingNote },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Default.EditNote, null, modifier = Modifier.size(16.dp), tint = KiloColors.Amber)
                            Spacer(Modifier.width(5.dp))
                            Text("Заметка", fontSize = 12.sp, color = KiloColors.Amber, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Focused Set Table Card (reuses existing SetRow style)
            ActiveExerciseCard(
                exercise = exercise,
                sets = sets,
                prevSets = prevSets,
                supersetGroup = sets.firstOrNull()?.supersetGroup?.takeIf { supersetPartners.isNotEmpty() },
                useLbs = useLbs,
                canMoveUp = false,
                canMoveDown = false,
                onMoveUp = {},
                onMoveDown = {},
                onOpenDetail = onOpenDetail,
                onDeleteExercise = onDeleteExercise,
                onOpenSetEditor = onOpenSetEditor,
                onSaveNote = onSaveNote,
                onToggleSuperset = onToggleSuperset,
                onUpdateSet = onUpdateSet,
                onToggleComplete = onToggleComplete,
                onDeleteSet = {},
                onAddSet = onAddSet,
                showHeader = false
            )
        }

        // Bottom Sequential Navigation Bar
        Surface(color = Color(0xFF0A0D14)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, KiloColors.Hairline)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onPrev?.invoke() },
                    enabled = onPrev != null,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Пред.", fontSize = 12.sp)
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "${currentIdx + 1}/$totalCount · $doneCount/${sets.size} подх.",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (sets.isNotEmpty() && doneCount == sets.size) KiloColors.Mint else KiloColors.TextSecondary,
                        maxLines = 1
                    )
                }

                if (onNext != null) {
                    Button(
                        onClick = onNext,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF07090D)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text("Далее", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = LocalContentColor.current)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, modifier = Modifier.size(16.dp))
                    }
                } else {
                    Button(
                        onClick = onFinishWorkout,
                        colors = ButtonDefaults.buttonColors(containerColor = KiloColors.Mint, contentColor = Color.Black),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Финиш", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = LocalContentColor.current)
                    }
                }
            }
        }
    }
}
