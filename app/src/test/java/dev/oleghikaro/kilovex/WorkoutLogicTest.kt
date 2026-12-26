package dev.oleghikaro.kilovex

import dev.oleghikaro.kilovex.ai.CoachSession
import dev.oleghikaro.kilovex.data.WorkoutSetEntity
import dev.oleghikaro.kilovex.domain.ExerciseMatcher
import dev.oleghikaro.kilovex.domain.TrainingMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class WorkoutLogicTest {
    private fun set(id: Long, ex: Long, kg: Double = 0.0, reps: Int = 5, done: Boolean = true, group: Int? = null, type: String = "N") =
        WorkoutSetEntity(id = id, sessionId = 1, exerciseId = ex, setNumber = id.toInt(), weightKg = kg, reps = reps, isCompleted = done, supersetGroup = group, setType = type)

    @Test
    fun records_equalSetsCountOnce() {
        val history = listOf(set(1, 1, 80.0))
        assertEquals(setOf(2L), TrainingMath.findPersonalRecords(history, listOf(set(2, 1, 90.0), set(3, 1, 90.0), set(4, 1, 90.0))))
        // Growing weights: only the best one stays a record
        assertEquals(setOf(4L), TrainingMath.findPersonalRecords(history, listOf(set(2, 1, 85.0), set(3, 1, 90.0), set(4, 1, 95.0))))
        // Best 1RM and heaviest single are different achievements
        assertEquals(setOf(2L, 3L), TrainingMath.findPersonalRecords(history, listOf(set(2, 1, 85.0, 8), set(3, 1, 95.0, 1))))
        assertEquals(emptySet<Long>(), TrainingMath.findPersonalRecords(emptyList(), listOf(set(2, 1, 90.0))))
        assertEquals(emptySet<Long>(), TrainingMath.findPersonalRecords(history, listOf(set(2, 1, 90.0, done = false), set(3, 1, 90.0, type = "W"))))
    }

    @Test
    fun superset_linkAndUnlink() {
        val sets = listOf(set(1, 10), set(2, 20), set(3, 30))
        val linked = TrainingMath.toggleSuperset(10, 20, sets)
        assertEquals(listOf(10L to 1, 20L to 1), linked.map { it.exerciseId to it.supersetGroup })
        val now = linked + sets[2]
        // Joining an existing group makes a triset
        assertEquals(setOf(1), TrainingMath.toggleSuperset(30, 10, now).map { it.supersetGroup }.toSet())
        // Unlinking one of two releases both
        assertEquals(listOf(10L, 20L), TrainingMath.toggleSuperset(10, 20, now).filter { it.supersetGroup == null }.map { it.exerciseId })
        assertTrue(TrainingMath.toggleSuperset(30, null, sets).isEmpty())
    }

    @Test
    fun superset_restOnlyAfterFullRound() {
        val order = listOf(10L, 20L)
        fun sets(a: Int, b: Int) = (1..2).map { set(it.toLong(), 10, done = it <= a, group = 1) } +
            (1..2).map { set(10L + it, 20, done = it <= b, group = 1) }
        assertEquals(20L, TrainingMath.nextInSuperset(10, order, sets(1, 0)))
        assertNull(TrainingMath.nextInSuperset(20, order, sets(1, 1)))
        assertEquals(20L, TrainingMath.nextInSuperset(10, order, sets(2, 1)))
        assertNull(TrainingMath.nextInSuperset(20, order, sets(2, 2)))
        assertNull(TrainingMath.nextInSuperset(10, order, listOf(set(1, 10), set(2, 20))))
    }

    @Test
    fun superset_nextRoundStartsFromFirstAndLoneGroupIsIgnored() {
        val pair = listOf(set(1, 10, group = 1), set(2, 10, done = false, group = 1), set(3, 20, group = 1), set(4, 20, done = false, group = 1))
        assertEquals(10L, TrainingMath.supersetRoundStart(20, listOf(10, 20), pair))
        assertNull(TrainingMath.supersetRoundStart(20, listOf(10, 20), pair.map { it.copy(isCompleted = true) }))
        val lone = listOf(set(1, 10, group = 1), set(5, 30))
        assertNull(TrainingMath.supersetRoundStart(10, listOf(10, 30), lone))
        assertEquals(listOf(2, 2), TrainingMath.toggleSuperset(10, 30, lone).map { it.supersetGroup })
    }

    @Test
    fun weightsKeepQuarters() {
        assertEquals("61.25", TrainingMath.formatWeight(61.25))
        assertEquals("62.5", TrainingMath.formatWeight(62.5))
        assertEquals("100", TrainingMath.formatWeight(100.0))
        assertEquals("8.3", TrainingMath.formatWeight(8.3333))
        assertEquals("220.5", TrainingMath.formatWeight(TrainingMath.kgToLb(100.0)))
        assertEquals("225", TrainingMath.formatWeight(TrainingMath.kgToLb(TrainingMath.lbToKg(225.0))))
    }

    @Test
    fun weeklyStreak_allowsRestDays() {
        val today = LocalDate.of(2026, 12, 23) // Wednesday
        fun ts(d: LocalDate) = d.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        fun streak(vararg d: LocalDate) = TrainingMath.computeStreakWeeks(d.map(::ts), ZoneOffset.UTC, today)
        assertEquals(0, streak())
        assertEquals(3, streak(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 7)))
        // Nothing yet this week: last week still counts
        assertEquals(2, streak(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 8)))
        assertEquals(0, streak(LocalDate.of(2026, 12, 11)))
    }

    @Test
    fun namesAndEquipment() {
        assertEquals("Скручивания на верхнем", TrainingMath.shortExerciseName("Скручивания на верхнем блоке"))
        assertEquals("Разгибание на трицепс", TrainingMath.shortExerciseName("Разгибание на трицепс в блоке"))
        assertEquals("Становая тяга", TrainingMath.shortExerciseName("Становая тяга сумо"))
        assertEquals("Блок", ExerciseMatcher.inferEquipment("Разгибания на трицепс в блоке"))
    }

    @Test
    fun coachReply_keepsTextWhenConnectionBreaks() {
        assertEquals("Начало ответа\n\n⚠️ Связь прервалась", CoachSession.buildReply("Начало ответа", null, "Связь прервалась").text)
        assertEquals("⚠️ Лимит", CoachSession.buildReply("", null, "Лимит").text)
        assertEquals("Ответ", CoachSession.buildReply("Ответ", null, null).text)
    }
}
