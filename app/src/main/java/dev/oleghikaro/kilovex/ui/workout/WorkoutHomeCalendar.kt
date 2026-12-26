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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.oleghikaro.kilovex.data.TemplateExerciseEntity
import dev.oleghikaro.kilovex.data.WorkoutSessionEntity
import dev.oleghikaro.kilovex.data.WorkoutTemplateEntity
import dev.oleghikaro.kilovex.domain.TrainingMath
import dev.oleghikaro.kilovex.service.RestTimerSnapshot
import dev.oleghikaro.kilovex.ui.theme.KiloColors
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val CYAN_HINT = Color(0xFF00E5FF)

@Composable
fun WorkoutCalendarHome(
    templates: List<WorkoutTemplateEntity>,
    allTemplateItems: List<TemplateExerciseEntity>,
    completedSessions: List<WorkoutSessionEntity>,
    recommendedTemplateId: Long?,
    onOpenPreWorkout: (Long?) -> Unit,
    onEditTemplate: (WorkoutTemplateEntity) -> Unit,
    onDeleteTemplate: (WorkoutTemplateEntity) -> Unit,
    onNewTemplate: () -> Unit,
    onOpenSessionResults: (WorkoutSessionEntity) -> Unit,
    onDeleteSession: (WorkoutSessionEntity) -> Unit = {}
) {
    val zone = ZoneId.systemDefault()
    val ruLocale = remember { Locale.forLanguageTag("ru") }
    val today = remember { LocalDate.now(zone) }
    var displayedMonth by remember { mutableStateOf(YearMonth.from(today)) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(today) }
    var sessionToDelete by remember { mutableStateOf<WorkoutSessionEntity?>(null) }

    sessionToDelete?.let { pending ->
        val delFmt = remember { DateTimeFormatter.ofPattern("d MMM", ruLocale).withZone(zone) }
        AlertDialog(
            onDismissRequest = { sessionToDelete = null },
            containerColor = KiloColors.Surface,
            title = { Text("Удалить тренировку?", color = Color.White) },
            text = {
                Text(
                    "«${pending.title}» (${delFmt.format(Instant.ofEpochMilli(pending.startedAt))}) и все её подходы будут удалены навсегда.",
                    color = KiloColors.TextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    sessionToDelete = null
                    onDeleteSession(pending)
                }) {
                    Text("Удалить", color = KiloColors.Crimson, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { sessionToDelete = null }) {
                    Text("Отмена", color = KiloColors.TextSecondary)
                }
            }
        )
    }

    val sessionsByDate = remember(completedSessions) {
        completedSessions.groupBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }
    }
    val thisMonthCount = remember(sessionsByDate, displayedMonth) {
        sessionsByDate.keys.count { YearMonth.from(it) == displayedMonth }
    }
    val streakWeeks = remember(completedSessions) {
        TrainingMath.computeStreakWeeks(completedSessions.map { it.startedAt })
    }
    val weekAgoMs = remember { System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000 }
    val weeklyVolume = remember(completedSessions) {
        completedSessions.filter { it.startedAt >= weekAgoMs }.sumOf { it.totalVolumeKg }
    }

    val nextTemplate = remember(templates, recommendedTemplateId) {
        templates.firstOrNull { it.id == recommendedTemplateId } ?: templates.firstOrNull()
    }
    val routineAccents = remember { listOf(KiloColors.Crimson, KiloColors.Sky, KiloColors.Mint, KiloColors.Ember) }
    val selectedDaySessions = selectedDate?.let { sessionsByDate[it] }.orEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(KiloColors.AmoledBlack),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Minimal Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("График", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(KiloColors.CardElevated)
                        .border(1.dp, KiloColors.Hairline, RoundedCornerShape(12.dp))
                        .clickable { onNewTemplate() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("Программа", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
        }

        // Interactive Monthly Calendar Card
        item {
            Surface(
                color = KiloColors.Card,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, KiloColors.Hairline, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { displayedMonth = displayedMonth.minusMonths(1) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.ChevronLeft, "Пред. месяц", tint = Color.White)
                        }
                        val monthTitle = displayedMonth.month
                            .getDisplayName(TextStyle.FULL_STANDALONE, ruLocale)
                            .replaceFirstChar { it.uppercase() } + " ${displayedMonth.year}"
                        Text(monthTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                        IconButton(onClick = { displayedMonth = displayedMonth.plusMonths(1) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.ChevronRight, "След. месяц", tint = Color.White)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { d ->
                            Text(
                                d,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                fontSize = 11.sp,
                                color = KiloColors.TextMuted
                            )
                        }
                    }

                    val firstDay = displayedMonth.atDay(1)
                    val leadingBlanks = firstDay.dayOfWeek.value - 1
                    val daysInMonth = displayedMonth.lengthOfMonth()
                    val totalCells = ((leadingBlanks + daysInMonth + 6) / 7) * 7

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (week in 0 until totalCells / 7) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (dow in 0..6) {
                                    val cell = week * 7 + dow
                                    val dayNum = cell - leadingBlanks + 1
                                    if (dayNum in 1..daysInMonth) {
                                        val date = displayedMonth.atDay(dayNum)
                                        val trained = sessionsByDate[date]?.isNotEmpty() == true
                                        val isToday = date == today
                                        val isSelected = date == selectedDate
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        trained -> KiloColors.Crimson
                                                        isToday -> KiloColors.CardElevated
                                                        else -> Color.Transparent
                                                    }
                                                )
                                                .border(
                                                    width = if (isSelected || isToday) 1.5.dp else 0.dp,
                                                    color = when {
                                                        isSelected -> CYAN_HINT
                                                        isToday -> Color.White.copy(alpha = 0.55f)
                                                        else -> Color.Transparent
                                                    },
                                                    shape = CircleShape
                                                )
                                                .clickable { selectedDate = date },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = dayNum.toString(),
                                                fontSize = 12.sp,
                                                color = if (trained) Color.White else if (isToday) Color.White else KiloColors.TextSecondary,
                                                fontWeight = if (trained || isToday || isSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    } else {
                                        Spacer(Modifier.weight(1f).aspectRatio(1f))
                                    }
                                }
                            }
                        }
                    }

                    // Clean 3-column inline telemetry footer
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(KiloColors.Hairline))
                    Row(modifier = Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        CalendarMetric("СТРИК", "$streakWeeks нед", KiloColors.Crimson, Modifier.weight(1f))
                        Box(modifier = Modifier.width(1.dp).height(22.dp).background(KiloColors.Hairline))
                        CalendarMetric("ЗА МЕСЯЦ", "$thisMonthCount тр", KiloColors.Ember, Modifier.weight(1f))
                        Box(modifier = Modifier.width(1.dp).height(22.dp).background(KiloColors.Hairline))
                        CalendarMetric("ТОННАЖ 7Д", "${TrainingMath.formatWeight(weeklyVolume / 1000.0)} т", KiloColors.Sky, Modifier.weight(1f))
                    }
                }
            }
        }

        // Selected day trained session summary
        if (selectedDaySessions.isNotEmpty()) {
            item {
                val fmt = remember { DateTimeFormatter.ofPattern("d MMM", ruLocale).withZone(zone) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    selectedDaySessions.forEach { s ->
                        Surface(
                            color = KiloColors.CardElevated,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
                                .clickable { onOpenSessionResults(s) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(s.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${fmt.format(Instant.ofEpochMilli(s.startedAt))} · ${TrainingMath.formatDuration(s.durationSeconds)} · ${TrainingMath.formatWeight(s.totalVolumeKg)} кг",
                                        fontSize = 11.sp,
                                        color = KiloColors.TextMuted
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Отчёт", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = CYAN_HINT)
                                    IconButton(
                                        onClick = { sessionToDelete = s },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            "Удалить тренировку",
                                            tint = KiloColors.Crimson.copy(alpha = 0.8f),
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

        // Primary Launch CTA
        item {
            val hero = nextTemplate
            Button(
                onClick = { onOpenPreWorkout(hero?.id) },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF07090D)),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    val label = hero?.name?.substringBefore(" — ")?.trim()?.let { "Начать $it" } ?: "Начать тренировку"
                    Text(label, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = LocalContentColor.current)
                    if (hero != null) {
                        val items = allTemplateItems.filter { it.templateId == hero.id }
                        val setsN = items.sumOf { it.targetSets }
                        Text(
                            "${items.size} упр · ~${(setsN * 2.8).toInt().coerceAtLeast(20)} мин",
                            fontSize = 11.sp,
                            color = Color.Black.copy(alpha = 0.6f),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Programs / Days Horizontal Carousel
        if (templates.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("МОИ ПРОГРАММЫ", style = KiloColors.SectionCaps)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        templates.forEachIndexed { idx, tpl ->
                            val items = allTemplateItems.filter { it.templateId == tpl.id }
                            val accent = routineAccents[idx % routineAccents.size]
                            var menuOpen by remember { mutableStateOf(false) }

                            Surface(
                                color = KiloColors.Card,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .width(172.dp)
                                    .border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
                                    .clickable { onOpenPreWorkout(tpl.id) }
                            ) {
                                Column {
                                    Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(accent))
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                tpl.name.substringBefore(" — ").trim(),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = KiloColors.TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Box {
                                                Icon(
                                                    Icons.Default.MoreVert,
                                                    "Меню",
                                                    tint = KiloColors.TextMuted,
                                                    modifier = Modifier
                                                        .size(18.dp)
                                                        .clickable { menuOpen = true }
                                                )
                                                DropdownMenu(
                                                    expanded = menuOpen,
                                                    onDismissRequest = { menuOpen = false },
                                                    containerColor = KiloColors.CardElevated
                                                ) {
                                                    DropdownMenuItem(
                                                        text = { Text("Настроить и начать", color = KiloColors.TextPrimary) },
                                                        onClick = { menuOpen = false; onOpenPreWorkout(tpl.id) }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Редактировать", color = KiloColors.TextPrimary) },
                                                        leadingIcon = { Icon(Icons.Default.Edit, null, tint = KiloColors.TextSecondary, modifier = Modifier.size(16.dp)) },
                                                        onClick = { menuOpen = false; onEditTemplate(tpl) }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Удалить", color = KiloColors.Crimson) },
                                                        onClick = { menuOpen = false; onDeleteTemplate(tpl) }
                                                    )
                                                }
                                            }
                                        }
                                        val sub = if (tpl.programName.isNotBlank()) {
                                            "${tpl.programName} · День ${tpl.dayOrder + 1}"
                                        } else {
                                            tpl.description
                                        }
                                        if (sub.isNotBlank()) {
                                            Text(
                                                sub,
                                                fontSize = 10.sp,
                                                color = if (tpl.programName.isNotBlank()) Color(0xFF56D8F8) else KiloColors.TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            "${items.size} упр · ${items.sumOf { it.targetSets }} подх",
                                            fontSize = 10.sp,
                                            color = KiloColors.TextMuted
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
}

@Composable
private fun CalendarMetric(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier.padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
        Text(label, fontSize = 9.sp, letterSpacing = 0.7.sp, color = KiloColors.TextMuted, maxLines = 1)
    }
}

/**
 * Sleek, compact rest timer bar with progress indicator and single-row non-wrapping controls.
 */
@Composable
fun RestTimerBanner(
    timerState: RestTimerSnapshot,
    onAdjust: (Int) -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = if (timerState.totalSeconds > 0) {
        (timerState.remainingSeconds.toFloat() / timerState.totalSeconds.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        color = Color(0xF5151B28),
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, KiloColors.Crimson.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
    ) {
        Column {
            LinearProgressIndicator(
                progress = { progress },
                color = KiloColors.Crimson,
                trackColor = Color(0xFF232B3D),
                modifier = Modifier.fillMaxWidth().height(3.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Timer, null, tint = KiloColors.Crimson, modifier = Modifier.size(18.dp))
                Text(
                    TrainingMath.formatDuration(timerState.remainingSeconds.toLong()),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    softWrap = false,
                    maxLines = 1
                )
                Text(
                    timerState.exerciseName.ifBlank { "Отдых" },
                    fontSize = 12.sp,
                    color = KiloColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TimerPillButton("-15", KiloColors.TextSecondary) { onAdjust(-15) }
                TimerPillButton("+15", KiloColors.Ember) { onAdjust(15) }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(KiloColors.Crimson.copy(alpha = 0.16f))
                        .clickable { onSkip() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Close, "Пропустить", tint = KiloColors.Crimson, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun TimerPillButton(label: String, textColor: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(KiloColors.Card)
            .border(1.dp, KiloColors.Hairline, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = textColor, maxLines = 1, softWrap = false)
    }
}
