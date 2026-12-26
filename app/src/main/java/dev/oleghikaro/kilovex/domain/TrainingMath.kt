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

    /**
     * Ids of the sets that are personal records against [history] (earlier workouts).
     * One workout gives at most two records per exercise: the best estimated 1RM and the heaviest weight.
     */
    fun findPersonalRecords(history: List<WorkoutSetEntity>, sessionSets: List<WorkoutSetEntity>): Set<Long> {
        val past = history.filter { it.isCompleted && it.setType != "W" }
        val best1RM = past.maxOfOrNull { epley1RM(it.weightKg, it.reps) } ?: 0.0
        val maxWeight = past.maxOfOrNull { it.weightKg } ?: 0.0
        val records = sessionSets
            .filter { it.isCompleted && isNewPR(it.weightKg, it.reps, it.setType, best1RM, maxWeight) }
            .sortedBy { it.id }
        val strongest = records.maxByOrNull { epley1RM(it.weightKg, it.reps) }
            ?.takeIf { epley1RM(it.weightKg, it.reps) > best1RM + 0.01 }
        val top = records.maxOfOrNull { it.weightKg } ?: 0.0
        // The 1RM record already covers the weight record when it was done with the same weight
        val heaviest = records.firstOrNull { it.weightKg == top }
            ?.takeIf { top > maxWeight + 0.01 && strongest?.weightKg != top }
        return setOfNotNull(strongest?.id, heaviest?.id)
    }

    /**
     * Links [exerciseId] with [nextId] into a superset, or takes it out of its superset.
     * Returns only the sets that must be updated.
     */
    fun toggleSuperset(exerciseId: Long, nextId: Long?, sets: List<WorkoutSetEntity>): List<WorkoutSetEntity> {
        fun groupOf(id: Long) = sets.firstOrNull { it.exerciseId == id }?.supersetGroup
        val group = groupOf(exerciseId)
        // A group left with a single exercise (its partner was deleted) is not a superset any more
        if (group != null && sets.any { it.supersetGroup == group && it.exerciseId != exerciseId }) {
            val rest = sets.filter { it.supersetGroup == group && it.exerciseId != exerciseId }.map { it.exerciseId }.distinct()
            // A superset of one exercise makes no sense: release the last partner too
            val released = if (rest.size < 2) rest + exerciseId else listOf(exerciseId)
            return sets.filter { it.exerciseId in released }.map { it.copy(supersetGroup = null) }
        }
        if (nextId == null) return emptyList()
        val target = groupOf(nextId) ?: ((sets.mapNotNull { it.supersetGroup }.maxOrNull() ?: 0) + 1)
        return sets.filter { it.exerciseId == exerciseId || it.exerciseId == nextId }.map { it.copy(supersetGroup = target) }
    }

    /** Where the next superset round begins: the first member with sets left, or null outside a superset. */
    fun supersetRoundStart(exerciseId: Long, order: List<Long>, sets: List<WorkoutSetEntity>): Long? {
        val group = sets.firstOrNull { it.exerciseId == exerciseId }?.supersetGroup ?: return null
        val members = order.filter { id -> sets.any { it.exerciseId == id && it.supersetGroup == group } }
        if (members.size < 2) return null
        return members.firstOrNull { id -> sets.any { it.exerciseId == id && !it.isCompleted } }
    }

    /**
     * After a set of [exerciseId] is done: the next exercise of its superset that is behind, or null when
     * the round is complete and it is time to rest.
     */
    fun nextInSuperset(exerciseId: Long, order: List<Long>, sets: List<WorkoutSetEntity>): Long? {
        val group = sets.firstOrNull { it.exerciseId == exerciseId }?.supersetGroup ?: return null
        val members = order.filter { id -> sets.any { it.exerciseId == id && it.supersetGroup == group } }
        fun done(id: Long) = sets.count { it.exerciseId == id && it.isCompleted }
        val start = members.indexOf(exerciseId)
        if (start < 0) return null
        return (1 until members.size).map { members[(start + it) % members.size] }
            .firstOrNull { id -> done(id) < done(exerciseId) && sets.any { it.exerciseId == id && !it.isCompleted } }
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
     * Counts consecutive calendar weeks (Mon-Sun) with at least one workout, ending this week or last week.
     * Rest days are part of strength training, so a day-based streak would almost always be 1.
     */
    fun computeStreakWeeks(
        sessionTimestamps: List<Long>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): Int {
        fun mondayOf(d: LocalDate) = d.minusDays((d.dayOfWeek.value - 1).toLong())
        val weeks = sessionTimestamps.map { mondayOf(Instant.ofEpochMilli(it).atZone(zoneId).toLocalDate()) }.toSet()
        val thisWeek = mondayOf(today)
        var cursor = if (thisWeek in weeks) thisWeek else thisWeek.minusWeeks(1)
        var streak = 0
        while (cursor in weeks) {
            streak++
            cursor = cursor.minusWeeks(1)
        }
        return streak
    }

    /** One decimal, or two when the weight is an exact quarter (61.25 with 1.25 kg plates must stay 61.25). */
    fun formatWeight(kg: Double): String {
        if (kg % 1.0 == 0.0) return kg.roundToInt().toString()
        val hundredths = Math.round(kg * 100.0)
        val isQuarter = hundredths % 25L == 0L && kotlin.math.abs(kg * 100.0 - hundredths) < 0.01
        return String.format(java.util.Locale.US, if (isQuarter) "%.2f" else "%.1f", kg).trimEnd('0').trimEnd('.')
    }

    private val DANGLING_WORDS = setOf("на", "в", "во", "с", "со", "из", "к", "от", "до", "для", "по", "под", "над", "за", "перед", "без", "и")

    /** Two-word chip label that never ends with a preposition: "Скручивания на полу", not "Скручивания на". */
    fun shortExerciseName(name: String): String {
        val words = name.split(' ').filter { it.isNotBlank() }
        var n = minOf(2, words.size)
        while (n < words.size && words[n - 1].lowercase() in DANGLING_WORDS) n++
        return words.take(n).joinToString(" ")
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
