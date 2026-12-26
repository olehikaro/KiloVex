package dev.oleghikaro.kilovex.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.ExerciseMuscleCrossRef
import dev.oleghikaro.kilovex.data.SeedData
import dev.oleghikaro.kilovex.domain.MuscleIntensity
import dev.oleghikaro.kilovex.domain.TrainingMath
import dev.oleghikaro.kilovex.ui.theme.KiloColors
import java.util.Locale

private val BACK_MUSCLES = setOf(
    "traps", "lats", "mid_back", "lower_back", "rear_delts", "triceps", "glutes", "hamstrings", "calves"
)

fun firstImageUrl(csv: String): String? =
    csv.split(',').map { it.trim() }.firstOrNull { it.isNotEmpty() }

fun allImageUrls(csv: String): List<String> =
    csv.split(',').map { it.trim() }.filter { it.isNotEmpty() }

@Composable
fun ExerciseThumb(
    imageUrlsCsv: String,
    contentDescription: String,
    size: Dp = 64.dp,
    modifier: Modifier = Modifier
) {
    val url = remember(imageUrlsCsv) { firstImageUrl(imageUrlsCsv) }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(KiloColors.CardElevated)
            .border(1.dp, KiloColors.Hairline, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (url != null) {
            SubcomposeAsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    Icon(Icons.Default.FitnessCenter, null, tint = KiloColors.TextMuted.copy(alpha = 0.5f), modifier = Modifier.size(22.dp))
                },
                error = {
                    Icon(Icons.Default.FitnessCenter, null, tint = KiloColors.TextMuted.copy(alpha = 0.5f), modifier = Modifier.size(22.dp))
                }
            )
        } else {
            Icon(Icons.Default.FitnessCenter, null, tint = KiloColors.TextMuted.copy(alpha = 0.6f), modifier = Modifier.size(22.dp))
        }
    }
}

