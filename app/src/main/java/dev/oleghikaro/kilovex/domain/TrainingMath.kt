package dev.oleghikaro.kilovex.domain

import dev.oleghikaro.kilovex.data.ExerciseMuscleCrossRef
import dev.oleghikaro.kilovex.data.WorkoutSetEntity
import dev.oleghikaro.kilovex.data.WorkoutTemplateEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

enum class MuscleIntensity {
    NONE, LOW, MEDIUM, HIGH
}

object TrainingMath {
    const val MAX_GLOBAL_WEIGHT_KG = 700.0
    const val MAX_REPS_PER_SET = 100
    const val MIN_BODY_WEIGHT_KG = 30.0
    const val MAX_BODY_WEIGHT_KG = 250.0
    private const val KG_TO_LB = 2.2046226

    fun kgToLb(kg: Double): Double = kg * KG_TO_LB
    fun lbToKg(lb: Double): Double = lb / KG_TO_LB

    fun maxRealisticWeightKg(exerciseName: String, equipment: String): Double {
        val n = exerciseName.lowercase()
        val eq = equipment.lowercase()
        return when {
            "жим ногами" in n -> 700.0
            listOf("присед", "становая", "румынская", "сумо", "мостик", "шраги").any { it in n } -> 500.0
            listOf("жим", "тяга", "подтягиван", "отжиман", "брусья", "выпады").any { it in n } &&
                (eq.contains("штанга") || eq.contains("тренажёр") || eq.contains("тренажер")) -> 350.0
            eq.contains("гантели") || eq.contains("блок") || eq.contains("свой вес") -> 200.0
            else -> 500.0
        }
    }

    fun sanitizeWeight(rawKg: Double, maxKg: Double = 500.0): Double {
        if (rawKg.isNaN() || rawKg.isInfinite()) return 0.0
        return rawKg.coerceIn(0.0, maxKg)
    }

    fun sanitizeReps(rawReps: Int): Int = rawReps.coerceIn(0, MAX_REPS_PER_SET)

    fun effortPercentForSet(setType: String, rir: Int?): Int = when {
        setType == "W" -> 40
        setType == "F" || rir == 0 -> 100
        rir == 1 -> 90
        rir == 2 -> 78
        rir != null && rir >= 3 -> 65
        else -> 78
    }

    fun computeAvgEffortPercent(sets: List<WorkoutSetEntity>): Int {
        val working = sets.filter { it.isCompleted && it.setType != "W" && it.reps > 0 }
        if (working.isEmpty()) return 0
        return working.map { effortPercentForSet(it.setType, it.rir) }.average().roundToInt()
    }

    fun epley1RM(weightKg: Double, reps: Int): Double {
        if (weightKg <= 0.0 || weightKg > MAX_GLOBAL_WEIGHT_KG || reps <= 0 || reps > MAX_REPS_PER_SET) return 0.0
        if (reps == 1) return weightKg
        return weightKg * (1.0 + reps / 30.0)
    }

    fun brzycki1RM(weightKg: Double, reps: Int): Double {
        if (weightKg <= 0.0 || weightKg > MAX_GLOBAL_WEIGHT_KG || reps <= 0 || reps > MAX_REPS_PER_SET) return 0.0
        if (reps == 1) return weightKg
        val denom = 37.0 - reps.coerceAtMost(36)
        return weightKg * (36.0 / denom)
    }

    fun computeSetVolume(weightKg: Double, reps: Int, setType: String = "N"): Double {
        if (setType == "W" || weightKg <= 0.0 || reps <= 0) return 0.0
        if (weightKg.isNaN() || weightKg.isInfinite() || weightKg > MAX_GLOBAL_WEIGHT_KG || reps > MAX_REPS_PER_SET) return 0.0
        return weightKg * reps
    }

    fun computeSessionVolume(sets: List<WorkoutSetEntity>): Double =
        sets.filter { it.isCompleted }.sumOf { computeSetVolume(it.weightKg, it.reps, it.setType) }

    /**
     * Weighted effective sets per muscleId.
     * Warm-up sets (W) and incomplete sets are excluded.
     */
    fun computeMuscleLoad(
        sets: List<WorkoutSetEntity>,
        muscleRefs: List<ExerciseMuscleCrossRef>
    ): Map<String, Float> {
        val byExercise = muscleRefs.groupBy { it.exerciseId }
        val result = mutableMapOf<String, Float>()
        for (set in sets) {
            if (!set.isCompleted || set.setType == "W") continue
            val refs = byExercise[set.exerciseId] ?: continue
            for (ref in refs) {
                result[ref.muscleId] = (result[ref.muscleId] ?: 0f) + ref.weight
            }
        }
        return result
    }

    fun intensityForWeeklySets(effectiveSets: Float): MuscleIntensity = when {
        effectiveSets <= 0f -> MuscleIntensity.NONE
        effectiveSets >= 10f -> MuscleIntensity.HIGH
        effectiveSets >= 4f -> MuscleIntensity.MEDIUM
        else -> MuscleIntensity.LOW
    }

    fun intensityForWorkoutSets(effectiveSets: Float): MuscleIntensity = when {
        effectiveSets <= 0f -> MuscleIntensity.NONE
        effectiveSets >= 4f -> MuscleIntensity.HIGH
        effectiveSets >= 2f -> MuscleIntensity.MEDIUM
        else -> MuscleIntensity.LOW
    }

