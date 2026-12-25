package dev.oleghikaro.kilovex.ui.stats

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.oleghikaro.kilovex.AppGraph
import dev.oleghikaro.kilovex.data.BodyMetricEntity
import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.PhotoStore
import dev.oleghikaro.kilovex.data.SeedData
import dev.oleghikaro.kilovex.data.WorkoutSessionEntity
import dev.oleghikaro.kilovex.domain.TrainingMath
import dev.oleghikaro.kilovex.ui.components.ChartPoint
import dev.oleghikaro.kilovex.ui.components.ProgressChart
import dev.oleghikaro.kilovex.ui.theme.KiloColors
import dev.oleghikaro.kilovex.ui.workout.WorkoutResultsData
import dev.oleghikaro.kilovex.ui.workout.WorkoutResultsScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    graph: AppGraph,
    onAskAi: (String) -> Unit = {},
    showCalendar: Boolean = true,
    showTitle: Boolean = true
) {
    val scope = rememberCoroutineScope()
    val sessions by graph.db.workoutDao().observeCompletedSessions().collectAsState(initial = emptyList())
    val allSets by graph.db.workoutDao().observeAllSets().collectAsState(initial = emptyList())
    val exercises by graph.db.exerciseDao().observeAllExercises().collectAsState(initial = emptyList())
    val muscleLinks by graph.db.exerciseDao().observeAllMuscleLinks().collectAsState(initial = emptyList())
    val bodyMetrics by graph.db.bodyMetricDao().observeAll().collectAsState(initial = emptyList())

    val zone = ZoneId.systemDefault()
    val ruLocale = Locale.forLanguageTag("ru")
    var displayedMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedSession by remember { mutableStateOf<WorkoutSessionEntity?>(null) }

    val sortedChartExercises = remember(exercises, allSets) {
        val freq = mutableMapOf<Long, Pair<Int, Long>>()
        for (ws in allSets) {
            if (!ws.isCompleted) continue
            val cur = freq[ws.exerciseId]
            freq[ws.exerciseId] = ((cur?.first ?: 0) + 1) to maxOf(cur?.second ?: 0L, ws.id)
        }
        exercises.sortedWith(
            compareByDescending<ExerciseEntity> { (freq[it.id]?.first ?: 0) > 0 }
                .thenByDescending { freq[it.id]?.second ?: 0L }
                .thenByDescending { freq[it.id]?.first ?: 0 }
                .thenBy { it.name }
        )
    }
    var selectedExerciseId by remember { mutableStateOf<Long?>(null) }
    val activeChartExerciseId = selectedExerciseId?.takeIf { id -> exercises.any { it.id == id } }
        ?: sortedChartExercises.firstOrNull()?.id
    var metricMode by remember { mutableStateOf("1RM") } // 1RM | WEIGHT | VOLUME
    var periodDays by remember { mutableStateOf(90) } // 30 | 90 | 365 | 0(all)
    var showAddMetric by remember { mutableStateOf(false) }

    val streakDays = remember(sessions) { TrainingMath.computeStreakDays(sessions.map { it.startedAt }) }
    val weekAgo = remember { System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000 }
    val weeklySessions = remember(sessions) { sessions.filter { it.startedAt >= weekAgo } }
    val weeklyVolume = remember(weeklySessions) { weeklySessions.sumOf { it.totalVolumeKg } }
    val totalPRs = remember(allSets) { allSets.count { it.isPR } }

    val sessionsByDate = remember(sessions) {
        sessions.groupBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }
    }
    val thisMonthCount = remember(sessionsByDate, displayedMonth) {
        sessionsByDate.keys.count { YearMonth.from(it) == displayedMonth }
    }

    val weeklyMuscleLoad = remember(weeklySessions, allSets, muscleLinks) {
        val ids = weeklySessions.map { it.id }.toSet()
        val sets = allSets.filter { it.sessionId in ids && it.isCompleted && it.setType != "W" }
        TrainingMath.computeMuscleLoad(sets, muscleLinks)
    }

    val chartPoints = remember(activeChartExerciseId, metricMode, periodDays, sessions, allSets) {
        val exId = activeChartExerciseId ?: return@remember emptyList()
        val cutoff = if (periodDays == 0) 0L else System.currentTimeMillis() - periodDays.toLong() * 24 * 60 * 60 * 1000
        val sessionMap = sessions.filter { it.startedAt >= cutoff }.associateBy { it.id }
        val fmt = DateTimeFormatter.ofPattern("dd.MM").withZone(zone)
        allSets
            .filter { it.exerciseId == exId && it.isCompleted && it.setType != "W" && it.sessionId in sessionMap }
            .groupBy { it.sessionId }
            .mapNotNull { (sId, sets) ->
                val s = sessionMap[sId] ?: return@mapNotNull null
                val v = when (metricMode) {
                    "WEIGHT" -> sets.maxOf { it.weightKg }
                    "VOLUME" -> sets.sumOf { TrainingMath.computeSetVolume(it.weightKg, it.reps, it.setType) }
                    else -> sets.maxOf { TrainingMath.epley1RM(it.weightKg, it.reps) }
                }
                s.startedAt to v
            }
            .sortedBy { it.first }
            .map { ChartPoint(fmt.format(Instant.ofEpochMilli(it.first)), it.second) }
    }

    val weightPoints = remember(bodyMetrics) {
        val fmt = DateTimeFormatter.ofPattern("dd.MM").withZone(zone)
        bodyMetrics.sortedBy { it.dateMillis }.map { ChartPoint(fmt.format(Instant.ofEpochMilli(it.dateMillis)), it.weightKg) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(KiloColors.AmoledBlack),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (showTitle) {
            item {
                Text("Прогресс и аналитика", style = MaterialTheme.typography.headlineMedium)
            }
        }

        // KPI grid
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KpiCard("Стрик", "$streakDays дн.", KiloColors.Crimson, Modifier.weight(1f))
                KpiCard("За месяц", "$thisMonthCount тр.", KiloColors.Ember, Modifier.weight(1f))
                KpiCard("Тоннаж 7д", "${TrainingMath.formatWeight(weeklyVolume / 1000.0)} т", KiloColors.Sky, Modifier.weight(1f))
                KpiCard("PR всего", "$totalPRs", KiloColors.Mint, Modifier.weight(1f))
            }
        }

        // Calendar (hidden when shown inside Body tab because Calendar is now Home)
        if (showCalendar) item {
            Surface(
                color = KiloColors.Card,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Border, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { displayedMonth = displayedMonth.minusMonths(1) }) {
                            Icon(Icons.Default.ChevronLeft, null)
                        }
                        val monthTitle = displayedMonth.month.getDisplayName(TextStyle.FULL_STANDALONE, ruLocale)
                            .replaceFirstChar { it.uppercase() } + " ${displayedMonth.year}"
                        Text(monthTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        IconButton(onClick = { displayedMonth = displayedMonth.plusMonths(1) }) {
                            Icon(Icons.Default.ChevronRight, null)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { d ->
                            Text(d, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp, color = KiloColors.TextMuted)
                        }
                    }
                    Spacer(Modifier.height(6.dp))

                    val firstDay = displayedMonth.atDay(1)
                    val leadingBlanks = firstDay.dayOfWeek.value - 1
                    val daysInMonth = displayedMonth.lengthOfMonth()
                    val totalCells = ((leadingBlanks + daysInMonth + 6) / 7) * 7
                    val today = LocalDate.now(zone)

                    for (week in 0 until totalCells / 7) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (dow in 0..6) {
                                val cell = week * 7 + dow
                                val dayNum = cell - leadingBlanks + 1
                                if (dayNum in 1..daysInMonth) {
                                    val date = displayedMonth.atDay(dayNum)
                                    val daySessions = sessionsByDate[date].orEmpty()
                                    val trained = daySessions.isNotEmpty()
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    trained -> KiloColors.Crimson
                                                    date == today -> KiloColors.CardElevated
                                                    else -> Color.Transparent
                                                }
                                            )
                                            .clickable(enabled = trained) { selectedSession = daySessions.first() },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = dayNum.toString(),
                                            fontSize = 12.sp,
                                            color = if (trained) Color.White else KiloColors.TextSecondary,
                                            fontWeight = if (trained || date == today) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f).aspectRatio(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Exercise Progress Chart
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("График прогрессии", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    sortedChartExercises.take(25).forEach { ex ->
                        FilterChip(
                            selected = activeChartExerciseId == ex.id,
                            onClick = { selectedExerciseId = ex.id },
                            label = { Text(ex.name.split(" ").take(2).joinToString(" "), fontSize = 11.sp) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("1RM" to "1ПМ", "WEIGHT" to "Макс. вес", "VOLUME" to "Объём").forEach { (k, label) ->
                        FilterChip(selected = metricMode == k, onClick = { metricMode = k }, label = { Text(label, fontSize = 11.sp) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(30 to "1М", 90 to "3М", 365 to "1Г", 0 to "Всё").forEach { (d, label) ->
                        FilterChip(selected = periodDays == d, onClick = { periodDays = d }, label = { Text(label, fontSize = 11.sp) })
                    }
                }
                ProgressChart(points = chartPoints, unit = "кг")
            }
        }

        // Weekly muscle volume bars
        item {
            Surface(
                color = KiloColors.Card,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Border, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Объём по мышцам (7 дней)", style = MaterialTheme.typography.titleMedium)
                    val sorted = SeedData.muscles
                        .map { it to (weeklyMuscleLoad[it.id] ?: 0f) }
                        .sortedByDescending { it.second }
                        .take(8)
                    val maxLoad = (sorted.maxOfOrNull { it.second } ?: 1f).coerceAtLeast(10f)
                    sorted.forEach { (m, load) ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(m.nameRu, fontSize = 12.sp, color = KiloColors.TextPrimary)
                                Text(String.format(Locale.US, "%.1f подх.", load), fontSize = 12.sp, color = KiloColors.TextSecondary)
                            }
                            LinearProgressIndicator(
                                progress = { (load / maxLoad).coerceIn(0f, 1f) },
                                color = when {
                                    load >= 10f -> KiloColors.Crimson
                                    load >= 4f -> KiloColors.Ember
                                    load > 0f -> KiloColors.Amber
                                    else -> KiloColors.MuscleIdle
                                },
                                trackColor = KiloColors.CardElevated,
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }
        }

        // Body metrics
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Замеры тела", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { showAddMetric = true }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                    Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Замер", fontSize = 12.sp)
                }
            }
        }

        item {
            ProgressChart(points = weightPoints, unit = "кг", accentColor = KiloColors.Sky)
        }

        items(bodyMetrics.take(8), key = { it.id }) { m ->
            val fmt = DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(zone)
            Surface(color = KiloColors.Card, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "${TrainingMath.formatWeight(m.weightKg)} кг" + (m.bodyFatPercent?.let { " • $it% жира" } ?: ""),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                        val meas = listOfNotNull(
                            m.chestCm?.let { "Грудь $it" },
                            m.waistCm?.let { "Талия $it" },
                            m.bicepsCm?.let { "Биц $it" },
                            m.thighCm?.let { "Бедро $it" }
                        ).joinToString(" • ")
                        Text(
                            fmt.format(Instant.ofEpochMilli(m.dateMillis)) + if (meas.isNotBlank()) " — $meas см" else "",
                            fontSize = 12.sp,
                            color = KiloColors.TextSecondary
                        )
                    }
                    m.photoUri?.let { uri ->
                        AsyncImage(
                            model = uri,
                            contentDescription = "Фото прогресса",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp))
                        )
                    }
                }
            }
        }
    }

    selectedSession?.let { s ->
        val exById = remember(exercises) { exercises.associateBy { it.id } }
        val sSets = remember(s.id, allSets) { allSets.filter { it.sessionId == s.id && it.isCompleted } }
        val resultsData = remember(s, sSets, exById, muscleLinks) {
            WorkoutResultsData.fromSession(s, sSets, exById, muscleLinks)
        }
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { selectedSession = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            WorkoutResultsScreen(
                data = resultsData,
                onDone = { selectedSession = null },
                onAskAi = { prompt ->
                    selectedSession = null
                    onAskAi(prompt)
                },
                onDeleteSession = {
                    val sId = s.id
                    selectedSession = null
                    scope.launch {
                        graph.db.workoutDao().deleteSessionById(sId)
                    }
                }
            )
        }
    }

    if (showAddMetric) {
        AddBodyMetricDialog(
            parentScope = scope,
            onDismiss = { showAddMetric = false },
            onSave = { metric ->
                showAddMetric = false
                scope.launch { graph.db.bodyMetricDao().insert(metric) }
            }
        )
    }
}

