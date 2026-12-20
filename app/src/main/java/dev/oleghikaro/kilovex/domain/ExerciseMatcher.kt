package dev.oleghikaro.kilovex.domain

import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.ExerciseMuscleCrossRef

/**
 * Matches free-form Russian exercise names (e.g. from Gemini AI) to the verified catalog
 * and infers realistic muscle cross-refs when a truly custom exercise must be created.
 */
object ExerciseMatcher {

    private val NON_WORD_REGEX = Regex("[^a-zа-я0-9]+")
    private val PARENS_REGEX = Regex("\\([^)]*\\)")
    private val STOP_WORDS = setOf(
        "на", "со", "с", "в", "во", "и", "или", "из", "от", "до", "для", "по", "без", "при", "под", "над",
        "упражнение", "упражнения", "одной", "одного", "двумя", "двух", "руки", "рукой", "ноги", "ногой",
        "горизонтальной", "скамье", "полу", "стоя", "сидя", "лежа", "наклоне", "верх", "низ"
    )

    fun normalizeRu(s: String): String {
        return s.lowercase()
            .replace('ё', 'е')
            .replace(PARENS_REGEX, " ")
            .replace(NON_WORD_REGEX, " ")
            .trim()
    }

    private fun tokensOf(s: String): Set<String> {
        return normalizeRu(s)
            .split(' ')
            .filter { it.length >= 3 && it !in STOP_WORDS }
            .toSet()
    }

    fun findBestMatch(queryName: String, catalog: List<ExerciseEntity>): ExerciseEntity? {
        val normQ = normalizeRu(queryName)
        if (normQ.isBlank() || catalog.isEmpty()) return null

        // Prefer verified catalog exercises over custom stubs
        val ordered = catalog.sortedBy { if (it.isCustom) 1 else 0 }

        // 1. Exact normalized match
        ordered.firstOrNull { normalizeRu(it.name) == normQ }?.let { return it }

        // 2. Substring match (pick best length closeness)
        val subMatches = ordered.mapNotNull { ex ->
            val normE = normalizeRu(ex.name)
            if (normE.length >= 5 && normQ.length >= 5 && (normE.contains(normQ) || normQ.contains(normE))) {
                val ratio = minOf(normE.length, normQ.length).toDouble() / maxOf(normE.length, normQ.length).toDouble()
                Triple(ex, ratio, if (ex.isCustom) 0 else 1)
            } else null
        }
        if (subMatches.isNotEmpty()) {
            val bestSub = subMatches.maxWithOrNull(compareBy({ it.third }, { it.second }))
            if (bestSub != null && bestSub.second >= 0.42) return bestSub.first
        }

        // 3. Token overlap (handles "жим штанги лежа на горизонтальной скамье" -> "Жим штанги лёжа")
        val qTokens = tokensOf(queryName)
        if (qTokens.isEmpty()) return null

        val scored = ordered.mapNotNull { ex ->
            val eTokens = tokensOf(ex.name)
            if (eTokens.isEmpty()) return@mapNotNull null
            val shared = qTokens.intersect(eTokens).size
            val minNeeded = if (qTokens.size == 1) 1 else 2
            if (shared < minNeeded) return@mapNotNull null
            val coverage = shared.toDouble() / minOf(qTokens.size, eTokens.size).toDouble()
            val jaccard = shared.toDouble() / qTokens.union(eTokens).size.toDouble()
            val score = coverage * 0.6 + jaccard * 0.4
            if (score >= 0.45) Triple(ex, score, if (ex.isCustom) 0 else 1) else null
        }
        return scored.maxWithOrNull(compareBy({ it.third }, { it.second }))?.first
    }

