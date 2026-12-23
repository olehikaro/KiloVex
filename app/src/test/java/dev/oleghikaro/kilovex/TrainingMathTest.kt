package dev.oleghikaro.kilovex

import dev.oleghikaro.kilovex.ai.AiExerciseProposal
import dev.oleghikaro.kilovex.ai.AiProgramProposal
import dev.oleghikaro.kilovex.ai.AiTemplateProposal
import dev.oleghikaro.kilovex.ai.ContextBuilder
import dev.oleghikaro.kilovex.ai.GeminiClient
import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.ExerciseMuscleCrossRef
import dev.oleghikaro.kilovex.data.UserProfile
import dev.oleghikaro.kilovex.data.WorkoutSessionEntity
import dev.oleghikaro.kilovex.data.WorkoutSetEntity
import dev.oleghikaro.kilovex.data.WorkoutTemplateEntity
import dev.oleghikaro.kilovex.domain.ExerciseMatcher
import dev.oleghikaro.kilovex.domain.MuscleIntensity
import dev.oleghikaro.kilovex.domain.TrainingMath
import dev.oleghikaro.kilovex.ui.workout.WorkoutResultsData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TrainingMathTest {

    @Test
    fun epleyAndBrzycki1RM_handleEdgeCases() {
        assertEquals(0.0, TrainingMath.epley1RM(0.0, 10), 0.001)
        assertEquals(0.0, TrainingMath.epley1RM(100.0, 0), 0.001)
        assertEquals(100.0, TrainingMath.epley1RM(100.0, 1), 0.001)
        assertEquals(133.33, TrainingMath.epley1RM(100.0, 10), 0.01)

        assertEquals(100.0, TrainingMath.brzycki1RM(100.0, 1), 0.001)
        assertEquals(133.33, TrainingMath.brzycki1RM(100.0, 10), 0.01)
        // Must not divide by zero when reps >= 37
        assertTrue(TrainingMath.brzycki1RM(50.0, 40) > 0.0)
    }

    @Test
    fun muscleLoad_excludesWarmupsAndWeightsRoles() {
        val sets = listOf(
            WorkoutSetEntity(id = 1, sessionId = 1, exerciseId = 10, setNumber = 1, weightKg = 40.0, reps = 12, setType = "W", isCompleted = true),
            WorkoutSetEntity(id = 2, sessionId = 1, exerciseId = 10, setNumber = 2, weightKg = 80.0, reps = 8, setType = "N", isCompleted = true),
            WorkoutSetEntity(id = 3, sessionId = 1, exerciseId = 10, setNumber = 3, weightKg = 80.0, reps = 8, setType = "F", isCompleted = true),
            WorkoutSetEntity(id = 4, sessionId = 1, exerciseId = 10, setNumber = 4, weightKg = 80.0, reps = 6, setType = "N", isCompleted = false)
        )
        val refs = listOf(
            ExerciseMuscleCrossRef(10, "chest", "PRIMARY", 1.0f),
            ExerciseMuscleCrossRef(10, "triceps", "SECONDARY", 0.5f),
            ExerciseMuscleCrossRef(10, "abs", "STABILIZER", 0.25f)
        )

        val load = TrainingMath.computeMuscleLoad(sets, refs)
        assertEquals(2.0f, load["chest"] ?: 0f, 0.001f)
        assertEquals(1.0f, load["triceps"] ?: 0f, 0.001f)
        assertEquals(0.5f, load["abs"] ?: 0f, 0.001f)
        assertEquals(MuscleIntensity.MEDIUM, TrainingMath.intensityForWorkoutSets(load["chest"]!!))
        assertEquals(1280.0, TrainingMath.computeSessionVolume(sets), 0.001)
    }

    @Test
    fun prAndPlateauDetection_workCorrectly() {
        assertFalse(TrainingMath.isNewPR(80.0, 8, "W", 100.0, 80.0))
        assertFalse(TrainingMath.isNewPR(80.0, 8, "N", 0.0, 0.0)) // no prior history
        assertTrue(TrainingMath.isNewPR(85.0, 8, "N", 101.3, 80.0))
        assertTrue(TrainingMath.isNewPR(80.0, 10, "N", 101.3, 80.0))

        val day = 24L * 60 * 60 * 1000
        val now = 1_760_000_000_000L
        val sessionStarts = mapOf(
            1L to now - 28 * day,
            2L to now - 14 * day,
            3L to now - 2 * day
        )
        val flatSets = listOf(
            WorkoutSetEntity(id = 1, sessionId = 1, exerciseId = 5, setNumber = 1, weightKg = 80.0, reps = 8, isCompleted = true),
            WorkoutSetEntity(id = 2, sessionId = 2, exerciseId = 5, setNumber = 1, weightKg = 80.0, reps = 8, isCompleted = true),
            WorkoutSetEntity(id = 3, sessionId = 3, exerciseId = 5, setNumber = 1, weightKg = 80.0, reps = 8, isCompleted = true)
        )
        val plateaus = TrainingMath.detectPlateaus(mapOf(5L to "Жим лёжа"), sessionStarts, flatSets, now)
        assertEquals(1, plateaus.size)
        assertEquals("Жим лёжа", plateaus.first().exerciseName)
    }

    @Test
    fun streakDays_countsConsecutiveDays() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 20)
        val ts = listOf(
            today.minusDays(2).atStartOfDay(zone).toInstant().toEpochMilli(),
            today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            today.atStartOfDay(zone).toInstant().toEpochMilli()
        )
        assertEquals(3, TrainingMath.computeStreakDays(ts, zone, today))
        assertEquals(0, TrainingMath.computeStreakDays(listOf(today.minusDays(5).atStartOfDay(zone).toInstant().toEpochMilli()), zone, today))
    }

    @Test
    fun youtubeEmbedAndContextAndProposalJson() {
        assertEquals(
            "https://www.youtube-nocookie.com/embed/rT7DgCr-3pg?playsinline=1&rel=0&modestbranding=1",
            TrainingMath.extractYouTubeEmbedUrl("https://www.youtube.com/watch?v=rT7DgCr-3pg")
        )
        assertEquals(
            "https://www.youtube-nocookie.com/embed/rT7DgCr-3pg?playsinline=1&rel=0&modestbranding=1",
            TrainingMath.extractYouTubeEmbedUrl("https://youtu.be/rT7DgCr-3pg")
        )
        assertNull(TrainingMath.extractYouTubeEmbedUrl("https://example.com/video"))

        val now = 1_760_000_000_000L
        val summary = ContextBuilder.formatCompact(
            profile = UserProfile(weightKg = 82.0, goal = "Гипертрофия"),
            exercises = listOf(ExerciseEntity(id = 1, name = "Жим лёжа", equipment = "Штанга", instructions = "")),
            muscleRefs = listOf(ExerciseMuscleCrossRef(1, "chest", "PRIMARY", 1.0f)),
            sessions = listOf(WorkoutSessionEntity(id = 1, title = "Грудь", startedAt = now - 3600_000, totalVolumeKg = 640.0)),
            allSets = listOf(WorkoutSetEntity(id = 1, sessionId = 1, exerciseId = 1, setNumber = 1, weightKg = 80.0, reps = 8, rir = 1, isCompleted = true)),
            templateNames = listOf("Push"),
            nowMillis = now
        )
        assertTrue(summary.text.contains("82 кг"))
        assertTrue(summary.text.contains("Жим лёжа: 80x8 RIR1"))

        val proposal = AiTemplateProposal("Спина 45 мин", "Толщина и ширина", listOf(AiExerciseProposal("Подтягивания", 4, 6, 10, 120)))
        val parsed = AiTemplateProposal.fromJson(proposal.toJson())
        assertNotNull(parsed)
        assertEquals("Спина 45 мин", parsed!!.name)
        assertEquals(1, parsed.exercises.size)
    }

    @Test
    fun rankModels_prioritizesNewestFreeModelsAndFiltersNonChat() {
        val raw = listOf(
            "models/text-embedding-004",
            "models/imagen-3.0-generate-002",
            "models/gemini-2.5-flash",
            "models/gemini-3.8-flash",
            "models/gemini-3.1-pro",
            "models/gemini-2.5-flash-tts",
            "models/gemini-3.5-flash-lite",
            "models/gemma-3-27b-it",
            "models/gemini-4-hydrogen"
        )
        val ranked = GeminiClient.rankModels(raw)
        assertEquals("gemini-3.8-flash", ranked.first())
        assertTrue(ranked.indexOf("gemini-3.8-flash") < ranked.indexOf("gemini-3.1-pro"))
        assertTrue(ranked.indexOf("gemini-3.1-pro") < ranked.indexOf("gemini-4-hydrogen"))
        assertTrue(ranked.indexOf("gemini-4-hydrogen") < ranked.indexOf("gemini-3.5-flash-lite"))
        assertTrue(ranked.indexOf("gemini-3.5-flash-lite") < ranked.indexOf("gemini-2.5-flash"))
        assertFalse(ranked.any { it.contains("embedding") || it.contains("imagen") || it.contains("tts") || it.contains("gemma") })
    }

    @Test
    fun antiCheatLimits_clampAbsurdWeightsAndReps() {
        assertEquals(700.0, TrainingMath.maxRealisticWeightKg("Жим ногами в тренажёре", "Тренажёр"), 0.01)
        assertEquals(500.0, TrainingMath.maxRealisticWeightKg("Приседания со штангой", "Штанга"), 0.01)
        assertEquals(350.0, TrainingMath.maxRealisticWeightKg("Жим штанги лёжа", "Штанга"), 0.01)
        assertEquals(200.0, TrainingMath.maxRealisticWeightKg("Махи гантелями в стороны", "Гантели"), 0.01)

        assertEquals(500.0, TrainingMath.sanitizeWeight(10_000_000.0, 500.0), 0.01)
        assertEquals(0.0, TrainingMath.sanitizeWeight(-20.0, 500.0), 0.01)
        assertEquals(0.0, TrainingMath.sanitizeWeight(Double.NaN, 500.0), 0.01)
        assertEquals(100, TrainingMath.sanitizeReps(9999))
        assertEquals(0, TrainingMath.sanitizeReps(-5))

        // Corrupted huge set volume is ignored defensively
        assertEquals(0.0, TrainingMath.computeSetVolume(10_000_000.0, 8, "N"), 0.01)
        assertEquals(800.0, TrainingMath.computeSetVolume(100.0, 8, "N"), 0.01)
        assertEquals(0.0, TrainingMath.epley1RM(10_000_000.0, 5), 0.01)

        // Effort % aggregation excludes warm-ups
        val effSets = listOf(
            WorkoutSetEntity(id = 1, sessionId = 1, exerciseId = 1, setNumber = 1, weightKg = 40.0, reps = 10, setType = "W", isCompleted = true),
            WorkoutSetEntity(id = 2, sessionId = 1, exerciseId = 1, setNumber = 2, weightKg = 80.0, reps = 8, setType = "N", rir = 2, isCompleted = true),
            WorkoutSetEntity(id = 3, sessionId = 1, exerciseId = 1, setNumber = 3, weightKg = 80.0, reps = 8, setType = "F", rir = 0, isCompleted = true)
        )
        assertEquals(89, TrainingMath.computeAvgEffortPercent(effSets))
    }

    @Test
    fun pickNextTemplateId_rotatesDaysWithinProgramAndWraps() {
        val tpls = listOf(
            WorkoutTemplateEntity(id = 1, name = "Push", programName = "PPL", dayOrder = 0),
            WorkoutTemplateEntity(id = 2, name = "Pull", programName = "PPL", dayOrder = 1),
            WorkoutTemplateEntity(id = 3, name = "Legs", programName = "PPL", dayOrder = 2),
            WorkoutTemplateEntity(id = 4, name = "Фулбоди", programName = "", dayOrder = 0)
        )
        assertEquals(1L, TrainingMath.pickNextTemplateId(tpls, null))
        assertEquals(2L, TrainingMath.pickNextTemplateId(tpls, 1L))
        assertEquals(3L, TrainingMath.pickNextTemplateId(tpls, 2L))
        // Wraps strictly within the same program ("PPL") instead of jumping to standalone "Фулбоди"
        assertEquals(1L, TrainingMath.pickNextTemplateId(tpls, 3L))
        assertNull(TrainingMath.pickNextTemplateId(emptyList(), null))
    }

    @Test
    fun aiProgramProposal_jsonRoundTrip() {
        val prog = AiProgramProposal(
            programName = "Домашний сплит",
            description = "Без инвентаря",
            days = listOf(
                AiTemplateProposal("День 1 — Верх", "Грудь и спина", listOf(AiExerciseProposal("Отжимания от пола", 3, 12, 15, 60))),
                AiTemplateProposal("День 2 — Низ", "Ноги и кор", listOf(AiExerciseProposal("Приседания со своим весом", 4, 15, 20, 60)))
            )
        )
        val json = prog.toJson()
        val parsed = AiProgramProposal.fromJson(json)
        assertNotNull(parsed)
        assertEquals("Домашний сплит", parsed!!.programName)
        assertEquals(2, parsed.days.size)
        assertEquals("Приседания со своим весом", parsed.days[1].exercises.first().name)
        // Legacy single-template JSON must NOT parse as a multi-day program
        assertNull(AiProgramProposal.fromJson(prog.days.first().toJson()))
    }

    @Test
    fun extractProposalFromText_rescuesFencedProgramAndTemplateJsonAndLeavesPlainText() {
        val fencedProgram = """
            ```json
            {
              "programName": "Волейбол: Вертикальный прыжок и рельеф",
              "description": "Сплит на 3 дня",
              "days": [
                {
                  "name": "День 1: Взрывная мощность",
                  "description": "Сила ног",
                  "exercises": [
                    { "name": "Прыжки на тумбу", "sets": 4, "repsMin": 5, "repsMax": 5, "restSeconds": 120 }
                  ]
                }
              ]
            }
            ```
        """.trimIndent()
        val extProg = GeminiClient.extractProposalFromText(fencedProgram)
        assertNotNull(extProg.proposalJson)
        assertFalse(extProg.cleanText.contains("```"))
        assertFalse(extProg.cleanText.contains("programName"))
        val parsedProg = AiProgramProposal.fromJson(extProg.proposalJson!!)
        assertNotNull(parsedProg)
        assertEquals("Волейбол: Вертикальный прыжок и рельеф", parsedProg!!.programName)
        assertEquals(1, parsedProg.days.size)

        val fencedTpl = """
            Вот план:
            ```json
            {
              "name": "Плечи дома",
              "description": "Гантели",
              "exercises": [
                { "name": "Махи в стороны", "sets": 4, "repsMin": 12, "repsMax": 15, "restSeconds": 60 }
              ]
            }
            ```
        """.trimIndent()
        val extTpl = GeminiClient.extractProposalFromText(fencedTpl)
        assertNotNull(extTpl.proposalJson)
        assertFalse(extTpl.cleanText.contains("exercises"))
        val parsedTpl = AiTemplateProposal.fromJson(extTpl.proposalJson!!)
        assertNotNull(parsedTpl)
        assertEquals("Плечи дома", parsedTpl!!.name)

        val plain = "Работай в диапазоне RIR 1-2 и отдыхай по 2 минуты."
        val extPlain = GeminiClient.extractProposalFromText(plain)
        assertNull(extPlain.proposalJson)
        assertEquals(plain, extPlain.cleanText)
    }

    @Test
    fun exerciseMatcher_matchesRussianVariantsAndInfersMuscles() {
        val catalog = listOf(
            ExerciseEntity(id = 10, name = "Жим штанги лёжа", equipment = "Штанга", instructions = ""),
            ExerciseEntity(id = 11, name = "Подтягивания широким хватом", equipment = "Свой вес", instructions = "")
        )
        val matched = ExerciseMatcher.findBestMatch("Жим штанги лежа на горизонтальной скамье", catalog)
        assertNotNull(matched)
        assertEquals(10L, matched!!.id)

        val inferred = ExerciseMatcher.inferMuscleRefs(99L, "Прыжки на тумбу (мягкое приземление)")
        val ids = inferred.map { it.muscleId }.toSet()
        assertTrue(ids.contains("quads"))
        assertTrue(ids.contains("glutes"))
        assertTrue(ids.contains("calves"))
    }

    @Test
    fun aiExerciseProposal_weightKgRoundTripAndExtraction() {
        val tpl = AiTemplateProposal(
            name = "Сила груди",
            description = "Прогрессия",
            exercises = listOf(
                AiExerciseProposal("Жим штанги лёжа", 4, 6, 8, 120, weightKg = 82.5),
                AiExerciseProposal("Отжимания от пола", 3, 12, 15, 60)
            )
        )
        val parsed = AiTemplateProposal.fromJson(tpl.toJson())
        assertNotNull(parsed)
        assertEquals(82.5, parsed!!.exercises[0].weightKg, 0.01)
        assertEquals(0.0, parsed.exercises[1].weightKg, 0.01)

        val fenced = """
            ```json
            {
              "name": "Грудь + прогрессия",
              "exercises": [
                { "name": "Жим лёжа", "sets": 4, "repsMin": 6, "repsMax": 8, "restSeconds": 120, "weightKg": 82.5 }
              ]
            }
            ```
        """.trimIndent()
        val ext = GeminiClient.extractProposalFromText(fenced)
        assertNotNull(ext.proposalJson)
        val extParsed = AiTemplateProposal.fromJson(ext.proposalJson!!)
        assertNotNull(extParsed)
        assertEquals(82.5, extParsed!!.exercises[0].weightKg, 0.01)
    }

    @Test
    fun workoutResults_keepsAllSetsIncludingWarmupsAndClampsShortDuration() {
        val session = WorkoutSessionEntity(
            id = 42L,
            title = "Тест",
            startedAt = 1_700_000_000_000L,
            durationSeconds = 6L,
            totalVolumeKg = 1800.0,
            isActive = false
        )
        val ex = ExerciseEntity(id = 7L, name = "Жим штанги лёжа", equipment = "Штанга", instructions = "")
        val sets = listOf(
            WorkoutSetEntity(id = 1, sessionId = 42L, exerciseId = 7L, setNumber = 1, weightKg = 40.0, reps = 10, setType = "W", isCompleted = true),
            WorkoutSetEntity(id = 2, sessionId = 42L, exerciseId = 7L, setNumber = 2, weightKg = 80.0, reps = 10, setType = "N", rir = 2, isCompleted = true),
            WorkoutSetEntity(id = 3, sessionId = 42L, exerciseId = 7L, setNumber = 3, weightKg = 100.0, reps = 10, setType = "N", rir = 1, isCompleted = true, isPR = true)
        )
        val links = listOf(ExerciseMuscleCrossRef(exerciseId = 7L, muscleId = "chest", role = "PRIMARY", weight = 1.0f))

        val data = WorkoutResultsData.fromSession(session, sets, mapOf(7L to ex), links)
        assertEquals(42L, data.sessionId)
        assertEquals(1, data.exerciseSummaries.size)
        // Warm-up set MUST be included in per-exercise set history
        assertEquals(3, data.exerciseSummaries[0].sets.size)
        assertEquals("W", data.exerciseSummaries[0].sets[0].setType)
        assertTrue(data.exerciseSummaries[0].sets[2].isPR)
        assertEquals(1800.0, data.totalVolumeKg, 0.01)
        // 6-second workout clamped to >= 60s => 1.8 t / (60/3600)h = 108.0 t/h (NOT 1080 t/h)
        assertEquals(108.0, data.intensityTonsPerHour, 0.1)
    }
}
