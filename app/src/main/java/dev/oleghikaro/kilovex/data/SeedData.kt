package dev.oleghikaro.kilovex.data

object SeedData {
    val muscles = listOf(
        MuscleGroupEntity("chest", "Грудные", "FRONT"),
        MuscleGroupEntity("front_delts", "Передние дельты", "FRONT"),
        MuscleGroupEntity("side_delts", "Средние дельты", "FRONT"),
        MuscleGroupEntity("biceps", "Бицепс", "FRONT"),
        MuscleGroupEntity("forearms", "Предплечья", "FRONT"),
        MuscleGroupEntity("abs", "Пресс", "FRONT"),
        MuscleGroupEntity("quads", "Квадрицепсы", "FRONT"),
        MuscleGroupEntity("traps", "Трапеции", "BACK"),
        MuscleGroupEntity("rear_delts", "Задние дельты", "BACK"),
        MuscleGroupEntity("lats", "Широчайшие", "BACK"),
        MuscleGroupEntity("mid_back", "Середина спины", "BACK"),
        MuscleGroupEntity("triceps", "Трицепс", "BACK"),
        MuscleGroupEntity("lower_back", "Поясница", "BACK"),
        MuscleGroupEntity("glutes", "Ягодицы", "BACK"),
        MuscleGroupEntity("hamstrings", "Бицепс бедра", "BACK"),
        MuscleGroupEntity("calves", "Икры", "BACK")
    )

    val muscleNameMap: Map<String, String> = muscles.associate { it.id to it.nameRu }

    data class SeedExercise(
        val name: String,
        val equipment: String,
        val instructions: String,
        val mistakes: String,
        val videoUrl: String,
        val imageUrlsCsv: String = "",
        val primary: List<String>,
        val secondary: List<String> = emptyList(),
        val stabilizer: List<String> = emptyList()
    )

