package dev.oleghikaro.kilovex

import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.domain.ExerciseMatcher
import dev.oleghikaro.kilovex.domain.TrainingMath
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Runs the matcher against the real bundled catalog, not a couple of hand-made rows. */
class ExerciseMatcherTest {
    private val catalog: List<ExerciseEntity> by lazy {
        val arr = JSONArray(File("src/main/assets/exercises_catalog_ru.json").readText(Charsets.UTF_8))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            ExerciseEntity(id = it + 1L, name = o.getString("name"), equipment = o.getString("equipment"), instructions = "")
        }
    }

    private fun match(name: String) = ExerciseMatcher.findBestMatch(name, catalog)?.name

    @Test
    fun everyCatalogNameMatchesItself() {
        catalog.forEach { assertEquals(it.name, match(it.name)) }
    }

    @Test
    fun commonAiNames_matchTheSameMovement() {
        val expected = mapOf(
            "Жим штанги лежа на горизонтальной скамье" to "Жим штанги лёжа",
            "Жим лёжа" to "Жим штанги лёжа",
            "Жим штанги стоя" to "Армейский жим стоя",
            "Жим гантелей лёжа на наклонной скамье" to "Жим гантелей на наклонной скамье",
            "Сгибание рук со штангой" to "Подъём штанги на бицепс",
            "Сгибания рук с гантелями" to "Подъём гантелей на бицепс",
            "Разгибания на трицепс в блоке" to "Разгибание на трицепс в блоке",
            "Разгибание рук на блоке" to "Разгибание на трицепс в блоке",
            "Тяга штанги к поясу" to "Тяга штанги в наклоне",
            "Тяга гантелей в наклоне" to "Тяга двух гантелей в наклоне",
            "Тяга гантели одной рукой в наклоне" to "Тяга гантели одной рукой",
            "Жим ногами" to "Жим ногами в тренажёре",
            "Приседания" to "Приседания со своим весом",
            "Приседания со штангой на плечах" to "Приседания со штангой",
            "Подтягивания" to "Подтягивания широким хватом",
            "Отжимания" to "Отжимания от пола",
            "Скручивания" to "Классические скручивания на полу",
            "Ягодичный мостик" to "Ягодичный мост с пола"
        )
        val wrong = expected.mapNotNull { (q, e) -> match(q).let { if (it == e) null else "$q -> $it, expected $e" } }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test
    fun differentExercises_areNotSubstituted() {
        val names = listOf(
            "Жим гантелей стоя", "Разведение гантелей сидя", "Румынская тяга с гантелями", "Бег на дорожке",
            "Становая тяга с гантелями"
        )
        val wrong = names.mapNotNull { q -> match(q)?.let { "$q -> $it" } }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test
    fun inferredMuscles_doNotFallIntoChest() {
        fun primary(n: String) = ExerciseMatcher.inferMuscleRefs(1, n).filter { it.role == "PRIMARY" }.map { it.muscleId }
        assertEquals(listOf("quads", "glutes"), primary("Жим ногами в наклонном тренажёре"))
        assertEquals(listOf("rear_delts"), primary("Разводка гантелей в наклоне"))
        assertEquals(listOf("rear_delts"), primary("Разведение гантелей в наклоне"))
        assertEquals(listOf("side_delts"), primary("Разведение гантелей сидя"))
        assertEquals(listOf("triceps"), primary("Французский жим лёжа"))
        assertEquals(listOf("front_delts"), primary("Жим гантелей стоя"))
        assertEquals(listOf("chest"), primary("Жим гантелей лёжа"))
    }

    @Test
    fun mergeExerciseOrder_keepsUserOrder() {
        assertEquals(listOf(3L, 1L, 2L), TrainingMath.mergeExerciseOrder(listOf(3, 1, 2), listOf(1, 2, 3)))
        assertEquals(listOf(3L, 2L, 4L), TrainingMath.mergeExerciseOrder(listOf(3, 1, 2), listOf(2, 3, 4)))
        assertEquals(listOf(1L, 2L), TrainingMath.mergeExerciseOrder(emptyList(), listOf(1, 2)))
    }
}