    fun intensityForRole(role: String): MuscleIntensity = when (role) {
        "PRIMARY" -> MuscleIntensity.HIGH
        "SECONDARY" -> MuscleIntensity.MEDIUM
        "STABILIZER" -> MuscleIntensity.LOW
        else -> MuscleIntensity.NONE
    }

    fun isNewPR(
        weightKg: Double,
        reps: Int,
        setType: String,
        previousBest1RM: Double,
        previousMaxWeight: Double
    ): Boolean {
        if (setType == "W" || weightKg <= 0.0 || reps <= 0) return false
        if (previousBest1RM <= 0.0 && previousMaxWeight <= 0.0) return false
        val current1RM = epley1RM(weightKg, reps)
        return current1RM > previousBest1RM + 0.01 || weightKg > previousMaxWeight + 0.01
    }

    data class PlateauInfo(
        val exerciseId: Long,
        val exerciseName: String,
        val best1RM: Double,
        val weeksStalled: Int
    )

    /**
     * Detects exercises trained across >= 3 distinct sessions spanning >= 21 days
     * where max 1RM did not improve by at least 1%.
     */
    fun detectPlateaus(
        exerciseNames: Map<Long, String>,
        sessionStartById: Map<Long, Long>,
        sets: List<WorkoutSetEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<PlateauInfo> {
        val working = sets.filter { it.isCompleted && it.setType != "W" && it.weightKg > 0 && it.reps > 0 }
        val byExercise = working.groupBy { it.exerciseId }
        val out = mutableListOf<PlateauInfo>()
        val threeWeeksMs = 21L * 24 * 60 * 60 * 1000
        val cutoff = nowMillis - 42L * 24 * 60 * 60 * 1000

        for ((exId, exSets) in byExercise) {
            val perSession = exSets.groupBy { it.sessionId }
                .mapNotNull { (sId, sSets) ->
                    val ts = sessionStartById[sId] ?: return@mapNotNull null
                    if (ts < cutoff) return@mapNotNull null
                    ts to sSets.maxOf { epley1RM(it.weightKg, it.reps) }
                }
                .sortedBy { it.first }

            if (perSession.size < 3) continue
            val spanMs = perSession.last().first - perSession.first().first
            if (spanMs < threeWeeksMs) continue
            val firstMax = perSession.first().second
            val overallMax = perSession.maxOf { it.second }
            if (overallMax <= firstMax * 1.01) {
                out.add(
                    PlateauInfo(
                        exerciseId = exId,
                        exerciseName = exerciseNames[exId] ?: "Упражнение #$exId",
                        best1RM = overallMax,
                        weeksStalled = (spanMs / (7L * 24 * 60 * 60 * 1000)).toInt().coerceAtLeast(3)
                    )
                )
            }
        }
        return out
    }

    /**
     * Counts consecutive calendar days with a workout ending today or yesterday.
     */
    fun computeStreakDays(
        sessionTimestamps: List<Long>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): Int {
        val dates = sessionTimestamps
            .map { Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate() }
            .toSet()
        if (dates.isEmpty()) return 0

        var cursor = when {
            today in dates -> today
            today.minusDays(1) in dates -> today.minusDays(1)
            else -> return 0
        }
        var streak = 0
        while (cursor in dates) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    /**
     * Counts consecutive training weeks ending this week or last week.
     */
    fun formatWeight(kg: Double): String {
        return if (kg % 1.0 == 0.0) kg.roundToInt().toString()
        else String.format(java.util.Locale.US, "%.1f", kg).trimEnd('0').trimEnd('.')
    }

    fun formatDuration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, sec)
        else String.format(java.util.Locale.US, "%02d:%02d", m, sec)
    }

    fun extractYouTubeVideoId(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return null
        val pattern = Regex("""(?:youtube\.com/watch\?v=|youtu\.be/|youtube\.com/shorts/|youtube\.com/embed/|youtube-nocookie\.com/embed/)([A-Za-z0-9_-]{11})""")
        return pattern.find(trimmed)?.groupValues?.get(1)
    }

    fun extractYouTubeEmbedUrl(url: String): String? {
        val id = extractYouTubeVideoId(url) ?: return null
        return "https://www.youtube-nocookie.com/embed/$id?playsinline=1&rel=0&modestbranding=1"
    }

    /** Keeps the user's saved order, drops removed exercises and appends newly added ones at the end. */
    fun mergeExerciseOrder(saved: List<Long>, present: List<Long>): List<Long> =
        (saved.filter { it in present } + present).distinct()

    fun pickNextTemplateId(
        templates: List<WorkoutTemplateEntity>,
        lastCompletedTemplateId: Long?
    ): Long? {
        if (templates.isEmpty()) return null
        val last = lastCompletedTemplateId?.let { id -> templates.firstOrNull { it.id == id } }
            ?: return templates.first().id
        if (last.programName.isNotBlank()) {
            val programDays = templates
                .filter { it.programName == last.programName }
                .sortedWith(compareBy({ it.dayOrder }, { it.id }))
            val idx = programDays.indexOfFirst { it.id == last.id }
            return programDays[(idx + 1) % programDays.size].id
        }
        val idx = templates.indexOfFirst { it.id == last.id }
        return templates[(idx + 1) % templates.size].id
    }
}