    val exercises = listOf(
        // === CHEST ===
        SeedExercise(
            name = "Жим штанги лёжа",
            equipment = "Штанга",
            instructions = "Сведи лопатки, упри стопы в пол. Опускай гриф к нижней части груди под углом локтей ~45–60°, жми вверх по лёгкой дуге к плечам.",
            mistakes = "Отрыв таза от скамьи, разведение локтей на 90°, отбив грифа от груди.",
            videoUrl = "https://www.youtube.com/watch?v=rT7DgCr-3pg",
            primary = listOf("chest"),
            secondary = listOf("front_delts", "triceps"),
            stabilizer = listOf("abs", "lats")
        ),
        SeedExercise(
            name = "Жим гантелей на наклонной скамье",
            equipment = "Гантели",
            instructions = "Установи скамью 30°. Опускай гантели глубоко вдоль груди, растягивая верх грудных, затем выжми вверх без удара друг о друга.",
            mistakes = "Слишком крутой угол (45–60°) — нагрузка уходит в дельты; укороченная амплитуда.",
            videoUrl = "https://www.youtube.com/watch?v=8iPEnn-ltC8",
            primary = listOf("chest", "front_delts"),
            secondary = listOf("triceps"),
            stabilizer = listOf("abs")
        ),
        SeedExercise(
            name = "Разведение гантелей лёжа",
            equipment = "Гантели",
            instructions = "Слегка согни локти и зафиксируй угол. Плавно разводи руки в стороны до приятного растяжения груди, своди по дуге.",
            mistakes = "Слишком большой вес и превращение разводки в жим.",
            videoUrl = "https://www.youtube.com/watch?v=eozdVDA78K0",
            primary = listOf("chest"),
            secondary = listOf("front_delts"),
            stabilizer = listOf("biceps")
        ),
        SeedExercise(
            name = "Сведение рук в кроссовере",
            equipment = "Блок",
            instructions = "Выйди на шаг вперёд, корпус слегка наклони. Своди рукояти перед собой, задерживаясь на 1 секунду в пиковом сокращении.",
            mistakes = "Рывки корпусом и сведение за счёт трапеций.",
            videoUrl = "https://www.youtube.com/watch?v=Iwe6AmxVf7o",
            primary = listOf("chest"),
            secondary = listOf("front_delts"),
            stabilizer = listOf("abs")
        ),
        SeedExercise(
            name = "Жим в хаммере (тренажёр)",
            equipment = "Тренажёр",
            instructions = "Отрегулируй сиденье так, чтобы рукояти были на уровне середины груди. Держи плечи опущенными и жми плавно.",
            mistakes = "Подъём плеч к ушам и неполное опускание.",
            videoUrl = "https://www.youtube.com/watch?v=xUm0BiZCWlQ",
            primary = listOf("chest"),
            secondary = listOf("triceps", "front_delts")
        ),
        SeedExercise(
            name = "Отжимания на брусьях (грудь)",
            equipment = "Свой вес",
            instructions = "Наклони корпус вперёд на 20–30°, слегка разведи локти. Опускайся до угла ~90° в локте и мощно выжми себя вверх.",
            mistakes = "Слишком глубокое опускание с болью в плечах; вертикальный корпус.",
            videoUrl = "https://www.youtube.com/watch?v=2z8JmcrW-As",
            primary = listOf("chest", "triceps"),
            secondary = listOf("front_delts"),
            stabilizer = listOf("abs")
        ),
        SeedExercise(
            name = "Отжимания от пола",
            equipment = "Свой вес",
            instructions = "Держи тело прямой линией, напряги пресс и ягодицы. Опускай грудь почти до пола и отжимайся до полного выпрямления.",
            mistakes = "Прогиб в пояснице или подъём таза вверх.",
            videoUrl = "https://www.youtube.com/watch?v=IODxDxX7oi4",
            primary = listOf("chest"),
            secondary = listOf("triceps", "front_delts"),
            stabilizer = listOf("abs")
        ),

        // === BACK ===
        SeedExercise(
            name = "Подтягивания широким хватом",
            equipment = "Свой вес",
            instructions = "Начинай движение с опускания лопаток. Тяни верх груди к перекладине, сводя локти вниз к рёбрам.",
            mistakes = "Раскачка, неполное выпрямление рук внизу, задирание подбородка.",
            videoUrl = "https://www.youtube.com/watch?v=eGo4IYlbE5g",
            primary = listOf("lats"),
            secondary = listOf("biceps", "mid_back", "rear_delts"),
            stabilizer = listOf("abs", "forearms")
        ),
        SeedExercise(
            name = "Тяга верхнего блока к груди",
            equipment = "Блок",
            instructions = "Слегка отклони корпус (10–15°), тяни рукоять к верхней части груди, концентрируясь на движении локтей вниз.",
            mistakes = "Тяга за голову, сильное отклонение назад с инерцией.",
            videoUrl = "https://www.youtube.com/watch?v=CAwf7n6Luuc",
            primary = listOf("lats"),
            secondary = listOf("biceps", "mid_back"),
            stabilizer = listOf("forearms")
        ),
        SeedExercise(
            name = "Тяга штанги в наклоне",
            equipment = "Штанга",
            instructions = "Наклон корпуса 35–45°, спина ровная. Тяни гриф к нижней части живота, сжимая лопатки вверху.",
            mistakes = "Округление поясницы, подброс корпуса вверх.",
            videoUrl = "https://www.youtube.com/watch?v=FWJR5Ve8bnQ",
            primary = listOf("mid_back", "lats"),
            secondary = listOf("rear_delts", "biceps", "traps"),
            stabilizer = listOf("lower_back", "hamstrings", "forearms")
        ),
        SeedExercise(
            name = "Тяга гантели одной рукой",
            equipment = "Гантели",
            instructions = "Опрись коленом и ладонью о скамью. Тяни гантель по дуге к тазу, максимально растягивая широчайшую внизу.",
            mistakes = "Сильный поворот корпуса для помощи рывком.",
            videoUrl = "https://www.youtube.com/watch?v=roCP6wCXPqo",
            primary = listOf("lats"),
            secondary = listOf("mid_back", "biceps", "rear_delts"),
            stabilizer = listOf("abs", "forearms")
        ),
        SeedExercise(
            name = "Тяга горизонтального блока",
            equipment = "Блок",
            instructions = "Сиди с ровной спиной. Веди рукоять к животу, сводя лопатки и не заваливаясь назад.",
            mistakes = "Сильное раскачивание поясницей вперёд-назад.",
            videoUrl = "https://www.youtube.com/watch?v=GZbfZ033f74",
            primary = listOf("mid_back", "lats"),
            secondary = listOf("biceps", "rear_delts", "traps"),
            stabilizer = listOf("lower_back")
        ),
        SeedExercise(
            name = "Тяга к лицу (Face Pull)",
            equipment = "Блок",
            instructions = "Установи канат на уровне лица. Тяни к переносице, разводя кисти в стороны и сводя лопатки.",
            mistakes = "Большой вес и тяга поясницей вместо задней дельты.",
            videoUrl = "https://www.youtube.com/watch?v=rep-qVOkqgk",
            primary = listOf("rear_delts"),
            secondary = listOf("mid_back", "traps")
        ),
        SeedExercise(
            name = "Становая тяга",
            equipment = "Штанга",
            instructions = "Гриф над серединой стопы, спина нейтральная, грудь вперёд. Толкай пол ногами, держа штангу вплотную к голеням.",
            mistakes = "Округление поясницы, увод грифа далеко от ног.",
            videoUrl = "https://www.youtube.com/watch?v=op9kVnSso6Q",
            primary = listOf("lower_back", "glutes", "hamstrings"),
            secondary = listOf("traps", "quads", "lats"),
            stabilizer = listOf("forearms", "abs")
        ),
        SeedExercise(
            name = "Гиперэкстензия",
            equipment = "Тренажёр",
            instructions = "Подушки на уровне тазовых костей. Опускайся под контролем и поднимайся до прямой линии корпуса без переразгиба.",
            mistakes = "Резкий прогиб в пояснице выше горизонтали.",
            videoUrl = "https://www.youtube.com/watch?v=ph3pddpKzzw",
            primary = listOf("lower_back", "glutes"),
            secondary = listOf("hamstrings")
        ),
        SeedExercise(
            name = "Шраги со штангой",
            equipment = "Штанга",
            instructions = "Держи руки прямыми. Тяни плечи строго вверх к ушам, задержись на секунду и медленно опусти.",
            mistakes = "Круговые вращения плечами с тяжёлым весом.",
            videoUrl = "https://www.youtube.com/watch?v=cJRVVxmytaM",
            primary = listOf("traps"),
            secondary = listOf("forearms")
        ),

        // === SHOULDERS ===
        SeedExercise(
            name = "Армейский жим стоя",
            equipment = "Штанга",
            instructions = "Напряги ягодицы и пресс. Жми штангу строго вверх с подбородка, слегка уводя голову назад и возвращая под гриф вверху.",
            mistakes = "Сильный прогиб в пояснице, разведение локтей далеко в стороны.",
            videoUrl = "https://www.youtube.com/watch?v=2yjwXTZQDDI",
            primary = listOf("front_delts"),
            secondary = listOf("side_delts", "triceps", "traps"),
            stabilizer = listOf("abs", "lower_back")
        ),
        SeedExercise(
            name = "Жим гантелей сидя",
            equipment = "Гантели",
            instructions = "Спинка 80–85°. Опускай гантели до уровня ушей, локти слегка впереди плоскости корпуса, жми вверх.",
            mistakes = "Опускание слишком высоко (обрез амплитуды) или сильный прогиб.",
            videoUrl = "https://www.youtube.com/watch?v=qEwKCR5JCog",
            primary = listOf("front_delts", "side_delts"),
            secondary = listOf("triceps"),
            stabilizer = listOf("abs")
        ),
        SeedExercise(
            name = "Махи гантелями в стороны",
            equipment = "Гантели",
            instructions = "Слегка наклони корпус вперёд, поднимай руки через стороны чуть впереди плоскости тела до параллели с полом.",
            mistakes = "Раскачка, подъём трапециями, задирание кистей выше локтей.",
            videoUrl = "https://www.youtube.com/watch?v=3VcKaXpzqRo",
            primary = listOf("side_delts"),
            secondary = listOf("traps", "front_delts")
        ),
        SeedExercise(
            name = "Отведение руки в блоке",
            equipment = "Блок",
            instructions = "Рукоять на нижнем блоке. Отводи прямую руку в сторону по дуге — постоянное натяжение по всей амплитуде.",
            mistakes = "Поворот корпуса и инерция.",
            videoUrl = "https://www.youtube.com/watch?v=PPrzBWZDOhA",
            primary = listOf("side_delts"),
            secondary = listOf("traps")
        ),
        SeedExercise(
            name = "Разведение на заднюю дельту в тренажёре",
            equipment = "Тренажёр",
            instructions = "Прижми грудь к подушке. Разводи руки в стороны, ведя движение задними дельтами без сведения лопаток в самом начале.",
            mistakes = "Слишком большой вес и рывок спиной.",
            videoUrl = "https://www.youtube.com/watch?v=5YK4bgzXDp0",
            primary = listOf("rear_delts"),
            secondary = listOf("mid_back", "traps")
        ),

        // === ARMS ===
        SeedExercise(
            name = "Подъём штанги на бицепс",
            equipment = "Штанга",
            instructions = "Прижми локти к корпусу. Сгибай руки плавно, не забрасывая плечи вперёд, медленно опускай гриф.",
            mistakes = "Читинг спиной и рывок тазом.",
            videoUrl = "https://www.youtube.com/watch?v=kwG2ipFRgfo",
            primary = listOf("biceps"),
            secondary = listOf("forearms"),
            stabilizer = listOf("abs")
        ),
        SeedExercise(
            name = "Молотки с гантелями",
            equipment = "Гантели",
            instructions = "Нейтральный хват (ладони друг к другу). Сгибай руки к плечам, держа локти неподвижными.",
            mistakes = "Разворот локтей наружу и раскачка.",
            videoUrl = "https://www.youtube.com/watch?v=zC3nLlEvin4",
            primary = listOf("biceps", "forearms")
        ),
        SeedExercise(
            name = "Подъём гантелей на наклонной скамье",
            equipment = "Гантели",
            instructions = "Скамья 45–60°, плечи отведены назад. Отличное растяжение длинной головки бицепса.",
            mistakes = "Выдвижение локтей вперёд во время подъёма.",
            videoUrl = "https://www.youtube.com/watch?v=soxrZlIl35U",
            primary = listOf("biceps"),
            secondary = listOf("forearms")
        ),
        SeedExercise(
            name = "Разгибание на трицепс в блоке",
            equipment = "Блок",
            instructions = "Прижми локти к рёбрам. Разгибай руки до конца вниз, слегка разводя концы каната в стороны.",
            mistakes = "Гуляющие локти вперёд-назад, навал весом тела.",
            videoUrl = "https://www.youtube.com/watch?v=vB5OHsJ3EME",
            primary = listOf("triceps")
        ),
        SeedExercise(
            name = "Французский жим лёжа (EZ-гриф)",
            equipment = "Штанга",
            instructions = "Слегка отведи плечи назад. Опускай гриф за голову, сгибая только локти, и выжми обратно.",
            mistakes = "Широкое разведение локтей в стороны.",
            videoUrl = "https://www.youtube.com/watch?v=d_KZxkY_0cM",
            primary = listOf("triceps")
        ),
        SeedExercise(
            name = "Разгибание из-за головы с канатом",
            equipment = "Блок",
            instructions = "Развернись спиной к блоку, корпус чуть вперёд. Мощное растяжение длинной головки трицепса.",
            mistakes = "Сильный прогиб в пояснице.",
            videoUrl = "https://www.youtube.com/watch?v=YbX7Wd8jQ-Q",
            primary = listOf("triceps"),
            stabilizer = listOf("abs")
        ),
        SeedExercise(
            name = "Сгибание запястий со штангой",
            equipment = "Штанга",
            instructions = "Положи предплечья на бёдра или скамью ладонями вверх. Контролируемо опускай и сгибай кисти.",
            mistakes = "Отрыв предплечий от опоры.",
            videoUrl = "https://www.youtube.com/watch?v=7ac_qmBjkFI",
            primary = listOf("forearms")
        ),

        // === LEGS ===
        SeedExercise(
            name = "Приседания со штангой",
            equipment = "Штанга",
            instructions = "Стопы чуть шире плеч, носки 15–30°. Садись контролируемо до параллели или ниже, держа колени по линии носков.",
            mistakes = "Завал коленей внутрь, отрыв пяток, «клевок» тазом с потерей спины.",
            videoUrl = "https://www.youtube.com/watch?v=ultWZbUMPL8",
            primary = listOf("quads", "glutes"),
            secondary = listOf("hamstrings", "lower_back"),
            stabilizer = listOf("abs", "calves")
        ),
        SeedExercise(
            name = "Жим ногами в тренажёре",
            equipment = "Тренажёр",
            instructions = "Поясница плотно прижата к спинке. Опускай платформу глубоко, не отрывая таз, и жми без щелчка в коленях.",
            mistakes = "Полная блокировка коленей вверху, отрыв крестца.",
            videoUrl = "https://www.youtube.com/watch?v=IZxyjW7MPJQ",
            primary = listOf("quads"),
            secondary = listOf("glutes", "hamstrings")
        ),
        SeedExercise(
            name = "Разгибание ног в тренажёре",
            equipment = "Тренажёр",
            instructions = "Отрегулируй валик над голеностопом. Выпрямляй ноги плавно с паузой 1 с вверху.",
            mistakes = "Бросание веса вниз рывком.",
            videoUrl = "https://www.youtube.com/watch?v=YyvSfVjQeL0",
            primary = listOf("quads")
        ),
        SeedExercise(
            name = "Болгарские выпады с гантелями",
            equipment = "Гантели",
            instructions = "Заднюю ногу на скамью. Опускайся вниз, сохраняя колено передней ноги стабильным, толкайся пяткой.",
            mistakes = "Слишком короткий шаг и завал колена внутрь.",
            videoUrl = "https://www.youtube.com/watch?v=2C-uNgKwPLE",
            primary = listOf("quads", "glutes"),
            secondary = listOf("hamstrings"),
            stabilizer = listOf("abs", "calves")
        ),
        SeedExercise(
            name = "Румынская тяга",
            equipment = "Штанга",
            instructions = "Чуть согни колени и зафиксируй. Отводи таз назад, скользя грифом вдоль бёдер до сильного растяжения задней поверхности бедра.",
            mistakes = "Округление спины или превращение в приседание.",
            videoUrl = "https://www.youtube.com/watch?v=JCXUYuzwNrM",
            primary = listOf("hamstrings", "glutes"),
            secondary = listOf("lower_back"),
            stabilizer = listOf("forearms", "lats")
        ),
        SeedExercise(
            name = "Сгибание ног лёжа",
            equipment = "Тренажёр",
            instructions = "Прижми таз к скамье. Сгибай ноги до пикового сокращения бицепса бедра, медленно опускай.",
            mistakes = "Подъём таза и рывки.",
            videoUrl = "https://www.youtube.com/watch?v=1Tq3QdYUuHs",
            primary = listOf("hamstrings"),
            secondary = listOf("calves")
        ),
        SeedExercise(
            name = "Ягодичный мост со штангой",
            equipment = "Штанга",
            instructions = "Лопатки на скамье, валик на бёдрах. Поднимай таз до горизонтали, сильно сжимая ягодицы и не переразгибая поясницу.",
            mistakes = "Прогиб в пояснице вместо работы ягодиц.",
            videoUrl = "https://www.youtube.com/watch?v=SEdqd1n0cvg",
            primary = listOf("glutes"),
            secondary = listOf("hamstrings"),
            stabilizer = listOf("abs")
        ),
        SeedExercise(
            name = "Подъём на носки стоя",
            equipment = "Тренажёр",
            instructions = "Опускай пятки максимально вниз до растяжения икр, пауза 1 с, затем подъём на носок и пауза вверху.",
            mistakes = "Пружинящие быстрые повторения без паузы.",
            videoUrl = "https://www.youtube.com/watch?v=gwLzBJYoWlI",
            primary = listOf("calves")
        ),
        SeedExercise(
            name = "Подъём на носки сидя",
            equipment = "Тренажёр",
            instructions = "Акцент на камбаловидную мышцу. Полная амплитуда с паузами внизу и вверху.",
            mistakes = "Слишком короткая амплитуда.",
            videoUrl = "https://www.youtube.com/watch?v=JbyjNymZOt0",
            primary = listOf("calves")
        ),

        // === ABS ===
        SeedExercise(
            name = "Скручивания на верхнем блоке",
            equipment = "Блок",
            instructions = "Встань на колени, прижми канат у висков. Скручивай именно позвоночник, подтягивая грудь к тазу.",
            mistakes = "Тяга тазом назад вместо сгибания пресса.",
            videoUrl = "https://www.youtube.com/watch?v=2fbujeH3F0E",
            primary = listOf("abs")
        ),
        SeedExercise(
            name = "Подъём ног в висе",
            equipment = "Свой вес",
            instructions = "Подкручивай таз вверх в конце подъёма, чтобы нагружать именно пресс, а не сгибатели бедра.",
            mistakes = "Сильная раскачка и подъём только до 90° без подкрутки таза.",
            videoUrl = "https://www.youtube.com/watch?v=Pr1ieGZ5atk",
            primary = listOf("abs"),
            stabilizer = listOf("forearms", "lats")
        ),
        SeedExercise(
            name = "Планка",
            equipment = "Свой вес",
            instructions = "Локти под плечами, ягодицы сжаты, таз слегка подкручен. Держи корпус жёсткой прямой линией.",
            mistakes = "Провал поясницы к полу.",
            videoUrl = "https://www.youtube.com/watch?v=ASdvN_XEl_c",
            primary = listOf("abs"),
            stabilizer = listOf("front_delts", "glutes", "quads")
        )
    )