@Composable
fun MuscleExercisesSheetContent(
    muscleNameRu: String,
    funcRu: String,
    effectiveSets: Float,
    exercisesWithRole: List<Pair<ExerciseEntity, String>>, // role: PRIMARY | SECONDARY | STABILIZER
    onPickExercise: (ExerciseEntity) -> Unit,
    subtitleOverride: String? = null,
    onAddToWorkout: ((ExerciseEntity) -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(muscleNameRu, style = MaterialTheme.typography.titleLarge)
            if (funcRu.isNotBlank()) {
                Text(funcRu, fontSize = 12.sp, color = Color(0xFF56D8F8))
            }
            Text(
                subtitleOverride ?: "${exercisesWithRole.size} упр.  ·  ${String.format(Locale.US, "%.1f", effectiveSets)} эфф. подх. за период",
                fontSize = 12.sp,
                color = KiloColors.TextSecondary,
                modifier = Modifier.padding(top = 1.dp)
            )
        }

        if (exercisesWithRole.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(KiloColors.Card),
                contentAlignment = Alignment.Center
            ) {
                Text("Нет упражнений для этой мышцы", color = KiloColors.TextMuted, fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(exercisesWithRole, key = { it.first.id }) { (ex, role) ->
                    val (roleLabel, roleColor) = when (role) {
                        "PRIMARY" -> "Целевая" to KiloColors.Crimson
                        "SECONDARY" -> "Дополн." to KiloColors.Ember
                        else -> "Стабил." to KiloColors.Amber
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(KiloColors.Card)
                            .border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
                            .clickable { onPickExercise(ex) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ExerciseThumb(ex.imageUrlsCsv, ex.name, size = 68.dp)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                ex.name,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = KiloColors.TextPrimary,
                                maxLines = 2
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(roleColor.copy(alpha = 0.16f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(roleLabel, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = roleColor)
                                }
                                Text(ex.equipment, fontSize = 11.sp, color = KiloColors.TextMuted)
                            }
                        }
                        if (onAddToWorkout != null) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(KiloColors.Crimson.copy(alpha = 0.18f))
                                    .border(1.dp, KiloColors.Crimson.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .clickable { onAddToWorkout(ex) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Add, "В тренировку", tint = KiloColors.Crimson, modifier = Modifier.size(18.dp))
                            }
                        } else if (ex.videoUrl.isNotBlank()) {
                            Icon(Icons.Default.PlayCircle, null, tint = KiloColors.TextMuted, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseDetailSheet(
    exercise: ExerciseEntity,
    muscleLinks: List<ExerciseMuscleCrossRef>,
    progressPoints: List<ChartPoint>,
    onSaveNote: (String) -> Unit,
    onAskAiBiomechanics: ((ExerciseEntity) -> Unit)? = null,
    allExercises: List<ExerciseEntity> = emptyList(),
    allMuscleLinks: List<ExerciseMuscleCrossRef> = emptyList(),
    onSelectAnalog: ((ExerciseEntity) -> Unit)? = null,
    actionButtonLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var noteDraft by remember(exercise.id, exercise.personalNote) { mutableStateOf(exercise.personalNote) }
    val videoId = remember(exercise.videoUrl) { TrainingMath.extractYouTubeVideoId(exercise.videoUrl) }
    val images = remember(exercise.imageUrlsCsv) { allImageUrls(exercise.imageUrlsCsv) }

    val byRole = remember(muscleLinks) { muscleLinks.groupBy { it.role } }
    val mapIntensities = remember(muscleLinks) {
        muscleLinks.associate { it.muscleId to TrainingMath.intensityForRole(it.role) }
    }
    val initialView = remember(muscleLinks) {
        val prim = muscleLinks.filter { it.role == "PRIMARY" }.map { it.muscleId }
        val backCount = prim.count { it in BACK_MUSCLES }
        if (prim.isNotEmpty() && backCount >= (prim.size + 1) / 2) "back" else "front"
    }
    var cameraCmd by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var camNonce by remember { mutableIntStateOf(0) }

    val analogs = remember(exercise.id, muscleLinks, allExercises, allMuscleLinks) {
        if (allExercises.isEmpty() || allMuscleLinks.isEmpty()) emptyList()
        else {
            val myPrimary = muscleLinks.filter { it.role == "PRIMARY" }.map { it.muscleId }.toSet()
            if (myPrimary.isEmpty()) emptyList()
            else {
                val linksByEx = allMuscleLinks.groupBy { it.exerciseId }
                allExercises
                    .filter { it.id != exercise.id }
                    .mapNotNull { candidate ->
                        val cPrim = linksByEx[candidate.id].orEmpty()
                            .filter { it.role == "PRIMARY" }
                            .map { it.muscleId }
                            .toSet()
                        val overlap = cPrim.intersect(myPrimary).size
                        if (overlap == 0) null
                        else {
                            val diffEquipBonus = if (candidate.equipment != exercise.equipment) 1 else 0
                            Triple(candidate, overlap, diffEquipBonus)
                        }
                    }
                    .sortedWith(compareByDescending<Triple<ExerciseEntity, Int, Int>> { it.second }.thenByDescending { it.third })
                    .take(4)
                    .map { it.first }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(exercise.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(exercise.equipment, color = KiloColors.Ember, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    if (exercise.resistanceProfile.isNotBlank()) {
                        Text("· ${exercise.resistanceProfile}", color = Color(0xFF56D8F8), fontSize = 12.sp)
                    }
                }
            }
        }

        // Optional primary action button (when opened from CategorizedExercisePicker)
        if (actionButtonLabel != null && onActionClick != null) {
            Button(
                onClick = onActionClick,
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF07090D))
            ) {
                Text(actionButtonLabel, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = LocalContentColor.current)
            }
        }

        // Start & Finish real technique photos
        if (images.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                images.take(2).forEachIndexed { idx, url ->
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.15f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(KiloColors.Card)
                                .border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            SubcomposeAsyncImage(
                                model = url,
                                contentDescription = if (idx == 0) "Старт" else "Финиш",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                loading = {
                                    Icon(Icons.Default.FitnessCenter, null, tint = KiloColors.TextMuted.copy(alpha = 0.4f), modifier = Modifier.size(28.dp))
                                },
                                error = {
                                    Text("Нет сети", fontSize = 11.sp, color = KiloColors.TextMuted)
                                }
                            )
                        }
                        Text(
                            if (idx == 0) "ФАЗА 1 · СТАРТ" else "ФАЗА 2 · ФИНИШ",
                            style = KiloColors.SectionCaps,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }

        // Clean Target / Secondary / Stabilizer Muscle Breakdown (like GymUp!)
        if (byRole.isNotEmpty()) {
            Surface(
                color = KiloColors.Card,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(
                        Triple("PRIMARY", "ЦЕЛЕВЫЕ МЫШЦЫ", KiloColors.Crimson),
                        Triple("SECONDARY", "ДОПОЛНИТЕЛЬНЫЕ МЫШЦЫ", KiloColors.Ember),
                        Triple("STABILIZER", "СТАБИЛИЗАТОРЫ", KiloColors.Amber)
                    ).forEach { (role, header, color) ->
                        val refs = byRole[role].orEmpty()
                        if (refs.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(header, style = KiloColors.SectionCaps, fontSize = 10.sp, color = color)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    refs.forEach { ref ->
                                        val name = SeedData.muscleNameMap[ref.muscleId] ?: ref.muscleId
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(color.copy(alpha = 0.16f))
                                                .border(1.dp, color.copy(alpha = 0.38f), RoundedCornerShape(8.dp))
                                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                        ) {
                                            Text(name, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = color)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Interactive 3D Worked-Muscles Map (like GymUp, but in REAL 3D!)
        if (mapIntensities.isNotEmpty()) {
            Surface(
                color = KiloColors.Card,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("СХЕМА ЗАДЕЙСТВОВАННЫХ МЫШЦ", style = KiloColors.SectionCaps)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            LegendMini(KiloColors.Crimson, "Целевые")
                            LegendMini(KiloColors.Ember, "Дополнительные")
                            LegendMini(KiloColors.Amber, "Стабилизаторы")
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, KiloColors.Hairline, RoundedCornerShape(12.dp))
                    ) {
                        Body3DView(
                            intensities = mapIntensities,
                            selectedGroupId = null,
                            isolateMode = false,
                            selectWholeGroup = false,
                            allowParentVerticalScroll = true,
                            initialView = initialView,
                            cameraCommand = cameraCmd,
                            onMuscleTapped = {},
                            onMuscleCleared = {},
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(0xB80E121B))
                                .border(1.dp, KiloColors.Hairline, CircleShape)
                                .clickable {
                                    camNonce++
                                    cameraCmd = "flip" to camNonce
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Sync, "Повернуть 180°", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Biomechanics card (offline)
        if (exercise.resistanceProfile.isNotBlank() || exercise.biomechanicsJoint.isNotBlank() || exercise.biomechanicsAngles.isNotBlank()) {
            val profileColor = when (exercise.resistanceProfile) {
                "В растяжении" -> KiloColors.Crimson
                "В середине" -> KiloColors.Ember
                "В сокращении" -> KiloColors.Amber
                else -> KiloColors.Sky
            }
            Surface(
                color = KiloColors.Card,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("БИОМЕХАНИКА", style = KiloColors.SectionCaps)
                        if (exercise.resistanceProfile.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(profileColor.copy(alpha = 0.16f))
                                    .border(1.dp, profileColor.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(exercise.resistanceProfile, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = profileColor)
                            }
                        }
                    }
                    if (exercise.biomechanicsJoint.isNotBlank()) {
                        Text("Что и как работает", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = KiloColors.TextMuted)
                        Text(exercise.biomechanicsJoint, style = MaterialTheme.typography.bodyMedium, color = KiloColors.TextPrimary)
                    }
                    if (exercise.biomechanicsAngles.isNotBlank()) {
                        Text("Углы и пропорции", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = KiloColors.TextMuted, modifier = Modifier.padding(top = 2.dp))
                        Text(exercise.biomechanicsAngles, style = MaterialTheme.typography.bodyMedium, color = KiloColors.TextSecondary)
                    }
                    if (onAskAiBiomechanics != null) {
                        OutlinedButton(
                            onClick = { onAskAiBiomechanics(exercise) },
                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
                        ) {
                            Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Разобрать биомеханику с ИИ →", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Clean YouTube preview card (supports direct watch URLs & YouTube search links)
        if (exercise.videoUrl.isNotBlank()) {
            val openVideo = {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(exercise.videoUrl)))
                }
                Unit
            }
            if (videoId != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF141926), Color(0xFF0A0D14))))
                        .border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
                        .clickable { openVideo() },
                    contentAlignment = Alignment.Center
                ) {
                    SubcomposeAsyncImage(
                        model = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                        contentDescription = "Превью видео: ${exercise.name}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = { Box(Modifier.fillMaxSize().background(Color(0xFF101520))) },
                        error = { Box(Modifier.fillMaxSize().background(Color(0xFF101520))) }
                    )
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.34f)))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(KiloColors.Crimson)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.PlayCircle, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Text("Смотреть на YouTube", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                OutlinedButton(
                    onClick = openVideo,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Найти видео техники на YouTube", fontSize = 13.sp)
                }
            }
        }

        // Instructions & mistakes
        Surface(
            color = KiloColors.Card,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("ТЕХНИКА ВЫПОЛНЕНИЯ", style = KiloColors.SectionCaps)
                Text(exercise.instructions, style = MaterialTheme.typography.bodyMedium, color = KiloColors.TextPrimary)
                if (exercise.mistakes.isNotBlank()) {
                    Text("ЧАСТЫЕ ОШИБКИ", style = KiloColors.SectionCaps, color = KiloColors.Crimson, modifier = Modifier.padding(top = 6.dp))
                    Text(exercise.mistakes, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        // Analogs (like GymUp!)
        if (analogs.isNotEmpty()) {
            Surface(
                color = KiloColors.Card,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, KiloColors.Hairline, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("АНАЛОГИ И ЗАМЕНЫ", style = KiloColors.SectionCaps)
                    analogs.forEach { alt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(KiloColors.CardElevated)
                                .clickable(enabled = onSelectAnalog != null) { onSelectAnalog?.invoke(alt) }
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ExerciseThumb(alt.imageUrlsCsv, alt.name, size = 42.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(alt.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
                                Text(
                                    buildString {
                                        append(alt.equipment)
                                        if (alt.resistanceProfile.isNotBlank()) append(" · ${alt.resistanceProfile}")
                                    },
                                    fontSize = 11.sp,
                                    color = KiloColors.TextMuted
                                )
                            }
                        }
                    }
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

        // 1RM Progress Chart (when there is history)
        if (progressPoints.isNotEmpty()) {
            Text("Прогресс расчётного 1ПМ", style = MaterialTheme.typography.titleMedium)
            ProgressChart(points = progressPoints, unit = "кг")
        }
    }
}

@Composable
private fun LegendMini(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(label, fontSize = 9.sp, color = KiloColors.TextMuted)
    }
}
