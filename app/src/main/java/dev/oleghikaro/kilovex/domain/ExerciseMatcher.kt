package dev.oleghikaro.kilovex.domain

import dev.oleghikaro.kilovex.data.ExerciseEntity
import dev.oleghikaro.kilovex.data.ExerciseMuscleCrossRef

/**
 * Matches free-form Russian exercise names (e.g. from Gemini AI) to the verified catalog
 * and infers realistic muscle cross-refs when a truly custom exercise must be created.
 */
object ExerciseMatcher {

    const val AI_EXERCISE_NOTE = "Добавлено ИИ-тренером KiloVex"

    fun inferEquipment(name: String): String {
        val low = name.lowercase()
        return when {
            low.contains("штанг") -> "Штанга"
            low.contains("гантел") -> "Гантели"
            low.contains("гир") -> "Гиря"
            low.contains("блок") || low.contains("кроссовер") || low.contains("канат") -> "Блок"
            low.contains("тренаж") || low.contains("смит") || low.contains("хаммер") -> "Тренажёр"
            low.contains("резин") || low.contains("эспандер") -> "Резинки"
            else -> "Свой вес"
        }
    }

    private val NON_WORD_REGEX = Regex("[^a-zа-я0-9]+")
    private val PARENS_REGEX = Regex("\\([^)]*\\)")
    private val STOP_WORDS = setOf(
        "на", "со", "с", "в", "во", "и", "или", "из", "от", "до", "для", "по", "без", "при", "под", "над", "к", "за",
        "упражнение", "упражнения", "двумя", "двух", "рукой", "скамье", "скамьи", "пола", "полу", "хватом", "хват",
        "своим", "собственным", "весом", "веса", "классические", "классическая", "классический", "ez", "гриф", "грифом"
    )

    /** Phrases that mean the same movement are brought to one wording before comparing. */
    private val SYNONYMS = listOf(
        Regex("\\bсгибан[а-я]* рук\\b") to "подъем бицепс",
        Regex("\\bразгибан[а-я]* рук\\b") to "разгибание трицепс",
        Regex("\\bодной рукой\\b") to "одной",
        Regex("\\bна плечах\\b") to "",
        Regex("\\bна горизонтальной скамье\\b") to "лежа",
        Regex("\\b(штанги|гантелей|гантели) к поясу\\b") to "$1 в наклоне",
        Regex("\\bвертикальн[а-я]* блок") to "верхнего блок"
    )

    /** Within one group different words mean different exercises (lying vs standing, barbell vs dumbbell...). */
    private val POSITION = setOf("лежа", "стоя", "сидя", "наклонная", "наклон", "отрицательная")
    private val EQUIPMENT = setOf("штанга", "гантели", "гиря", "блок", "тренажер", "резина")
    private val MOVEMENT = setOf(
        "жим", "тяга", "подъем", "сгиб", "разг", "разв", "свед", "прив", "отве", "прис", "выпа", "подт", "отжи",
        "скру", "махи", "шраг", "план", "мост", "зашаг"
    )
    private val BODY_PART = setOf("ноги", "запя", "паль", "шеи", "носок")

    /** A special variant must be named by both sides, otherwise it is another exercise. */
    private val VARIANT_STEMS = setOf(
        "фран", "обра", "румы", "сумо", "болг", "сисс", "гакк", "фрон", "пист", "дефи", "плин", "косы", "боко",
        "русс", "норд", "арно", "моло", "конц", "плие", "спли", "гобл", "подб", "узки", "широ", "одно", "попе",
        "мерт", "авст", "лопа", "динам", "плеч"
    )

    /** Bare names without details -> the most common catalog exercise. */
    private val BARE_NAMES = mapOf("подтягивания" to "подтягивания широким хватом", "жим лежа" to "жим штанги лежа")

    private fun canonicalWord(w: String): String = when {
        w.startsWith("наклонн") -> "наклонная"
        w.startsWith("наклон") -> "наклон"
        w.startsWith("отрицат") -> "отрицательная"
        w.startsWith("штанг") -> "штанга"
        w.startsWith("гантел") -> "гантели"
        w == "гиря" || w.startsWith("гир") -> "гиря"
        w.startsWith("блок") || w.startsWith("кроссовер") || w.startsWith("канат") -> "блок"
        w.startsWith("тренаж") || w.startsWith("хаммер") || w.startsWith("смит") || w.startsWith("машин") -> "тренажер"
        w.startsWith("резин") || w.startsWith("эспандер") -> "резина"
        w == "ног" || w.startsWith("ноги") || w.startsWith("ногам") -> "ноги"
        w.startsWith("носк") || w.startsWith("носок") -> "носок"
        w.startsWith("тяг") -> "тяга"
        w.startsWith("подъем") -> "подъем"
        w.startsWith("зашаг") -> "зашаг"
        w == "лежа" || w == "стоя" || w == "сидя" || w == "жим" -> w
        else -> w.take(4)
    }

