package dev.oleghikaro.kilovex.ui.atlas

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.oleghikaro.kilovex.AppGraph
import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.SeedData
import dev.oleghikaro.kilovex.domain.MuscleIntensity
import dev.oleghikaro.kilovex.domain.TrainingMath
import dev.oleghikaro.kilovex.ui.components.ChartPoint
import dev.oleghikaro.kilovex.ui.components.ExerciseDetailSheet
import dev.oleghikaro.kilovex.ui.components.ExerciseThumb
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
    onConsumeFilter: () -> Unit = {},
    onAskAi: (String) -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val exercises by graph.db.exerciseDao().observeAllExercises().collectAsState(initial = emptyList())
    val muscleLinks by graph.db.exerciseDao().observeAllMuscleLinks().collectAsState(initial = emptyList())
    val completedSessions by graph.db.workoutDao().observeCompletedSessions().collectAsState(initial = emptyList())
    val allSets by graph.db.workoutDao().observeAllSets().collectAsState(initial = emptyList())

    var activeSection by remember { mutableStateOf("EXERCISES") } // EXERCISES | BIOMECHANICS
    var selectedMuscleId by remember { mutableStateOf<String?>(null) }
    var equipmentFilter by remember { mutableStateOf("Все") }
    var searchQuery by remember { mutableStateOf("") }
    var activeExercise by remember { mutableStateOf<ExerciseEntity?>(null) }
    var showCreateCustom by remember { mutableStateOf(false) }

    LaunchedEffect(initialMuscleFilter) {
        if (!initialMuscleFilter.isNullOrBlank()) {
            activeSection = "EXERCISES"
            selectedMuscleId = initialMuscleFilter
            onConsumeFilter()
        }
    }

    val weeklyIntensities = remember(completedSessions, allSets, muscleLinks) {
        val weekAgo = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
        val ids = completedSessions.filter { it.startedAt >= weekAgo }.map { it.id }.toSet()
        val sets = allSets.filter { it.sessionId in ids && it.isCompleted && it.setType != "W" }
        TrainingMath.computeMuscleLoad(sets, muscleLinks)
            .mapValues { TrainingMath.intensityForWeeklySets(it.value) }
    }

    val filteredExercises = remember(exercises, muscleLinks, selectedMuscleId, equipmentFilter, searchQuery) {
        exercises.filter { ex ->
            val matchMuscle = selectedMuscleId == null ||
                muscleLinks.any { it.exerciseId == ex.id && it.muscleId == selectedMuscleId }
            val matchEq = equipmentFilter == "Все" || ex.equipment == equipmentFilter
            val matchQ = searchQuery.isBlank() || ex.name.contains(searchQuery, ignoreCase = true)
            matchMuscle && matchEq && matchQ
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(KiloColors.AmoledBlack)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text("БАЗА ЗНАНИЙ", style = KiloColors.SectionCaps)
                        Text(
                            if (activeSection == "EXERCISES") "Упражнения" else "Биомеханика",
                            style = MaterialTheme.typography.headlineMedium
                        )
                    }
                    if (activeSection == "EXERCISES") {
                        Text(
                            "${filteredExercises.size} из ${exercises.size}",
                            fontSize = 12.sp,
                            color = KiloColors.TextMuted,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }
            }

            // Segmented Toggle: Упражнения | Биомеханика
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(KiloColors.Card)
                        .border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("EXERCISES" to "Упражнения", "BIOMECHANICS" to "Биомеханика").forEach { (key, label) ->
                        val active = activeSection == key
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (active) Color(0xFF232B3B) else Color.Transparent)
                                .clickable { activeSection = key }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                label,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active) Color.White else KiloColors.TextMuted
                            )
                        }
                    }
                }
            }

            if (activeSection == "BIOMECHANICS") {
                items(SeedData.biomechanicsGuideCards, key = { it.title }) { card ->
                    Surface(
                        color = KiloColors.Card,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, KiloColors.Hairline, RoundedCornerShape(16.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(card.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(card.subtitle, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF56D8F8))
                            Text(card.body, style = MaterialTheme.typography.bodyMedium, color = KiloColors.TextPrimary)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(KiloColors.CardElevated)
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(card.example, fontSize = 12.sp, color = KiloColors.TextSecondary)
                            }
                        }
                    }
                }
                item {
                    OutlinedButton(
                        onClick = {
                            onAskAi("Объясни мне основы биомеханики в зале на моих упражнениях: какие движения лучше растят мышцы в растяжении, как подбирать углы под мой рост и пропорции?")
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Задать вопрос ИИ-тренеру по биомеханике →", fontSize = 12.sp)
                    }
                }
            } else {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Поиск упражнения...") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Horizontal Muscle Group Pills (with live 7-day load dot!)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MuscleFilterPill(
                            label = "Все",
                            selected = selectedMuscleId == null,
                            dotColor = null,
                            onClick = { selectedMuscleId = null }
                        )
                        SeedData.muscles.forEach { m ->
                            val intensity = weeklyIntensities[m.id] ?: MuscleIntensity.NONE
                            val dot = when (intensity) {
                                MuscleIntensity.HIGH -> KiloColors.Crimson
                                MuscleIntensity.MEDIUM -> KiloColors.Ember
                                MuscleIntensity.LOW -> KiloColors.Amber
                                MuscleIntensity.NONE -> null
                            }
                            MuscleFilterPill(
                                label = m.nameRu,
                                selected = selectedMuscleId == m.id,
                                dotColor = dot,
                                onClick = { selectedMuscleId = if (selectedMuscleId == m.id) null else m.id }
                            )
                        }
                    }
                }

                // Equipment filter chips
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
                            .border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
                            .clickable { activeExercise = ex }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ExerciseThumb(ex.imageUrlsCsv, ex.name, size = 64.dp)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    ex.name,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = KiloColors.TextPrimary,
                                    maxLines = 2
                                )
                                Text(
                                    "${if (primaryNames.isNotBlank()) "$primaryNames · " else ""}${ex.equipment}",
                                    fontSize = 12.sp,
                                    color = KiloColors.TextSecondary,
                                    maxLines = 1
                                )
                                if (ex.resistanceProfile.isNotBlank()) {
                                    Text(
                                        ex.resistanceProfile,
                                        fontSize = 10.sp,
                                        color = Color(0xFF56D8F8)
                                    )
                                }
                            }
                            if (ex.videoUrl.isNotBlank()) {
                                Icon(Icons.Default.PlayCircle, null, tint = KiloColors.Crimson.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }

        if (activeSection == "EXERCISES") {
            FloatingActionButton(
                onClick = { showCreateCustom = true },
                containerColor = KiloColors.Crimson,
                contentColor = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
            ) {
                Icon(Icons.Default.Add, "Своё упражнение")
            }
        }
    }

    activeExercise?.let { ex ->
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
            onDismissRequest = { activeExercise = null },
            containerColor = KiloColors.Surface
        ) {
            ExerciseDetailSheet(
                exercise = ex,
                muscleLinks = exLinks,
                progressPoints = progressPts,
                onSaveNote = { note ->
                    scope.launch {
                        graph.db.exerciseDao().updatePersonalNote(ex.id, note)
                        activeExercise = ex.copy(personalNote = note)
                    }
                },
                onAskAiBiomechanics = { target ->
                    activeExercise = null
                    onAskAi("Объясни биомеханику упражнения «${target.name}» простым языком: какие суставы работают, где пик нагрузки, как подстроить углы под моё тело и какие частые ошибки мешают росту.")
                },
                allExercises = exercises,
                allMuscleLinks = muscleLinks,
                onSelectAnalog = { activeExercise = it }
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

@Composable
private fun MuscleFilterPill(
    label: String,
    selected: Boolean,
    dotColor: Color?,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) Color.White else KiloColors.Card)
            .border(1.dp, if (selected) Color.White else KiloColors.Hairline, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (dotColor != null && !selected) {
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(dotColor))
        }
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.Black else KiloColors.TextPrimary
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
                Text("Целевые мышцы:", fontSize = 12.sp, color = KiloColors.TextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SeedData.muscles.forEach { m ->
                        val sel = m.id in selectedMuscles
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) KiloColors.Crimson else KiloColors.CardElevated)
                                .clickable { selectedMuscles = if (sel) selectedMuscles - m.id else selectedMuscles + m.id }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Text(m.nameRu, fontSize = 11.sp, color = if (sel) Color.White else KiloColors.TextSecondary)
                        }
                    }
                }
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
