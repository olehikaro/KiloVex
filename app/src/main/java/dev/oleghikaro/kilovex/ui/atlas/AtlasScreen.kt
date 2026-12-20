package dev.oleghikaro.kilovex.ui.atlas

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import dev.oleghikaro.kilovex.AppGraph
import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.SeedData
import dev.oleghikaro.kilovex.domain.MuscleIntensity
import dev.oleghikaro.kilovex.domain.TrainingMath
import dev.oleghikaro.kilovex.ui.components.ChartPoint
import dev.oleghikaro.kilovex.ui.components.MuscleHeatmap
import dev.oleghikaro.kilovex.ui.components.ProgressChart
import dev.oleghikaro.kilovex.ui.theme.KiloColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AtlasScreen(
    graph: AppGraph,
    initialMuscleFilter: String? = null,
    onConsumeFilter: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val exercises by graph.db.exerciseDao().observeAllExercises().collectAsState(initial = emptyList())
    val muscleLinks by graph.db.exerciseDao().observeAllMuscleLinks().collectAsState(initial = emptyList())
    val completedSessions by graph.db.workoutDao().observeCompletedSessions().collectAsState(initial = emptyList())
    val allSets by graph.db.workoutDao().observeAllSets().collectAsState(initial = emptyList())

    var heatmapMode by remember { mutableStateOf("WEEK") } // WEEK | LAST
    var selectedMuscleId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(initialMuscleFilter) {
        if (!initialMuscleFilter.isNullOrBlank()) {
            selectedMuscleId = initialMuscleFilter
            onConsumeFilter()
        }
    }
    var equipmentFilter by remember { mutableStateOf("Все") }
    var searchQuery by remember { mutableStateOf("") }
    var activeExercise by remember { mutableStateOf<ExerciseEntity?>(null) }
    var showCreateCustom by remember { mutableStateOf(false) }

    val muscleLoad = remember(heatmapMode, completedSessions, allSets, muscleLinks) {
        val sessionIds = when (heatmapMode) {
            "LAST" -> completedSessions.firstOrNull()?.let { setOf(it.id) } ?: emptySet()
            else -> {
                val weekAgo = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
                completedSessions.filter { it.startedAt >= weekAgo }.map { it.id }.toSet()
            }
        }
        val sets = allSets.filter { it.sessionId in sessionIds && it.isCompleted && it.setType != "W" }
        TrainingMath.computeMuscleLoad(sets, muscleLinks)
    }

    val intensities = remember(muscleLoad, heatmapMode) {
        muscleLoad.mapValues { (_, eff) ->
            if (heatmapMode == "LAST") TrainingMath.intensityForWorkoutSets(eff)
            else TrainingMath.intensityForWeeklySets(eff)
        }
    }

    val filteredExercises = remember(exercises, muscleLinks, selectedMuscleId, equipmentFilter, searchQuery) {
        exercises.filter { ex ->
            val matchMuscle = selectedMuscleId == null || muscleLinks.any { it.exerciseId == ex.id && it.muscleId == selectedMuscleId }
            val matchEq = equipmentFilter == "Все" || ex.equipment == equipmentFilter
            val matchQ = searchQuery.isBlank() || ex.name.contains(searchQuery, ignoreCase = true)
            matchMuscle && matchEq && matchQ
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(KiloColors.AmoledBlack)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column {
                        Text("Атлас мышц", style = MaterialTheme.typography.headlineMedium)
                        Text("Нажми на группу мышц для фильтра", style = MaterialTheme.typography.bodyMedium)
                    }
                    // Clean full-width segmented toggle (never clips on narrow screens)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(KiloColors.Card)
                            .border(1.dp, KiloColors.Hairline, RoundedCornerShape(12.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        listOf("WEEK" to "За 7 дней", "LAST" to "Крайняя тренировка").forEach { (key, label) ->
                            val selected = heatmapMode == key
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (selected) KiloColors.CardElevated else Color.Transparent)
                                    .clickable { heatmapMode = key }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) KiloColors.TextPrimary else KiloColors.TextMuted
                                )
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    color = KiloColors.Card,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)) {
                        MuscleHeatmap(
                            intensities = intensities,
                            selectedMuscleId = selectedMuscleId,
                            onMuscleClick = { id ->
                                selectedMuscleId = if (selectedMuscleId == id) null else id
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (selectedMuscleId != null) {
                item {
                    val mName = SeedData.muscleNameMap[selectedMuscleId] ?: selectedMuscleId.orEmpty()
                    val eff = muscleLoad[selectedMuscleId] ?: 0f
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(KiloColors.Crimson.copy(alpha = 0.2f))
                            .border(1.dp, KiloColors.Crimson, RoundedCornerShape(20.dp))
                            .clickable { selectedMuscleId = null }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "$mName • ${String.format(java.util.Locale.US, "%.1f", eff)} эфф. подходов",
                            color = KiloColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Icon(Icons.Default.Close, null, tint = KiloColors.Crimson, modifier = Modifier.size(16.dp))
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Поиск упражнения...") },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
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
            }

            items(filteredExercises, key = { it.id }) { ex ->
                val primaryNames = muscleLinks
                    .filter { it.exerciseId == ex.id && it.role == "PRIMARY" }
                    .mapNotNull { SeedData.muscleNameMap[it.muscleId] }
                    .joinToString(", ")

                Surface(
                    color = KiloColors.Card,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, KiloColors.Border, RoundedCornerShape(14.dp))
                        .clickable { activeExercise = ex }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(ex.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = KiloColors.TextPrimary)
                            Text(
                                "${if (primaryNames.isNotBlank()) "$primaryNames • " else ""}${ex.equipment}",
                                fontSize = 12.sp,
                                color = KiloColors.TextSecondary
                            )
                        }
                        if (ex.videoUrl.isNotBlank()) {
                            Icon(Icons.Default.PlayCircle, null, tint = KiloColors.Crimson.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateCustom = true },
            containerColor = KiloColors.Crimson,
            contentColor = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        ) {
            Icon(Icons.Default.Add, "Своё упражнение")
        }
    }

    activeExercise?.let { ex ->
        val exLinks = muscleLinks.filter { it.exerciseId == ex.id }
        val exIntensities = exLinks.associate { it.muscleId to TrainingMath.intensityForRole(it.role) }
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
            onDismissRequest = { activeExercise = null },
            containerColor = KiloColors.Surface
        ) {
            ExerciseDetailSheet(
                exercise = ex,
                intensities = exIntensities,
                muscleLabels = exLinks.groupBy { it.role },
                progressPoints = progressPts,
                onSaveNote = { note ->
                    scope.launch {
                        graph.db.exerciseDao().updatePersonalNote(ex.id, note)
                        activeExercise = ex.copy(personalNote = note)
                    }
                }
            )
        }
    }

    if (showCreateCustom) {
        CreateCustomExerciseDialog(
            onDismiss = { showCreateCustom = false },
            onCreate = { name, eq, videoUrl, instructions, primaryMuscles ->
                showCreateCustom = false
                scope.launch {
                    graph.db.exerciseDao().insertCustomExercise(
                        ExerciseEntity(
                            name = name,
                            equipment = eq,
                            instructions = instructions.ifBlank { "Пользовательское упражнение" },
                            videoUrl = videoUrl,
                            isCustom = true
                        ),
                        links = primaryMuscles.map { it to "PRIMARY" }
                    )
                }
            }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ExerciseDetailSheet(
    exercise: ExerciseEntity,
    intensities: Map<String, MuscleIntensity>,
    muscleLabels: Map<String, List<dev.oleghikaro.kilovex.data.ExerciseMuscleCrossRef>>,
    progressPoints: List<ChartPoint>,
    onSaveNote: (String) -> Unit
) {
    val context = LocalContext.current
    var showPlayer by remember { mutableStateOf(false) }
    var noteDraft by remember(exercise.id, exercise.personalNote) { mutableStateOf(exercise.personalNote) }
    val embedUrl = remember(exercise.videoUrl) { TrainingMath.extractYouTubeEmbedUrl(exercise.videoUrl) }
    val images = remember(exercise.imageUrlsCsv) {
        exercise.imageUrlsCsv.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(exercise.name, style = MaterialTheme.typography.titleLarge)
        Text(exercise.equipment, color = KiloColors.Ember, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

        // Muscle map for this exercise
        Surface(color = KiloColors.Card, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp)) {
                MuscleHeatmap(
                    intensities = intensities,
                    modifier = Modifier.fillMaxWidth().height(210.dp)
                )
                Spacer(Modifier.height(6.dp))
                listOf("PRIMARY" to "Основные", "SECONDARY" to "Вспомогательные", "STABILIZER" to "Стабилизаторы").forEach { (role, label) ->
                    val names = muscleLabels[role].orEmpty().mapNotNull { SeedData.muscleNameMap[it.muscleId] }.joinToString(", ")
                    if (names.isNotBlank()) {
                        Text("$label: $names", fontSize = 12.sp, color = KiloColors.TextSecondary)
                    }
                }
            }
        }

        // Photo gallery if present
        if (images.isNotEmpty()) {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                images.forEach { url ->
                    AsyncImage(
                        model = url,
                        contentDescription = exercise.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(160.dp, 120.dp).clip(RoundedCornerShape(12.dp)).background(KiloColors.Card)
                    )
                }
            }
        }

        // Embedded video guide
        if (exercise.videoUrl.isNotBlank()) {
            if (showPlayer && embedUrl != null) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            webViewClient = WebViewClient()
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            loadUrl(embedUrl)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(14.dp))
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (embedUrl != null) {
                    Button(
                        onClick = { showPlayer = !showPlayer },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PlayCircle, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (showPlayer) "Скрыть видео" else "Смотреть технику")
                    }
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(exercise.videoUrl)))
                        }
                    }
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("YouTube")
                }
            }
        }

        // Instructions & mistakes
        Surface(color = KiloColors.Card, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Техника выполнения", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(exercise.instructions, style = MaterialTheme.typography.bodyMedium, color = KiloColors.TextPrimary)
                if (exercise.mistakes.isNotBlank()) {
                    Text("Частые ошибки", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = KiloColors.Crimson, modifier = Modifier.padding(top = 4.dp))
                    Text(exercise.mistakes, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // Pinned personal note
        OutlinedTextField(
            value = noteDraft,
            onValueChange = { noteDraft = it },
            label = { Text("Закреплённая заметка (напр. сиденье 4)") },
            trailingIcon = {
                TextButton(onClick = { onSaveNote(noteDraft.trim()) }) { Text("Сохр.") }
            },
            modifier = Modifier.fillMaxWidth()
        )

        // 1RM Progress Chart
        Text("Прогресс расчётного 1ПМ", style = MaterialTheme.typography.titleMedium)
        ProgressChart(points = progressPoints, unit = "кг")
    }
}

@Composable
private fun CreateCustomExerciseDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String, String, String, Set<String>) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var equipment by remember { mutableStateOf("Гантели") }
    var videoUrl by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    var selectedMuscles by remember { mutableStateOf(setOf<String>()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KiloColors.Card,
        title = { Text("Своё упражнение") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название") }, singleLine = true)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SeedData.equipmentFilters.drop(1).forEach { eq ->
                        FilterChip(selected = equipment == eq, onClick = { equipment = eq }, label = { Text(eq, fontSize = 11.sp) })
                    }
                }
                Text("Отметь целевые мышцы на карте:", fontSize = 12.sp, color = KiloColors.TextSecondary)
                MuscleHeatmap(
                    intensities = selectedMuscles.associateWith { MuscleIntensity.HIGH },
                    highlightedMuscleIds = selectedMuscles,
                    showLegend = false,
                    onMuscleClick = { id ->
                        selectedMuscles = if (id in selectedMuscles) selectedMuscles - id else selectedMuscles + id
                    },
                    modifier = Modifier.fillMaxWidth().height(200.dp)
                )
                OutlinedTextField(value = videoUrl, onValueChange = { videoUrl = it }, label = { Text("Ссылка на видео (необяз.)") }, singleLine = true)
                OutlinedTextField(value = instructions, onValueChange = { instructions = it }, label = { Text("Заметки по технике") })
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank() && selectedMuscles.isNotEmpty(),
                onClick = { onCreate(name.trim(), equipment, videoUrl.trim(), instructions.trim(), selectedMuscles) }
            ) { Text("Создать") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
