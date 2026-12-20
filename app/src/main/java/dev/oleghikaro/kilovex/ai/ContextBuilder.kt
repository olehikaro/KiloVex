package dev.oleghikaro.kilovex.ai

import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.ExerciseMuscleCrossRef
import dev.oleghikaro.kilovex.data.KiloVexDatabase
import dev.oleghikaro.kilovex.data.SeedData
import dev.oleghikaro.kilovex.data.UserProfile
import dev.oleghikaro.kilovex.data.WorkoutSessionEntity
import dev.oleghikaro.kilovex.data.WorkoutSetEntity
import dev.oleghikaro.kilovex.domain.MuscleIntensity
import dev.oleghikaro.kilovex.domain.TrainingMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class TrainingContextSummary(
    val text: String,
    val sessionCount: Int,
    val untrainedMusclesCount: Int
)

object ContextBuilder {
    suspend fun build(db: KiloVexDatabase, profile: UserProfile): TrainingContextSummary =
        withContext(Dispatchers.IO) {
            val exercises = db.exerciseDao().getAllExercises()
            val muscleRefs = db.exerciseDao().getAllMuscleLinks()
            val sessions = db.workoutDao().getCompletedSessions()
            val allSets = db.workoutDao().getAllSets()
            val templates = db.templateDao().getAllTemplates().map { it.name }
            val latestWeight = db.bodyMetricDao().getAll().firstOrNull()?.weightKg ?: profile.weightKg

            formatCompact(
                profile = profile.copy(weightKg = latestWeight),
                exercises = exercises,
                muscleRefs = muscleRefs,
                sessions = sessions,
                allSets = allSets,
                templateNames = templates
            )
        }

    fun formatCompact(
        profile: UserProfile,
        exercises: List<ExerciseEntity>,
        muscleRefs: List<ExerciseMuscleCrossRef>,
        sessions: List<WorkoutSessionEntity>,
        allSets: List<WorkoutSetEntity>,
        templateNames: List<String>,
        nowMillis: Long = System.currentTimeMillis()
    ): TrainingContextSummary {
        val exById = exercises.associateBy { it.id }
        val sevenDaysAgo = nowMillis - 7L * 24 * 60 * 60 * 1000
        val recentSessionIds = sessions.filter { it.startedAt >= sevenDaysAgo }.map { it.id }.toSet()
        val weeklySets = allSets.filter { it.sessionId in recentSessionIds && it.isCompleted && it.setType != "W" }
        val weeklyLoad = TrainingMath.computeMuscleLoad(weeklySets, muscleRefs)

        val sb = StringBuilder()
        sb.append("Пользователь: ${TrainingMath.formatWeight(profile.weightKg)} кг, ")
        sb.append("цель: ${profile.goal}, опыт: ${profile.experience}")
        if (profile.injuries.isNotBlank()) sb.append(", ограничения: ${profile.injuries}")
        sb.append(".\n")

        sb.append("Нагрузка по мышцам за 7 дней (эффективные подходы):\n")
        var untrainedCount = 0
        for (m in SeedData.muscles) {
            val load = weeklyLoad[m.id] ?: 0f
            val tier = when (TrainingMath.intensityForWeeklySets(load)) {
                MuscleIntensity.HIGH -> "Высокая"
                MuscleIntensity.MEDIUM -> "Средняя"
                MuscleIntensity.LOW -> "Низкая"
                MuscleIntensity.NONE -> {
                    untrainedCount++
                    "Не тренировались"
                }
            }
            sb.append("- ${m.nameRu}: ${String.format(java.util.Locale.US, "%.1f", load)} ($tier)\n")
        }

        val lastSessions = sessions.take(6)
        if (lastSessions.isEmpty()) {
            sb.append("История тренировок: пока пуста.\n")
        } else {
            val fmt = DateTimeFormatter.ofPattern("dd.MM").withZone(ZoneId.systemDefault())
            sb.append("Последние тренировки (${lastSessions.size}):\n")
            for (s in lastSessions) {
                val date = fmt.format(Instant.ofEpochMilli(s.startedAt))
                sb.append("[$date] ${s.title} (объём ${TrainingMath.formatWeight(s.totalVolumeKg)} кг):\n")
                val byEx = allSets.filter { it.sessionId == s.id && it.isCompleted }.groupBy { it.exerciseId }
                for ((exId, sets) in byEx) {
                    val name = exById[exId]?.name ?: "#$exId"
                    val summary = sets.joinToString(", ") { ws ->
                        val w = TrainingMath.formatWeight(ws.weightKg)
                        val rirStr = ws.rir?.let { " RIR$it" } ?: ""
                        val typeStr = if (ws.setType != "N") "(${ws.setType})" else ""
                        "${w}x${ws.reps}$typeStr$rirStr"
                    }
                    sb.append("  - $name: $summary\n")
                }
            }
        }

        val sessionStarts = sessions.associate { it.id to it.startedAt }
        val plateaus = TrainingMath.detectPlateaus(
            exerciseNames = exercises.associate { it.id to it.name },
            sessionStartById = sessionStarts,
            sets = allSets,
            nowMillis = nowMillis
        )
        if (plateaus.isNotEmpty()) {
            sb.append("Застой (>3 недель без роста 1ПМ):\n")
            for (p in plateaus) {
                sb.append("- ${p.exerciseName}: лучший 1ПМ ${TrainingMath.formatWeight(p.best1RM)} кг (${p.weeksStalled} нед.)\n")
            }
        }

        if (templateNames.isNotEmpty()) {
            sb.append("Текущие шаблоны: ${templateNames.joinToString(", ")}.\n")
        }

        return TrainingContextSummary(
            text = sb.toString().trim(),
            sessionCount = sessions.size,
            untrainedMusclesCount = untrainedCount
        )
    }
}