    val equipmentFilters = listOf("Все", "Штанга", "Гантели", "Тренажёр", "Блок", "Свой вес")

    data class SeedTemplate(
        val name: String,
        val description: String,
        val items: List<SeedTemplateItem>
    )

    data class SeedTemplateItem(
        val exerciseName: String,
        val sets: Int,
        val repsMin: Int,
        val repsMax: Int,
        val restSec: Int,
        val supersetGroup: Int? = null
    )

    val starterTemplates = listOf(
        SeedTemplate(
            name = "Push — Грудь / Плечи / Трицепс",
            description = "Классический жимовой день на верх тела",
            items = listOf(
                SeedTemplateItem("Жим штанги лёжа", 4, 6, 8, 120),
                SeedTemplateItem("Жим гантелей на наклонной скамье", 3, 8, 12, 90),
                SeedTemplateItem("Сведение рук в кроссовере", 3, 12, 15, 75),
                SeedTemplateItem("Махи гантелями в стороны", 4, 12, 15, 60, supersetGroup = 1),
                SeedTemplateItem("Разгибание на трицепс в блоке", 3, 10, 14, 75, supersetGroup = 1)
            )
        ),
        SeedTemplate(
            name = "Pull — Спина / Задняя дельта / Бицепс",
            description = "Тяговая тренировка на ширину и толщину спины",
            items = listOf(
                SeedTemplateItem("Подтягивания широким хватом", 4, 6, 10, 120),
                SeedTemplateItem("Тяга штанги в наклоне", 4, 8, 10, 105),
                SeedTemplateItem("Тяга горизонтального блока", 3, 10, 12, 90),
                SeedTemplateItem("Тяга к лицу (Face Pull)", 3, 12, 15, 60, supersetGroup = 1),
                SeedTemplateItem("Подъём штанги на бицепс", 3, 8, 12, 75, supersetGroup = 1)
            )
        ),
        SeedTemplate(
            name = "Legs — Ноги / Ягодицы / Пресс",
            description = "Базовая силовая тренировка низа тела",
            items = listOf(
                SeedTemplateItem("Приседания со штангой", 4, 6, 8, 150),
                SeedTemplateItem("Румынская тяга", 3, 8, 10, 120),
                SeedTemplateItem("Жим ногами в тренажёре", 3, 10, 12, 90),
                SeedTemplateItem("Сгибание ног лёжа", 3, 10, 15, 75),
                SeedTemplateItem("Подъём на носки стоя", 4, 12, 18, 60),
                SeedTemplateItem("Скручивания на верхнем блоке", 3, 12, 15, 60)
            )
        )
    )
}