    private fun featuresOf(name: String): Set<String> {
        var n = normalizeRu(name)
        for ((from, to) in SYNONYMS) n = n.replace(from, to)
        val f = n.split(' ').filter { it.length >= 3 && it !in STOP_WORDS }.map(::canonicalWord).toMutableSet()
        // "лёжа на наклонной скамье" is the inclined variant, not the flat one
        if ("наклонная" in f || "отрицательная" in f) f.remove("лежа")
        return f
    }

    private fun equipmentFeature(equipment: String): String? =
        normalizeRu(equipment).split(' ').map(::canonicalWord).firstOrNull { it in EQUIPMENT }

    private fun conflicts(a: Set<String>, b: Set<String>, group: Set<String>): Boolean {
        val ga = a.intersect(group)
        val gb = b.intersect(group)
        return ga.isNotEmpty() && gb.isNotEmpty() && ga.intersect(gb).isEmpty()
    }

    fun normalizeRu(s: String): String {
        return s.lowercase()
            .replace('ё', 'е')
            .replace(PARENS_REGEX, " ")
            .replace(NON_WORD_REGEX, " ")
            .trim()
    }

    /**
     * Returns the catalog exercise only when it is really the same movement. When in doubt returns null:
     * a new custom exercise is better than silently replacing, say, an overhead press with a bench press.
     */
    fun findBestMatch(queryName: String, catalog: List<ExerciseEntity>): ExerciseEntity? {
        val rawQ = normalizeRu(queryName)
        if (rawQ.isBlank() || catalog.isEmpty()) return null
        val normQ = BARE_NAMES[rawQ] ?: rawQ

        // Prefer verified catalog exercises over custom stubs
        val ordered = catalog.sortedBy { if (it.isCustom) 1 else 0 }

        // 1. Exact match; the full name goes first, because some names differ only in parentheses
        val fullQ = queryName.trim().lowercase().replace('ё', 'е')
        ordered.firstOrNull { it.name.trim().lowercase().replace('ё', 'е') == fullQ }?.let { return it }
        ordered.firstOrNull { normalizeRu(it.name) == rawQ }?.let { return it }
        ordered.firstOrNull { normalizeRu(it.name) == normQ }?.let { return it }

        // 2. Same movement, position and equipment, with nearly the same details
        val q = featuresOf(normQ)
        if (q.isEmpty()) return null
        val queryNamesEquipment = q.any { it in EQUIPMENT }

        return ordered.mapNotNull { ex ->
            val c = featuresOf(ex.name).toMutableSet()
            // "Румынская тяга" is a barbell exercise even though its name does not say so
            if (queryNamesEquipment && c.none { it in EQUIPMENT }) equipmentFeature(ex.equipment)?.let { c.add(it) }
            if (listOf(POSITION, EQUIPMENT, MOVEMENT, BODY_PART).any { conflicts(q, c, it) }) return@mapNotNull null
            if (q.intersect(VARIANT_STEMS) != c.intersect(VARIANT_STEMS)) return@mapNotNull null
            if (q.intersect(BODY_PART) != c.intersect(BODY_PART)) return@mapNotNull null
            val score = q.intersect(c).size.toDouble() / q.union(c).size
            if (score >= MIN_SIMILARITY) ex to score else null
        }.maxByOrNull { it.second }?.first
    }

    private const val MIN_SIMILARITY = 0.6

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
            // Must go before the chest branch: these names also contain "жим", "наклон", "разводк" or "отжимания"
            n.contains("жим ногами") ->
                add(listOf("quads", "glutes"), listOf("calves", "hamstrings"), listOf("abs", "lower_back"))

            n.contains("французск") || n.contains("узким хватом") && n.contains("жим") || n.contains("обратные отжимания") ->
                add(listOf("triceps"), listOf("chest", "front_delts"))

            (n.contains("разводк") || n.contains("разведени") || n.contains("махи")) && (n.contains("в наклоне") || n.contains("задн")) ->
                add(listOf("rear_delts"), listOf("mid_back", "traps"))

            n.contains("разведени") && !n.contains("ног") && (n.contains("лежа") || n.contains("наклонн")) ->
                add(listOf("chest"), listOf("front_delts"))

            n.contains("разведени") && !n.contains("ног") ->
                add(listOf("side_delts"), listOf("front_delts", "traps"))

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

            n.contains("трицепс") || n.contains("француз") || n.contains("разгибание рук") || n.contains("разгибания рук") ->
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
