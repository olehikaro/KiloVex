package dev.oleghikaro.kilovex.domain

import dev.oleghikaro.kilovex.data.ExerciseMuscleCrossRef
import dev.oleghikaro.kilovex.data.WorkoutSetEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

enum class MuscleIntensity {
    NONE, LOW, MEDIUM, HIGH
}

object TrainingMath {
    fun epley1RM(weightKg: Double, reps: Int): Double {
        if (weightKg <= 0.0 || reps <= 0) return 0.0
        if (reps == 1) return weightKg
        return weightKg * (1.0 + reps / 30.0)
    }

    fun brzycki1RM(weightKg: Double, reps: Int): Double {
        if (weightKg <= 0.0 || reps <= 0) return 0.0
        if (reps == 1) return weightKg
        val denom = 37.0 - reps.coerceAtMost(36)
        return weightKg * (36.0 / denom)
    }

    fun computeSetVolume(weightKg: Double, reps: Int, setType: String = "N"): Double {
        if (setType == "W" || weightKg <= 0.0 || reps <= 0) return 0.0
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

    fun extractYouTubeEmbedUrl(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return null
        val patterns = listOf(
            Regex("""(?:youtube\.com/watch\?v=|youtu\.be/|youtube\.com/shorts/|youtube\.com/embed/)([A-Za-z0-9_-]{11})""")
        )
        for (p in patterns) {
            val match = p.find(trimmed)
            if (match != null) {
                val id = match.groupValues[1]
                return "https://www.youtube.com/embed/$id?rel=0&modestbranding=1"
            }
        }
        return null
    }
}
