package dev.oleghikaro.kilovex.ui.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.WorkoutSetEntity
import dev.oleghikaro.kilovex.domain.TrainingMath
import dev.oleghikaro.kilovex.ui.theme.KiloColors
import java.util.Locale

private data class EffortOption(
    val label: String,
    val setType: String,
    val rir: Int?,
    val color: Color
)

private val EFFORT_OPTIONS = listOf(
    EffortOption("Размин.", "W", null, Color(0xFF64748B)),
    EffortOption("Низкое", "N", 3, Color(0xFF38BDF8)),
    EffortOption("Среднее", "N", 2, Color(0xFFF59E0B)),
    EffortOption("Высокое", "N", 1, Color(0xFFFF6B35)),
    EffortOption("Максим.", "F", 0, Color(0xFFFF3B5C))
)

@Composable
fun SetEditorSheetContent(
    exercise: ExerciseEntity,
    set: WorkoutSetEntity,
    useLbs: Boolean,
    onToggleUnit: (Boolean) -> Unit,
    onSave: (weightKg: Double, reps: Int, setType: String, rir: Int?) -> Unit,
    onComplete: (weightKg: Double, reps: Int, setType: String, rir: Int?) -> Unit,
    onDelete: () -> Unit
) {
    val maxWeightKg = remember(exercise.name, exercise.equipment) {
        TrainingMath.maxRealisticWeightKg(exercise.name, exercise.equipment)
    }
    var weightKg by remember(set.id) {
        mutableDoubleStateOf(TrainingMath.sanitizeWeight(set.weightKg, maxWeightKg))
    }
    var weightText by remember(set.id, useLbs) {
        val display = if (useLbs) TrainingMath.kgToLb(weightKg) else weightKg
        mutableStateOf(if (display == 0.0) "0" else TrainingMath.formatWeight(display))
    }
    var reps by remember(set.id) {
        mutableIntStateOf(TrainingMath.sanitizeReps(set.reps))
    }
    var repsText by remember(set.id) {
        mutableStateOf(reps.toString())
    }
    var stepDisplay by remember(useLbs) {
        mutableDoubleStateOf(if (useLbs) 5.0 else 2.5)
    }
    var selectedEffortIdx by remember(set.id) {
        val idx = when {
            set.setType == "W" -> 0
            set.setType == "F" || set.rir == 0 -> 4
            set.rir == 1 -> 3
            set.rir == 3 -> 1
            else -> 2
        }
        mutableIntStateOf(idx)
    }
    var limitWarning by remember { mutableStateOf<String?>(null) }

    val unitLabel = if (useLbs) "lb" else "кг"
    val maxDisplay = if (useLbs) TrainingMath.kgToLb(maxWeightKg) else maxWeightKg
    val currentEffort = EFFORT_OPTIONS[selectedEffortIdx]
    val liveVolumeKg = TrainingMath.computeSetVolume(weightKg, reps, currentEffort.setType)
    val live1RmKg = if (currentEffort.setType == "W") 0.0 else TrainingMath.epley1RM(weightKg, reps)

    fun applyDisplayWeight(rawDisplay: Double) {
        val sanitizedDisplay = if (rawDisplay.isNaN() || rawDisplay.isInfinite()) 0.0 else rawDisplay
        val rawKg = if (useLbs) TrainingMath.lbToKg(sanitizedDisplay) else sanitizedDisplay
        if (rawKg > maxWeightKg) {
            weightKg = maxWeightKg
            weightText = TrainingMath.formatWeight(if (useLbs) TrainingMath.kgToLb(maxWeightKg) else maxWeightKg)
            limitWarning = "Лимит для «${exercise.name}»: ${TrainingMath.formatWeight(maxDisplay)} $unitLabel"
        } else {
            val clamped = rawKg.coerceAtLeast(0.0)
            weightKg = clamped
            val shown = if (useLbs) TrainingMath.kgToLb(clamped) else clamped
            weightText = if (shown == 0.0) "0" else TrainingMath.formatWeight(shown)
            limitWarning = null
        }
    }

    fun applyReps(raw: Int) {
        if (raw > TrainingMath.MAX_REPS_PER_SET) {
            reps = TrainingMath.MAX_REPS_PER_SET
            repsText = reps.toString()
            limitWarning = "Максимум ${TrainingMath.MAX_REPS_PER_SET} повторений за подход"
        } else {
            reps = raw.coerceAtLeast(0)
            repsText = reps.toString()
            limitWarning = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Подход ${set.setNumber}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    exercise.name,
                    fontSize = 13.sp,
                    color = KiloColors.TextSecondary,
                    maxLines = 1
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.DeleteOutline, "Удалить подход", tint = KiloColors.Crimson)
            }
        }

        // Weight stepper section
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(KiloColors.Card)
                        .border(1.dp, KiloColors.Hairline, RoundedCornerShape(8.dp))
                        .clickable { onToggleUnit(!useLbs) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (exercise.equipment.equals("Свой вес", ignoreCase = true)) "Доп. вес, $unitLabel" else "Вес, $unitLabel",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = KiloColors.TextPrimary
                    )
                    Text(
                        "⇄ ${if (useLbs) "кг" else "lb"}",
                        fontSize = 11.sp,
                        color = Color(0xFF56D8F8)
                    )
                }

                // Quick step selector
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val steps = if (useLbs) listOf(2.5, 5.0, 10.0) else listOf(1.0, 2.5, 5.0)
                    steps.forEach { st ->
                        val active = kotlin.math.abs(stepDisplay - st) < 0.01
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) Color(0xFF283142) else KiloColors.Card)
                                .border(1.dp, if (active) Color(0xFF56D8F8).copy(alpha = 0.6f) else KiloColors.Hairline, RoundedCornerShape(8.dp))
                                .clickable { stepDisplay = st }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                "±${TrainingMath.formatWeight(st)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) Color.White else KiloColors.TextMuted
                            )
                        }
                    }
                }
            }

            Surface(
                color = KiloColors.Card,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(KiloColors.CardElevated)
                            .clickable {
                                val cur = weightText.replace(',', '.').toDoubleOrNull() ?: 0.0
                                applyDisplayWeight(cur - stepDisplay)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Remove, "Уменьшить вес", tint = Color.White, modifier = Modifier.size(26.dp))
                    }

                    BasicTextField(
                        value = weightText,
                        onValueChange = { txt ->
                            val clean = txt.replace(',', '.')
                            if (clean.isEmpty()) {
                                weightText = ""
                                weightKg = 0.0
                                limitWarning = null
                            } else if (clean.matches(Regex("""^\d{0,4}(\.\d{0,2})?$"""))) {
                                val parsed = clean.toDoubleOrNull()
                                if (parsed != null) {
                                    val asKg = if (useLbs) TrainingMath.lbToKg(parsed) else parsed
                                    if (asKg > maxWeightKg) {
                                        weightKg = maxWeightKg
                                        weightText = TrainingMath.formatWeight(maxDisplay)
                                        limitWarning = "Лимит для «${exercise.name}»: ${TrainingMath.formatWeight(maxDisplay)} $unitLabel"
                                    } else {
                                        weightKg = asKg
                                        weightText = clean
                                        limitWarning = null
                                    }
                                } else {
                                    weightText = clean
                                }
                            } else {
                                limitWarning = "Нереалистичный вес (макс. ${TrainingMath.formatWeight(maxDisplay)} $unitLabel)"
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = TextStyle(
                            color = Color.White,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            fontFeatureSettings = "tnum"
                        ),
                        cursorBrush = SolidColor(KiloColors.Crimson),
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                    )

                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(KiloColors.CardElevated)
                            .clickable {
                                val cur = weightText.replace(',', '.').toDoubleOrNull() ?: 0.0
                                applyDisplayWeight(cur + stepDisplay)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Add, "Увеличить вес", tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    if (exercise.equipment.contains("Гантели", ignoreCase = true)) {
                        "Указывай вес одной гантели или суммарный — как привык"
                    } else {
                        "Макс. для этого упр.: ${TrainingMath.formatWeight(maxDisplay)} $unitLabel"
                    },
                    fontSize = 11.sp,
                    color = KiloColors.TextMuted
                )
            }
        }

        // Reps stepper section
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Повторения", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = KiloColors.TextSecondary)
            Surface(
                color = KiloColors.Card,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(KiloColors.CardElevated)
                            .clickable { applyReps((repsText.toIntOrNull() ?: 0) - 1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Remove, "Уменьшить повторения", tint = Color.White, modifier = Modifier.size(26.dp))
                    }

                    BasicTextField(
                        value = repsText,
                        onValueChange = { txt ->
                            val digits = txt.filter { it.isDigit() }
                            if (digits.isEmpty()) {
                                repsText = ""
                                reps = 0
                                limitWarning = null
                            } else {
                                val parsed = digits.take(4).toIntOrNull() ?: 0
                                applyReps(parsed)
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = TextStyle(
                            color = Color.White,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            fontFeatureSettings = "tnum"
                        ),
                        cursorBrush = SolidColor(KiloColors.Crimson),
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                    )

                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(KiloColors.CardElevated)
                            .clickable { applyReps((repsText.toIntOrNull() ?: 0) + 1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Add, "Увеличить повторения", tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                }
            }
        }

        if (limitWarning != null) {
            Text(
                limitWarning!!,
                fontSize = 12.sp,
                color = KiloColors.Amber,
                fontWeight = FontWeight.Medium
            )
        }

        // GymUp-style segmented Effort ("Усилие") bar
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Усилие", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = KiloColors.TextSecondary)
                Text(
                    when (selectedEffortIdx) {
                        0 -> "Разминочный (не идёт в тоннаж)"
                        1 -> "В запасе ~3 повт."
                        2 -> "В запасе ~2 повт."
                        3 -> "В запасе ~1 повт."
                        else -> "В отказ (0 в запасе)"
                    },
                    fontSize = 11.sp,
                    color = currentEffort.color
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(KiloColors.Card)
                    .border(1.dp, KiloColors.Hairline, RoundedCornerShape(12.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                EFFORT_OPTIONS.forEachIndexed { idx, opt ->
                    val selected = selectedEffortIdx == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) opt.color.copy(alpha = 0.24f) else Color.Transparent)
                            .border(
                                width = if (selected) 1.dp else 0.dp,
                                color = if (selected) opt.color.copy(alpha = 0.7f) else Color.Transparent,
                                shape = RoundedCornerShape(9.dp)
                            )
                            .clickable { selectedEffortIdx = idx }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            opt.label,
                            fontSize = 10.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) Color.White else KiloColors.TextMuted,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Live stats bar
        val displayVol = if (useLbs) TrainingMath.kgToLb(liveVolumeKg) else liveVolumeKg
        val display1Rm = if (useLbs) TrainingMath.kgToLb(live1RmKg) else live1RmKg
        val volLabel = if (displayVol >= 1000.0 && !useLbs) {
            String.format(Locale.US, "%.2f т", displayVol / 1000.0)
        } else {
            "${TrainingMath.formatWeight(displayVol)} $unitLabel"
        }
        Surface(
            color = KiloColors.Card,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(12.dp))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Статистика подхода", fontSize = 12.sp, color = KiloColors.TextMuted)
                Text(
                    "Тоннаж: $volLabel · 1ПМ: ${TrainingMath.formatWeight(display1Rm)} $unitLabel",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = KiloColors.TextPrimary
                )
            }
        }

        val canComplete = currentEffort.setType == "W" || reps > 0
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val safeWeight = TrainingMath.sanitizeWeight(weightKg, maxWeightKg)
                    val safeReps = TrainingMath.sanitizeReps(reps)
                    onSave(safeWeight, safeReps, currentEffort.setType, currentEffort.rir)
                },
                modifier = Modifier.weight(1f).height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text("Сохранить", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Color.White)
            }
            Button(
                onClick = {
                    val safeWeight = TrainingMath.sanitizeWeight(weightKg, maxWeightKg)
                    val safeReps = TrainingMath.sanitizeReps(reps)
                    onComplete(safeWeight, safeReps, currentEffort.setType, currentEffort.rir)
                },
                enabled = canComplete,
                modifier = Modifier.weight(1.35f).height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = KiloColors.Mint,
                    contentColor = Color(0xFF06130E)
                )
            ) {
                Icon(Icons.Default.Check, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (set.isCompleted) "Обновить" else "Выполнил",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = LocalContentColor.current
                )
            }
        }
    }
}