    /**
     * Infers anatomical muscle links for custom/AI exercises so the 3D muscle map and
     * workout analytics ALWAYS illuminate instead of showing 0/18.
     */
    fun inferMuscleRefs(exerciseId: Long, name: String): List<ExerciseMuscleCrossRef> {
        val n = name.lowercase().replace('ё', 'е')
        val primary = linkedSetOf<String>()
        val secondary = linkedSetOf<String>()
        val stabilizer = linkedSetOf<String>()

        fun add(p: List<String>, s: List<String> = emptyList(), st: List<String> = emptyList()) {
            primary.addAll(p)
            secondary.addAll(s)
            stabilizer.addAll(st)
        }

        when {
            // Chest pressing & flys
            (n.contains("жим") && (n.contains("лежа") || n.contains("груд") || n.contains("наклон"))) ||
                n.contains("отжимания от пола") || n.contains("сведение рук") || n.contains("кроссовер") ||
                n.contains("разводк") || (n.contains("отжимани") && !n.contains("брусь")) ->
                add(listOf("chest"), listOf("front_delts", "triceps"))

            // Vertical press / shoulders
            n.contains("армейск") || (n.contains("жим") && (n.contains("плеч") || n.contains("стоя") || n.contains("над головой") || n.contains("арнольд"))) ->
                add(listOf("front_delts"), listOf("side_delts", "triceps", "traps"), listOf("abs", "lower_back"))

            n.contains("задн") && (n.contains("дельт") || n.contains("махи")) || n.contains("face pull") || n.contains("к лицу") ->
                add(listOf("rear_delts"), listOf("mid_back", "traps"))

            n.contains("дельт") || n.contains("плеч") || n.contains("махи") && !n.contains("гир") ->
                add(listOf("side_delts"), listOf("front_delts", "traps"))

            // Dips & triceps
            n.contains("брусь") ->
                add(listOf("triceps", "chest"), listOf("front_delts"))

            n.contains("трицепс") || n.contains("француз") || n.contains("разгибание рук") ->
                add(listOf("triceps"))

            // Biceps & forearms
            n.contains("бицепс") || n.contains("молот") || n.contains("сгибание рук") || n.contains("сгибания рук") ->
                add(listOf("biceps"), listOf("forearms"))

            n.contains("предплеч") || n.contains("кист") || n.contains("запяст") ->
                add(listOf("forearms"))

            // Lats / vertical pull
            n.contains("подтяг") || n.contains("верхнего блока") || n.contains("широчайш") || n.contains("пуловер") ->
                add(listOf("lats"), listOf("mid_back", "biceps"), listOf("forearms"))

            // Rows / mid back
            n.contains("тяга") && (n.contains("пояс") || n.contains("горизонт") || n.contains("наклон") || n.contains("блока") || n.contains("гантел") || n.contains("т-гриф")) || n.contains("гребл") ->
                add(listOf("mid_back", "lats"), listOf("rear_delts", "biceps"), listOf("lower_back", "forearms"))

            // Hinge / deadlift / kettlebell swings
            n.contains("румын") || n.contains("станов") || n.contains("мертв") || n.contains("гиперэкстенз") || n.contains("гуд морнинг") || (n.contains("махи") && n.contains("гир")) ->
                add(listOf("hamstrings", "glutes"), listOf("lower_back"), listOf("traps", "forearms", "abs"))

            n.contains("сгибание ног") || n.contains("сгибания ног") ->
                add(listOf("hamstrings"))

            n.contains("разгибание ног") || n.contains("разгибания ног") ->
                add(listOf("quads"))

            // Squats, lunges, jumps
            n.contains("присед") || n.contains("выпад") || n.contains("зашаг") || n.contains("жим ногами") || n.contains("прыж") || n.contains("пого") || n.contains("болгарск") ->
                add(listOf("quads", "glutes"), listOf("calves", "hamstrings"), listOf("abs", "lower_back"))

            // Glutes & adductors
            n.contains("ягодиц") || n.contains("мостик") || n.contains("отведение ноги") ->
                add(listOf("glutes"), listOf("hamstrings"))

            n.contains("приведение") || n.contains("внутренн") ->
                add(listOf("adductors"))

            // Calves
            n.contains("носк") || n.contains("икр") || n.contains("голен") ->
                add(listOf("calves"))

            // Core / abs
            n.contains("пресс") || n.contains("скруч") || n.contains("планк") || n.contains("вакуум") || n.contains("колес") || n.contains("подъем ног") || n.contains("подъём ног") ->
                add(listOf("abs"), listOf("lower_back"))

            // Traps & neck
            n.contains("трапец") || n.contains("шраг") ->
                add(listOf("traps"), listOf("forearms"))

            n.contains("шея") || n.contains("шеи") ->
                add(listOf("neck"))

            // Generic kettlebell fallback
            n.contains("гир") ->
                add(listOf("glutes", "hamstrings"), listOf("lower_back", "side_delts"), listOf("abs"))

            else ->
                add(listOf("abs"), listOf("lower_back"))
        }

        secondary.removeAll(primary)
        stabilizer.removeAll(primary)
        stabilizer.removeAll(secondary)

        return buildList {
            primary.forEach { add(ExerciseMuscleCrossRef(exerciseId, it, "PRIMARY", 1.0f)) }
            secondary.forEach { add(ExerciseMuscleCrossRef(exerciseId, it, "SECONDARY", 0.5f)) }
            stabilizer.forEach { add(ExerciseMuscleCrossRef(exerciseId, it, "STABILIZER", 0.25f)) }
        }
    }
}