@Composable
private fun KpiCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        color = KiloColors.Card,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.border(1.dp, KiloColors.Border, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, color = color, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1)
            Text(label, color = KiloColors.TextMuted, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
private fun AddBodyMetricDialog(
    parentScope: CoroutineScope,
    onDismiss: () -> Unit,
    onSave: (BodyMetricEntity) -> Unit
) {
    var weight by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    var chest by remember { mutableStateOf("") }
    var waist by remember { mutableStateOf("") }
    var biceps by remember { mutableStateOf("") }
    var thigh by remember { mutableStateOf("") }
    var photoUri by remember { mutableStateOf<String?>(null) }
    var copyingPhoto by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var validationError by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            copyingPhoto = true
            val copy = PhotoStore.import(context, uri)
            if (copy != null) {
                PhotoStore.delete(context, photoUri)
                photoUri = copy
                validationError = null
            } else {
                validationError = "Не удалось прочитать фото"
            }
            copyingPhoto = false
        }
    }

    fun dismiss() {
        parentScope.launch { PhotoStore.delete(context, photoUri) }
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = ::dismiss,
        containerColor = KiloColors.Card,
        title = { Text("Новый замер") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = weight, onValueChange = { weight = it; validationError = null },
                    label = { Text("Вес тела (кг, 30–250) *") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    value = fat, onValueChange = { fat = it; validationError = null },
                    label = { Text("% жира (3–60)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = chest, onValueChange = { chest = it; validationError = null }, label = { Text("Грудь") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = waist, onValueChange = { waist = it; validationError = null }, label = { Text("Талия") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = biceps, onValueChange = { biceps = it; validationError = null }, label = { Text("Бицепс") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(value = thigh, onValueChange = { thigh = it; validationError = null }, label = { Text("Бедро") }, singleLine = true, modifier = Modifier.weight(1f), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
                if (validationError != null) {
                    Text(validationError!!, fontSize = 11.sp, color = KiloColors.Crimson)
                }
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.PhotoCamera, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (photoUri != null) "Фото выбрано ✓" else "Прикрепить фото прогресса", fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !copyingPhoto && weight.replace(',', '.').toDoubleOrNull() != null,
                onClick = {
                    val w = weight.replace(',', '.').toDouble()
                    val f = fat.replace(',', '.').toDoubleOrNull()
                    val c = chest.replace(',', '.').toDoubleOrNull()
                    val wa = waist.replace(',', '.').toDoubleOrNull()
                    val bi = biceps.replace(',', '.').toDoubleOrNull()
                    val th = thigh.replace(',', '.').toDoubleOrNull()
                    val badMeasure = listOfNotNull(c, wa, bi, th).any { it < 15.0 || it > 220.0 }
                    when {
                        w < TrainingMath.MIN_BODY_WEIGHT_KG || w > TrainingMath.MAX_BODY_WEIGHT_KG ->
                            validationError = "Укажи реальный вес тела: 30–250 кг"
                        f != null && (f < 3.0 || f > 60.0) ->
                            validationError = "% жира должен быть в пределах 3–60%"
                        badMeasure ->
                            validationError = "Обхваты должны быть в пределах 15–220 см"
                        else -> onSave(
                            BodyMetricEntity(
                                dateMillis = System.currentTimeMillis(),
                                weightKg = w,
                                bodyFatPercent = f,
                                chestCm = c,
                                waistCm = wa,
                                bicepsCm = bi,
                                thighCm = th,
                                photoUri = photoUri
                            )
                        )
                    }
                }
            ) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = ::dismiss) { Text("Отмена") }
        }
    )
}
