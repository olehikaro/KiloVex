package dev.oleghikaro.kilovex.data

object SeedData {
    private const val IMG_BASE = "https://raw.githubusercontent.com/yuhonas/free-exercise-db/main/exercises"

    private fun imgs(id: String): String = "$IMG_BASE/$id/0.jpg,$IMG_BASE/$id/1.jpg"

    val muscles = listOf(
        MuscleGroupEntity("chest", "Грудные", "FRONT"),
        MuscleGroupEntity("front_delts", "Передние дельты", "FRONT"),
        MuscleGroupEntity("side_delts", "Средние дельты", "FRONT"),
        MuscleGroupEntity("biceps", "Бицепс", "FRONT"),
        MuscleGroupEntity("forearms", "Предплечья", "FRONT"),
        MuscleGroupEntity("abs", "Пресс", "FRONT"),
        MuscleGroupEntity("quads", "Квадрицепсы", "FRONT"),
        MuscleGroupEntity("adductors", "Внутренняя часть бедра", "FRONT"),
        MuscleGroupEntity("neck", "Шея", "FRONT"),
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
        val stabilizer: List<String> = emptyList(),
        val resistanceProfile: String = "",
        val biomechanicsJoint: String = "",
        val biomechanicsAngles: String = ""
    )

    val exercises = listOf(
        // === CHEST (7) ===
        SeedExercise(
            name = "Жим штанги лёжа",
            equipment = "Штанга",
            instructions = "Сведи лопатки, упри стопы в пол. Опускай гриф к нижней части груди под углом локтей ~45–60°, жми вверх по лёгкой дуге к плечам.",
            mistakes = "Отрыв таза от скамьи, разведение локтей на 90°, отбив грифа от груди.",
            videoUrl = "https://www.youtube.com/watch?v=rT7DgCr-3pg",
            imageUrlsCsv = imgs("Barbell_Bench_Press_-_Medium_Grip"),
            primary = listOf("chest"),
            secondary = listOf("front_delts", "triceps"),
            stabilizer = listOf("abs", "lats"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Горизонтальное приведение плеча и разгибание локтя — максимум момента на грудные внизу у груди.",
            biomechanicsAngles = "Длинные руки увеличивают амплитуду: держи локти ~45–60°, а не 90°, чтобы беречь плечевой сустав."
        ),
        SeedExercise(
            name = "Жим гантелей на наклонной скамье",
            equipment = "Гантели",
            instructions = "Установи скамью 30°. Опускай гантели глубоко вдоль груди, растягивая верх грудных, затем выжми вверх без удара друг о друга.",
            mistakes = "Слишком крутой угол (45–60°) — нагрузка уходит в дельты; укороченная амплитуда.",
            videoUrl = "https://www.youtube.com/watch?v=8iPEnn-ltC8",
            imageUrlsCsv = imgs("Incline_Dumbbell_Press"),
            primary = listOf("chest", "front_delts"),
            secondary = listOf("triceps"),
            stabilizer = listOf("abs"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Жим по диагонали вверх: сгибание и приведение плеча акцентируют верхние пучки груди.",
            biomechanicsAngles = "Оптимальный угол скамьи 20–30°. Выше 40° нагрузку забирает передняя дельта."
        ),
        SeedExercise(
            name = "Разведение гантелей лёжа",
            equipment = "Гантели",
            instructions = "Слегка согни локти и зафиксируй угол. Плавно разводи руки в стороны до приятного растяжения груди, своди по дуге.",
            mistakes = "Слишком большой вес и превращение разводки в жим.",
            videoUrl = "https://www.youtube.com/watch?v=eozdVDA78K0",
            imageUrlsCsv = imgs("Dumbbell_Flyes"),
            primary = listOf("chest"),
            secondary = listOf("front_delts"),
            stabilizer = listOf("biceps"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Чистое приведение плеча без работы трицепса. Рычаг максимален внизу, вверху нагрузка падает почти в ноль.",
            biomechanicsAngles = "Останавливайся чуть выше вертикали — в самой верхней точке грудь отдыхает."
        ),
        SeedExercise(
            name = "Сведение рук в кроссовере",
            equipment = "Блок",
            instructions = "Выйди на шаг вперёд, корпус слегка наклони. Своди рукояти перед собой, задерживаясь на 1 секунду в пиковом сокращении.",
            mistakes = "Рывки корпусом и сведение за счёт трапеций.",
            videoUrl = "https://www.youtube.com/watch?v=Iwe6AmxVf7o",
            imageUrlsCsv = imgs("Cable_Crossover"),
            primary = listOf("chest"),
            secondary = listOf("front_delts"),
            stabilizer = listOf("abs"),
            resistanceProfile = "В сокращении",
            biomechanicsJoint = "Приведение плеча под углом троса: сохраняет тягу в центре груди даже при полностью сведённых руках.",
            biomechanicsAngles = "Тросы сверху грузят низ и середину груди; снизу вверх — верхние волокна."
        ),
        SeedExercise(
            name = "Жим в хаммере (тренажёр)",
            equipment = "Тренажёр",
            instructions = "Отрегулируй сиденье так, чтобы рукояти были на уровне середины груди. Держи плечи опущенными и жми плавно.",
            mistakes = "Подъём плеч к ушам и неполное опускание.",
            videoUrl = "https://www.youtube.com/watch?v=xUm0BiZCWlQ",
            imageUrlsCsv = imgs("Machine_Bench_Press"),
            primary = listOf("chest"),
            secondary = listOf("triceps", "front_delts"),
            resistanceProfile = "Равномерно",
            biomechanicsJoint = "Фиксированная дуга тренажёра убирает работу стабилизаторов, позволяя дойти до отказа безопасно.",
            biomechanicsAngles = "Настрой высоту сиденья так, чтобы кисти шли строго на уровне линии сосков."
        ),
        SeedExercise(
            name = "Отжимания на брусьях (грудь)",
            equipment = "Свой вес",
            instructions = "Наклони корпус вперёд на 20–30°, слегка разведи локти. Опускайся до угла ~90° в локте и мощно выжми себя вверх.",
            mistakes = "Слишком глубокое опускание с болью в плечах; вертикальный корпус.",
            videoUrl = "https://www.youtube.com/watch?v=2z8JmcrW-As",
            imageUrlsCsv = imgs("Dips_-_Chest_Version"),
            primary = listOf("chest", "triceps"),
            secondary = listOf("front_delts"),
            stabilizer = listOf("abs"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Разгибание локтя и опускание/приведение плеча. Сильный стимул на низ груди и трицепс в нижней точке.",
            biomechanicsAngles = "Наклон вперёд 25–30° переносит вес на грудь; прямой корпус смещает нагрузку в трицепс."
        ),
        SeedExercise(
            name = "Отжимания от пола",
            equipment = "Свой вес",
            instructions = "Держи тело прямой линией, напряги пресс и ягодицы. Опускай грудь почти до пола и отжимайся до полного выпрямления.",
            mistakes = "Прогиб в пояснице или подъём таза вверх.",
            videoUrl = "https://www.youtube.com/watch?v=IODxDxX7oi4",
            imageUrlsCsv = imgs("Pushups"),
            primary = listOf("chest"),
            secondary = listOf("triceps", "front_delts"),
            stabilizer = listOf("abs"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Жимовое движение со свободными лопатками — лучше включает зубчатую мышцу и стабилизацию кора.",
            biomechanicsAngles = "Чем выше стопы, тем больше вес приходится на верх груди и передние дельты."
        ),

        // === BACK (11) ===
        SeedExercise(
            name = "Подтягивания широким хватом",
            equipment = "Свой вес",
            instructions = "Начинай движение с опускания лопаток. Тяни верх груди к перекладине, сводя локти вниз к рёбрам.",
            mistakes = "Раскачка, неполное выпрямление рук внизу, задирание подбородка.",
            videoUrl = "https://www.youtube.com/watch?v=eGo4IYlbE5g",
            imageUrlsCsv = imgs("Pullups"),
            primary = listOf("lats"),
            secondary = listOf("biceps", "mid_back", "rear_delts"),
            stabilizer = listOf("abs", "forearms"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Приведение плеча во фронтальной плоскости и сгибание локтя — максимум нагрузки на широчайшие вверху и на выходе из виса.",
            biomechanicsAngles = "Ширина хвата ~1.3–1.5 ширины плеч даёт лучший рычаг; слишком широкий режет амплитуду."
        ),
        SeedExercise(
            name = "Тяга верхнего блока к груди",
            equipment = "Блок",
            instructions = "Слегка отклони корпус (10–15°), тяни рукоять к верхней части груди, концентрируясь на движении локтей вниз.",
            mistakes = "Тяга за голову, сильное отклонение назад с инерцией.",
            videoUrl = "https://www.youtube.com/watch?v=CAwf7n6Luuc",
            imageUrlsCsv = imgs("Wide-Grip_Lat_Pulldown"),
            primary = listOf("lats"),
            secondary = listOf("biceps", "mid_back"),
            stabilizer = listOf("forearms"),
            resistanceProfile = "Равномерно",
            biomechanicsJoint = "Вертикальное приведение плеча и опускание лопаток с ровным натяжением троса по всей дуге.",
            biomechanicsAngles = "Держи предплечья параллельно тросу — если локти уходят назад, часть нагрузки забирают бицепс и задняя дельта."
        ),
        SeedExercise(
            name = "Тяга прямыми руками в блоке (пуловер)",
            equipment = "Блок",
            instructions = "Наклонись на 30°, слегка согни локти. Опускай канат по дуге к бёдрам силой широчайших, не сгибая руки.",
            mistakes = "Сгибание локтей и превращение в тягу на трицепс.",
            videoUrl = "https://www.youtube.com/watch?v=wcVDItawocI",
            imageUrlsCsv = imgs("Rope_Straight-Arm_Pulldown"),
            primary = listOf("lats"),
            secondary = listOf("triceps", "abs"),
            stabilizer = listOf("rear_delts", "lower_back"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Изолированное разгибание плеча без участия бицепса — выключает слабое звено рук.",
            biomechanicsAngles = "Сделай шаг назад от блока, чтобы трос тянул руки вверх-вперёд в самой нижней точке амплитуды."
        ),
        SeedExercise(
            name = "Тяга штанги в наклоне",
            equipment = "Штанга",
            instructions = "Наклон корпуса 35–45°, спина ровная. Тяни гриф к нижней части живота, сжимая лопатки вверху.",
            mistakes = "Округление поясницы, подброс корпуса вверх.",
            videoUrl = "https://www.youtube.com/watch?v=FWJR5Ve8bnQ",
            imageUrlsCsv = imgs("Bent_Over_Barbell_Row"),
            primary = listOf("mid_back", "lats"),
            secondary = listOf("rear_delts", "biceps", "traps"),
            stabilizer = listOf("lower_back", "hamstrings", "forearms"),
            resistanceProfile = "В сокращении",
            biomechanicsJoint = "Горизонтальная тяга: разгибание плеча и сведение лопаток. Пик рычага приходится на момент, когда гриф касается живота.",
            biomechanicsAngles = "Тяга к поясу с узкими локтями акцентирует широчайшие; выше к груди — середину спины и заднюю дельту."
        ),
        SeedExercise(
            name = "Тяга гантели одной рукой",
            equipment = "Гантели",
            instructions = "Опрись коленом и ладонью о скамью. Тяни гантель по дуге к тазу, максимально растягивая широчайшую внизу.",
            mistakes = "Сильный поворот корпуса для помощи рывком.",
            videoUrl = "https://www.youtube.com/watch?v=roCP6wCXPqo",
            imageUrlsCsv = imgs("One-Arm_Dumbbell_Row"),
            primary = listOf("lats"),
            secondary = listOf("mid_back", "biceps", "rear_delts"),
            stabilizer = listOf("abs", "forearms"),
            resistanceProfile = "В сокращении",
            biomechanicsJoint = "Упор рукой разгружает поясницу, позволяя дать широчайшим и ромбовидным больше амплитуды и веса.",
            biomechanicsAngles = "Веди гантель не вертикально вверх, а по дуге к бедру — так лучше совпадает линия тяги волокон широчайшей."
        ),
        SeedExercise(
            name = "Тяга горизонтального блока",
            equipment = "Блок",
            instructions = "Сиди с ровной спиной. Веди рукоять к животу, сводя лопатки и не заваливаясь назад.",
            mistakes = "Сильное раскачивание поясницей вперёд-назад.",
            videoUrl = "https://www.youtube.com/watch?v=GZbfZ033f74",
            imageUrlsCsv = imgs("Seated_Cable_Rows"),
            primary = listOf("mid_back", "lats"),
            secondary = listOf("biceps", "rear_delts", "traps"),
            stabilizer = listOf("lower_back"),
            resistanceProfile = "Равномерно",
            biomechanicsJoint = "Разгибание плеча и ретракция лопаток с постоянным усилием блока без мёртвых зон.",
            biomechanicsAngles = "Узкая рукоять и локти вдоль корпуса — широчайшие; широкая и разведённые локти — толщина верха спины."
        ),
        SeedExercise(
            name = "Тяга к лицу (Face Pull)",
            equipment = "Блок",
            instructions = "Установи канат на уровне лица. Тяни к переносице, разводя кисти в стороны и сводя лопатки.",
            mistakes = "Большой вес и тяга поясницей вместо задней дельты.",
            videoUrl = "https://www.youtube.com/watch?v=rep-qVOkqgk",
            imageUrlsCsv = imgs("Face_Pull"),
            primary = listOf("rear_delts"),
            secondary = listOf("mid_back", "traps"),
            resistanceProfile = "В сокращении",
            biomechanicsJoint = "Горизонтальное отведение плюс наружное вращение плеча — укрепляет заднюю дельту и стабилизаторы сустава.",
            biomechanicsAngles = "Держи кисти на одной линии с локтями или чуть позади них, чтобы включилось вращение плеча наружу."
        ),
        SeedExercise(
            name = "Становая тяга",
            equipment = "Штанга",
            instructions = "Гриф над серединой стопы, спина нейтральная, грудь вперёд. Толкай пол ногами, держа штангу вплотную к голеням.",
            mistakes = "Округление поясницы, увод грифа далеко от ног.",
            videoUrl = "https://www.youtube.com/watch?v=op9kVnSso6Q",
            imageUrlsCsv = imgs("Barbell_Deadlift"),
            primary = listOf("lower_back", "glutes", "hamstrings"),
            secondary = listOf("traps", "quads", "lats"),
            stabilizer = listOf("forearms", "abs"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Мощное разгибание таза и колена с огромной статической работой разгибателей спины и трапеций.",
            biomechanicsAngles = "Людям с длинным корпусом удобнее начинать чуть выше; с длинными ногами — часто лучше подходит сумо."
        ),
        SeedExercise(
            name = "Становая тяга сумо",
            equipment = "Штанга",
            instructions = "Широкая постановка ног, носки 35–45°, колени над стопами. Корпус вертикальнее, тяни гриф строго вдоль ног.",
            mistakes = "Ранний подъём таза вверх и сведение коленей внутрь.",
            videoUrl = "https://www.youtube.com/watch?v=XsrD5y8EIKU",
            imageUrlsCsv = imgs("Sumo_Deadlift"),
            primary = listOf("glutes", "adductors", "quads"),
            secondary = listOf("hamstrings", "lower_back", "traps"),
            stabilizer = listOf("abs", "forearms"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Укорачивает плечо силы на поясницу за счёт более вертикального корпуса, перегружая ягодицы и внутреннюю часть бедра.",
            biomechanicsAngles = "Отлично подходит атлетам с короткими руками или чувствительной поясницей."
        ),
        SeedExercise(
            name = "Гиперэкстензия",
            equipment = "Тренажёр",
            instructions = "Подушки на уровне тазовых костей. Опускайся под контролем и поднимайся до прямой линии корпуса без переразгиба.",
            mistakes = "Резкий прогиб в пояснице выше горизонтали.",
            videoUrl = "https://www.youtube.com/watch?v=ph3pddpKzzw",
            imageUrlsCsv = imgs("Hyperextensions_Back_Extensions"),
            primary = listOf("lower_back", "glutes"),
            secondary = listOf("hamstrings"),
            resistanceProfile = "В сокращении",
            biomechanicsJoint = "Разгибание тазобедренного сустава и стабилизация позвоночника с максимумом рычага в верхней горизонтали.",
            biomechanicsAngles = "Округлённый верх спины смещает работу в ягодицы; ровная спина — равномерно в поясницу и заднюю поверхность бедра."
        ),
        SeedExercise(
            name = "Шраги со штангой",
            equipment = "Штанга",
            instructions = "Держи руки прямыми. Тяни плечи строго вверх к ушам, задержись на секунду и медленно опусти.",
            mistakes = "Круговые вращения плечами с тяжёлым весом.",
            videoUrl = "https://www.youtube.com/watch?v=cJRVVxmytaM",
            imageUrlsCsv = imgs("Barbell_Shrug"),
            primary = listOf("traps"),
            secondary = listOf("forearms", "neck"),
            resistanceProfile = "В сокращении",
            biomechanicsJoint = "Подъём плечевого пояса и лопатки вертикально вверх — пиковая работа верхних пучков трапеций вверху.",
            biomechanicsAngles = "Слегка наклони корпус вперёд на 5–10°, чтобы направление тяги совпало с волокнами трапеций."
        ),
        SeedExercise(
            name = "Шраги с гантелями",
            equipment = "Гантели",
            instructions = "Гантели по бокам корпуса. Поднимай плечи вверх и слегка назад, пауза 1 секунда, плавный спуск.",
            mistakes = "Сгибание локтей и быстрый пружинящий темп.",
            videoUrl = "https://www.youtube.com/watch?v=cJRVVxmytaM",
            imageUrlsCsv = imgs("Dumbbell_Shrug"),
            primary = listOf("traps"),
            secondary = listOf("forearms", "neck"),
            resistanceProfile = "В сокращении",
            biomechanicsJoint = "Свободная траектория гантелей по бокам не цепляет бёдра и позволяет лучше свести лопатки вверху.",
            biomechanicsAngles = "Задерживайся в растяжении внизу 1 секунду — это усиливает стимул без лишнего веса."
        ),

        // === SHOULDERS (7) ===
        SeedExercise(
            name = "Армейский жим стоя",
            equipment = "Штанга",
            instructions = "Напряги ягодицы и пресс. Жми штангу строго вверх с подбородка, слегка уводя голову назад и возвращая под гриф вверху.",
            mistakes = "Сильный прогиб в пояснице, разведение локтей далеко в стороны.",
            videoUrl = "https://www.youtube.com/watch?v=2yjwXTZQDDI",
            imageUrlsCsv = imgs("Standing_Military_Press"),
            primary = listOf("front_delts"),
            secondary = listOf("side_delts", "triceps", "traps"),
            stabilizer = listOf("abs", "lower_back"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Сгибание плеча и разгибание локтя по вертикальной линии: самый тяжёлый участок — от ключиц до лба.",
            biomechanicsAngles = "Выводи локти чуть вперёд от грифа, чтобы предплечья стояли вертикально."
        ),
        SeedExercise(
            name = "Жим гантелей сидя",
            equipment = "Гантели",
            instructions = "Спинка 80–85°. Опускай гантели до уровня ушей, локти слегка впереди плоскости корпуса, жми вверх.",
            mistakes = "Опускание слишком высоко (обрез амплитуды) или сильный прогиб.",
            videoUrl = "https://www.youtube.com/watch?v=qEwKCR5JCog",
            imageUrlsCsv = imgs("Dumbbell_Shoulder_Press"),
            primary = listOf("front_delts", "side_delts"),
            secondary = listOf("triceps"),
            stabilizer = listOf("abs"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Вертикальный жим с опорой спины убирает ограничение баланса и позволяет точнее нагрузить дельты.",
            biomechanicsAngles = "Жми в плоскости лопатки (~30° вперёд от линии плеч) — это безопаснее для сустава и сильнее."
        ),
        SeedExercise(
            name = "Махи гантелями в стороны",
            equipment = "Гантели",
            instructions = "Слегка наклони корпус вперёд, поднимай руки через стороны чуть впереди плоскости тела до параллели с полом.",
            mistakes = "Раскачка, подъём трапециями, задирание кистей выше локтей.",
            videoUrl = "https://www.youtube.com/watch?v=3VcKaXpzqRo",
            imageUrlsCsv = imgs("Side_Lateral_Raise"),
            primary = listOf("side_delts"),
            secondary = listOf("traps", "front_delts"),
            resistanceProfile = "В сокращении",
            biomechanicsJoint = "Отведение плеча: внизу момент почти нулевой, максимум нагрузки — в горизонтали на уровне плеч.",
            biomechanicsAngles = "Небольшой наклон вперёд (10–15°) и подъём чуть впереди корпуса попадают точно в линию средней дельты."
        ),
        SeedExercise(
            name = "Отведение руки в блоке",
            equipment = "Блок",
            instructions = "Рукоять на нижнем блоке. Отводи прямую руку в сторону по дуге — постоянное натяжение по всей амплитуде.",
            mistakes = "Поворот корпуса и инерция.",
            videoUrl = "https://www.youtube.com/watch?v=PPrzBWZDOhA",
            imageUrlsCsv = imgs("Cable_Seated_Lateral_Raise"),
            primary = listOf("side_delts"),
            secondary = listOf("traps"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "В отличие от гантелей, трос тянет руку в сторону уже в нижней точке — средняя дельта работает под растяжением.",
            biomechanicsAngles = "Установи ролик блока на уровне запястья или чуть ниже, чтобы максимум нагрузки сместился вниз."
        ),
        SeedExercise(
            name = "Разведение на заднюю дельту в тренажёре",
            equipment = "Тренажёр",
            instructions = "Прижми грудь к подушке. Разводи руки в стороны, ведя движение задними дельтами без сведения лопаток в самом начале.",
            mistakes = "Слишком большой вес и рывок спиной.",
            videoUrl = "https://www.youtube.com/watch?v=5YK4bgzXDp0",
            imageUrlsCsv = imgs("Reverse_Machine_Flyes"),
            primary = listOf("rear_delts"),
            secondary = listOf("mid_back", "traps"),
            resistanceProfile = "В сокращении",
            biomechanicsJoint = "Горизонтальное отведение плеча с опорой на грудь полностью выключает помощь поясницы.",
            biomechanicsAngles = "Тяни кисти не к спине, а максимально далеко в стороны — так меньше включаются трапеции."
        ),
        SeedExercise(
            name = "Махи гантелями в наклоне сидя",
            equipment = "Гантели",
            instructions = "Сидя на краю скамьи, положи живот на бёдра. Разводи гантели в стороны, удерживая локти слегка согнутыми.",
            mistakes = "Подъём корпуса вверх и рывки шеей.",
            videoUrl = "https://www.youtube.com/watch?v=EA7u4Q_8HQ0",
            imageUrlsCsv = imgs("Seated_Bent-Over_Rear_Delt_Raise"),
            primary = listOf("rear_delts"),
            secondary = listOf("mid_back", "traps"),
            resistanceProfile = "В сокращении",
            biomechanicsJoint = "Горизонтальное отведение плеча против гравитации: пик нагрузки приходится на верхнюю точку разведения.",
            biomechanicsAngles = "Разворачивай ладони слегка вниз и веди локти чуть к тазу, чтобы изолировать задний пучок дельт."
        ),
        SeedExercise(
            name = "Разведение на заднюю дельту в блоке",
            equipment = "Блок",
            instructions = "Перекрести тросы без рукоятей. Разводи руки назад и чуть вниз по диагонали, держа лопатки стабильными.",
            mistakes = "Переразгиб поясницы и слишком большой шаг назад.",
            videoUrl = "https://www.youtube.com/watch?v=JENKMsTaIsY",
            imageUrlsCsv = imgs("Cable_Rear_Delt_Fly"),
            primary = listOf("rear_delts"),
            secondary = listOf("mid_back", "traps"),
            resistanceProfile = "Равномерно",
            biomechanicsJoint = "Линия троса идёт под углом, совпадающим с волокнами задней дельты от растяжения до полного сокращения.",
            biomechanicsAngles = "Не сжимай лопатки в начале движения — дай задней дельте сделать первые две трети дуги."
        ),

        // === ARMS (10) ===
        SeedExercise(
            name = "Подъём штанги на бицепс",
            equipment = "Штанга",
            instructions = "Прижми локти к корпусу. Сгибай руки плавно, не забрасывая плечи вперёд, медленно опускай гриф.",
            mistakes = "Читинг спиной и рывок тазом.",
            videoUrl = "https://www.youtube.com/watch?v=kwG2ipFRgfo",
            imageUrlsCsv = imgs("Barbell_Curl"),
            primary = listOf("biceps"),
            secondary = listOf("forearms"),
            stabilizer = listOf("abs"),
            resistanceProfile = "В середине",
            biomechanicsJoint = "Сгибание локтя с разворотом кисти ладонями вверх. Пик рычага — когда предплечье параллельно полу (90°).",
            biomechanicsAngles = "Если кисти тянет при прямом грифе — бери изогнутый, он снижает нагрузку на запястья."
        ),
        SeedExercise(
            name = "Молотки с гантелями",
            equipment = "Гантели",
            instructions = "Нейтральный хват (ладони друг к другу). Сгибай руки к плечам, держа локти неподвижными.",
            mistakes = "Разворот локтей наружу и раскачка.",
            videoUrl = "https://www.youtube.com/watch?v=zC3nLlEvin4",
            imageUrlsCsv = imgs("Hammer_Curls"),
            primary = listOf("biceps", "forearms"),
            resistanceProfile = "В середине",
            biomechanicsJoint = "Нейтральный хват даёт мощный рычаг плечелучевой мышце предплечья и нижнему бицепсу (брахиалису).",
            biomechanicsAngles = "Максимум усилия приходится на середину амплитуды при угле ~90° в локте."
        ),
        SeedExercise(
            name = "Подъём гантелей на наклонной скамье",
            equipment = "Гантели",
            instructions = "Скамья 45–60°, плечи отведены назад. Отличное растяжение длинной головки бицепса.",
            mistakes = "Выдвижение локтей вперёд во время подъёма.",
            videoUrl = "https://www.youtube.com/watch?v=soxrZlIl35U",
            imageUrlsCsv = imgs("Incline_Dumbbell_Curl"),
            primary = listOf("biceps"),
            secondary = listOf("forearms"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Плечо отведено за линию корпуса — длинная головка бицепса растягивается через два сустава сразу.",
            biomechanicsAngles = "Держи плечи прижатыми к спинке и не выводи локти вперёд, иначе потеряешь акцент на растяжение."
        ),
        SeedExercise(
            name = "Подъём на скамье Скотта",
            equipment = "Штанга",
            instructions = "Прижми подмышки к краю парты. Плавно опускай гриф почти до конца и сгибай руки без отрыва локтей.",
            mistakes = "Отрыв локтей и резкий бросок веса в нижнюю точку.",
            videoUrl = "https://www.youtube.com/watch?v=fIWP-FRFNU0",
            imageUrlsCsv = imgs("Preacher_Curl"),
            primary = listOf("biceps"),
            secondary = listOf("forearms"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Фиксированная опора плеч выключает читинг и смещает максимум крутящего момента в нижнюю треть подъёма.",
            biomechanicsAngles = "Контролируй последние 20° спуска — в этой точке бицепс получает сильный стимул, но спешка опасна для локтей."
        ),
        SeedExercise(
            name = "Обратный подъём штанги на бицепс",
            equipment = "Штанга",
            instructions = "Возьми гриф хватом сверху. Держи локти у корпуса и поднимай вес, сохраняя кисти ровными.",
            mistakes = "Залом кистей вниз и раскачка корпусом.",
            videoUrl = "https://www.youtube.com/watch?v=nRiJVZDpdL0",
            imageUrlsCsv = imgs("Reverse_Barbell_Curl"),
            primary = listOf("forearms", "biceps"),
            resistanceProfile = "В середине",
            biomechanicsJoint = "Хват сверху переводит часть тяги с бицепса на верх предплечья и разгибатели запястья.",
            biomechanicsAngles = "Бери вес на 25–35% легче обычного подъёма — кисть должна оставаться прямой линией с предплечьем."
        ),
        SeedExercise(
            name = "Жим штанги узким хватом",
            equipment = "Штанга",
            instructions = "Хват на ширине плеч (не вплотную!). Опускай гриф к низу груди, локти вдоль тела, жми мощно вверх.",
            mistakes = "Слишком узкий хват (10–15 см) — ломает запястья и не добавляет работы трицепсу.",
            videoUrl = "https://www.youtube.com/watch?v=nEF0bv2FW94",
            imageUrlsCsv = imgs("Close-Grip_Barbell_Bench_Press"),
            primary = listOf("triceps"),
            secondary = listOf("chest", "front_delts"),
            stabilizer = listOf("abs"),
            resistanceProfile = "В середине",
            biomechanicsJoint = "Комбинирует глубокое сгибание локтя и жим плечом — позволяет перегрузить трицепс большим весом.",
            biomechanicsAngles = "Оптимальная ширина хвата — по линии плечевых суставов, чтобы кисти не заваливались внутрь."
        ),
        SeedExercise(
            name = "Разгибание на трицепс в блоке",
            equipment = "Блок",
            instructions = "Прижми локти к рёбрам. Разгибай руки до конца вниз, слегка разводя концы каната в стороны.",
            mistakes = "Гуляющие локти вперёд-назад, навал весом тела.",
            videoUrl = "https://www.youtube.com/watch?v=vB5OHsJ3EME",
            imageUrlsCsv = imgs("Triceps_Pushdown_-_Rope_Attachment"),
            primary = listOf("triceps"),
            resistanceProfile = "В сокращении",
            biomechanicsJoint = "Изолированное разгибание локтя при плече вдоль тела — лучше всего дорабатывает внешнюю и среднюю головки.",
            biomechanicsAngles = "Слегка отведи плечи назад на 5° и не позволяй им уходить вверх при опускании."
        ),
        SeedExercise(
            name = "Французский жим лёжа (EZ-гриф)",
            equipment = "Штанга",
            instructions = "Слегка отведи плечи назад. Опускай гриф за голову, сгибая только локти, и выжми обратно.",
            mistakes = "Широкое разведение локтей в стороны.",
            videoUrl = "https://www.youtube.com/watch?v=d_KZxkY_0cM",
            imageUrlsCsv = imgs("EZ-Bar_Skullcrusher"),
            primary = listOf("triceps"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Отведение плеча назад растягивает длинную головку трицепса и держит натяжение даже в верхней точке.",
            biomechanicsAngles = "Опускание за макушку (а не на лоб) мягче для локтей и даёт больше растяжения."
        ),
        SeedExercise(
            name = "Разгибание из-за головы с канатом",
            equipment = "Блок",
            instructions = "Развернись спиной к блоку, корпус чуть вперёд. Мощное растяжение длинной головки трицепса.",
            mistakes = "Сильный прогиб в пояснице.",
            videoUrl = "https://www.youtube.com/watch?v=YbX7Wd8jQ-Q",
            imageUrlsCsv = imgs("Cable_Rope_Overhead_Triceps_Extension"),
            primary = listOf("triceps"),
            stabilizer = listOf("abs"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Подъём плеч над головой максимально растягивает длинную головку трицепса — это одно из лучших движений для её роста.",
            biomechanicsAngles = "Выбирай высоту ролика на уровне пояса, чтобы не терять натяжение троса в конце разгибания."
        ),
        SeedExercise(
            name = "Сгибание запястий со штангой",
            equipment = "Штанга",
            instructions = "Положи предплечья на бёдра или скамью ладонями вверх. Контролируемо опускай и сгибай кисти.",
            mistakes = "Отрыв предплечий от опоры.",
            videoUrl = "https://www.youtube.com/watch?v=7ac_qmBjkFI",
            imageUrlsCsv = imgs("Seated_Palm-Up_Barbell_Wrist_Curl"),
            primary = listOf("forearms"),
            resistanceProfile = "В середине",
            biomechanicsJoint = "Изолированное сгибание лучезапястного сустава с прокатом грифа к пальцам для полной амплитуды.",
            biomechanicsAngles = "Работает на силу хвата и объём внутренней стороны предплечья."
        ),

        // === LEGS & GLUTES (14) ===
        SeedExercise(
            name = "Приседания со штангой",
            equipment = "Штанга",
            instructions = "Стопы чуть шире плеч, носки 15–30°. Садись контролируемо до параллели или ниже, держа колени по линии носков.",
            mistakes = "Завал коленей внутрь, отрыв пяток, «клевок» тазом с потерей спины.",
            videoUrl = "https://www.youtube.com/watch?v=ultWZbUMPL8",
            imageUrlsCsv = imgs("Barbell_Squat"),
            primary = listOf("quads", "glutes"),
            secondary = listOf("hamstrings", "lower_back", "adductors"),
            stabilizer = listOf("abs", "calves"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Одновременное разгибание колена и таза — нагрузка максимальна в нижней точке при максимальном растяжении квадрицепсов и ягодиц.",
            biomechanicsAngles = "Длинное бедро вынуждает сильнее наклонять корпус вперёд — подкладка под пятки или штангетки делают присед глубже и ровнее."
        ),
        SeedExercise(
            name = "Гоблет-приседания с гантелью",
            equipment = "Гантели",
            instructions = "Держи гантель вертикально у груди, локти внутри колен. Садись глубоко с прямой спиной.",
            mistakes = "Завал груди вперёд и отрыв пяток.",
            videoUrl = "https://www.youtube.com/watch?v=MeIiIdhvXT4",
            imageUrlsCsv = imgs("Goblet_Squat"),
            primary = listOf("quads", "glutes"),
            secondary = listOf("adductors", "abs"),
            stabilizer = listOf("lower_back", "calves"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Вес перед грудью выступает противовесом, позволяя держать корпус почти вертикально и глубже нагружать квадрицепсы.",
            biomechanicsAngles = "Отлично учит правильному положению спины и глубине приседа даже при длинных ногах."
        ),
        SeedExercise(
            name = "Жим ногами в тренажёре",
            equipment = "Тренажёр",
            instructions = "Поясница плотно прижата к спинке. Опускай платформу глубоко, не отрывая таз, и жми без щелчка в коленях.",
            mistakes = "Полная блокировка коленей вверху, отрыв крестца.",
            videoUrl = "https://www.youtube.com/watch?v=IZxyjW7MPJQ",
            imageUrlsCsv = imgs("Leg_Press"),
            primary = listOf("quads"),
            secondary = listOf("glutes", "hamstrings", "adductors"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Полностью убирает осевую нагрузку на позвоночник и баланс, позволяя пробить квадрицепсы тяжёлым весом до отказа.",
            biomechanicsAngles = "Стопы ниже на платформе — больше сгибания колена и квадрицепса; выше и шире — больше ягодиц и внутренней части бедра."
        ),
        SeedExercise(
            name = "Разгибание ног в тренажёре",
            equipment = "Тренажёр",
            instructions = "Отрегулируй валик над голеностопом. Выпрямляй ноги плавно с паузой 1 с вверху.",
            mistakes = "Бросание веса вниз рывком.",
            videoUrl = "https://www.youtube.com/watch?v=YyvSfVjQeL0",
            imageUrlsCsv = imgs("Leg_Extensions"),
            primary = listOf("quads"),
            resistanceProfile = "В сокращении",
            biomechanicsJoint = "Единственная изоляция, полноценно нагружающая прямую мышцу бедра (центр квадрицепса), которая слабо включается в приседе.",
            biomechanicsAngles = "Отклони спинку чуть назад — лёгкое растяжение верха бедра усиливает рост центральной части квадрицепса."
        ),
        SeedExercise(
            name = "Болгарские выпады с гантелями",
            equipment = "Гантели",
            instructions = "Заднюю ногу на скамью. Опускайся вниз, сохраняя колено передней ноги стабильным, толкайся пяткой.",
            mistakes = "Слишком короткий шаг и завал колена внутрь.",
            videoUrl = "https://www.youtube.com/watch?v=2C-uNgKwPLE",
            imageUrlsCsv = imgs("Split_Squat_with_Dumbbells"),
            primary = listOf("quads", "glutes"),
            secondary = listOf("hamstrings", "adductors"),
            stabilizer = listOf("abs", "calves"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Работа на одной ноге устраняет асимметрию и даёт сильное растяжение ягодицы без огромного веса на спине.",
            biomechanicsAngles = "Шаг короче и корпус прямо — больше квадрицепса; шаг длиннее и наклон вперёд — больше ягодиц."
        ),
        SeedExercise(
            name = "Выпады со штангой в ходьбе",
            equipment = "Штанга",
            instructions = "Делай ровный шаг вперёд, плавно касайся пола задним коленом и мощно вставай через переднюю стопу.",
            mistakes = "Завал колена внутрь и удар задним коленом об пол.",
            videoUrl = "https://www.youtube.com/watch?v=D7KaRcUTQeE",
            imageUrlsCsv = imgs("Barbell_Walking_Lunge"),
            primary = listOf("quads", "glutes"),
            secondary = listOf("hamstrings", "adductors"),
            stabilizer = listOf("abs", "calves", "lower_back"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Динамическое сгибание/разгибание колена и таза с высокой работой стабилизаторов бока ягодиц.",
            biomechanicsAngles = "Ставь стопы на ширине таза, а не «по ниточке», чтобы не терять равновесие."
        ),
        SeedExercise(
            name = "Сведение ног в тренажёре",
            equipment = "Тренажёр",
            instructions = "Выбери комфортную широкую амплитуду. Плавно своди колени, делай паузу 1 с и медленно возвращай в растяжение.",
            mistakes = "Отбив пластин и рывки корпусом.",
            videoUrl = "https://www.youtube.com/watch?v=G_8LItOiZ0Q",
            imageUrlsCsv = imgs("Thigh_Adductor"),
            primary = listOf("adductors"),
            secondary = listOf("glutes"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Изолированное приведение бедра — напрямую укрепляет внутреннюю часть бедра, которая стабилизирует тяжёлый присед.",
            biomechanicsAngles = "Контролируй первую половину спуска из широкого угла — именно там приводящие получают главный стимул."
        ),
        SeedExercise(
            name = "Отведение ног в тренажёре",
            equipment = "Тренажёр",
            instructions = "Сиди ровно или слегка наклонись вперёд. Разводи колени в стороны без рывков с задержкой на 1 секунду.",
            mistakes = "Помощь поясницей и резкий возврат.",
            videoUrl = "https://www.youtube.com/watch?v=G_8LItOiZ0Q",
            imageUrlsCsv = imgs("Thigh_Abductor"),
            primary = listOf("glutes"),
            resistanceProfile = "В сокращении",
            biomechanicsJoint = "Отведение и вращение бедра наружу — прицельно нагружает верх и бок ягодиц, удерживающий колено от завала.",
            biomechanicsAngles = "Лёгкий наклон корпуса вперёд (20–30°) лучше попадает в боковую часть ягодиц."
        ),
        SeedExercise(
            name = "Румынская тяга",
            equipment = "Штанга",
            instructions = "Чуть согни колени и зафиксируй. Отводи таз назад, скользя грифом вдоль бёдер до сильного растяжения задней поверхности бедра.",
            mistakes = "Округление спины или превращение в приседание.",
            videoUrl = "https://www.youtube.com/watch?v=JCXUYuzwNrM",
            imageUrlsCsv = imgs("Romanian_Deadlift"),
            primary = listOf("hamstrings", "glutes"),
            secondary = listOf("lower_back", "adductors"),
            stabilizer = listOf("forearms", "lats"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Чистое шарнирное сгибание таза с почти прямым коленом — рекордная нагрузка на заднюю поверхность бедра в растяжении.",
            biomechanicsAngles = "Опускай гриф ровно до той точки, пока таз продолжает двигаться назад — ниже уже включается поясница."
        ),
        SeedExercise(
            name = "Сгибание ног лёжа",
            equipment = "Тренажёр",
            instructions = "Прижми таз к скамье. Сгибай ноги до пикового сокращения бицепса бедра, медленно опускай.",
            mistakes = "Подъём таза и рывки.",
            videoUrl = "https://www.youtube.com/watch?v=1Tq3QdYUuHs",
            imageUrlsCsv = imgs("Lying_Leg_Curls"),
            primary = listOf("hamstrings"),
            secondary = listOf("calves"),
            resistanceProfile = "В сокращении",
            biomechanicsJoint = "Изолированное сгибание колена при разогнутом тазе — включает в том числе короткую головку бицепса бедра.",
            biomechanicsAngles = "Не отрывай таз от подушки: подъём бёдер сокращает реальную амплитуду работы задней поверхности."
        ),
        SeedExercise(
            name = "Сгибание ног сидя",
            equipment = "Тренажёр",
            instructions = "Плотно зафиксируй валик на бёдрах. Сгибай ноги под себя до конца и медленно разгибай с паузой в растяжении.",
            mistakes = "Слабая фиксация бёдер и рывки спиной.",
            videoUrl = "https://www.youtube.com/watch?v=Orxowest56U",
            imageUrlsCsv = imgs("Seated_Leg_Curl"),
            primary = listOf("hamstrings"),
            secondary = listOf("calves"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Согнутый в тренажёре таз заранее растягивает бицепс бедра — исследования показывают заметно лучший рост мышц, чем лёжа.",
            biomechanicsAngles = "Лёгкий наклон корпуса вперёд ещё немного усиливает растяжение в стартовой точке."
        ),
        SeedExercise(
            name = "Ягодичный мост со штангой",
            equipment = "Штанга",
            instructions = "Лопатки на скамье, валик на бёдрах. Поднимай таз до горизонтали, сильно сжимая ягодицы и не переразгибая поясницу.",
            mistakes = "Прогиб в пояснице вместо работы ягодиц.",
            videoUrl = "https://www.youtube.com/watch?v=SEdqd1n0cvg",
            imageUrlsCsv = imgs("Barbell_Hip_Thrust"),
            primary = listOf("glutes"),
            secondary = listOf("hamstrings"),
            stabilizer = listOf("abs"),
            resistanceProfile = "В сокращении",
            biomechanicsJoint = "Максимум крутящего момента на ягодицы в верхней точке при полном разгибании таза, когда присед уже становится лёгким.",
            biomechanicsAngles = "Вверху голень должна стоять строго вертикально: ближе к себе — больше квадрицепса, дальше — задней поверхности."
        ),
        SeedExercise(
            name = "Подъём на носки стоя",
            equipment = "Тренажёр",
            instructions = "Опускай пятки максимально вниз до растяжения икр, пауза 1 с, затем подъём на носок и пауза вверху.",
            mistakes = "Пружинящие быстрые повторения без паузы.",
            videoUrl = "https://www.youtube.com/watch?v=gwLzBJYoWlI",
            imageUrlsCsv = imgs("Standing_Calf_Raises"),
            primary = listOf("calves"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Прямое колено максимально натягивает икроножную мышцу. Пауза внизу гасит упругость ахиллова сухожилия.",
            biomechanicsAngles = "Быстрые «попрыгунчики» тренируют сухожилие, а пауза 1–2 с внизу реально растит мышцу."
        ),
        SeedExercise(
            name = "Подъём на носки сидя",
            equipment = "Тренажёр",
            instructions = "Акцент на камбаловидную мышцу. Полная амплитуда с паузами внизу и вверху.",
            mistakes = "Слишком короткая амплитуда.",
            videoUrl = "https://www.youtube.com/watch?v=JbyjNymZOt0",
            imageUrlsCsv = imgs("Seated_Calf_Raise"),
            primary = listOf("calves"),
            resistanceProfile = "В растяжении",
            biomechanicsJoint = "Согнутое колено выключает верхнюю часть икры и отдаёт всю нагрузку нижней глубокой (камбаловидной) мышце.",
            biomechanicsAngles = "Именно эта мышца даёт толщину нижней части голени."
        ),

        // === ABS & NECK (5) ===
        SeedExercise(
            name = "Скручивания на верхнем блоке",
            equipment = "Блок",
            instructions = "Встань на колени, прижми канат у висков. Скручивай именно позвоночник, подтягивая грудь к тазу.",
            mistakes = "Тяга тазом назад вместо сгибания пресса.",
            videoUrl = "https://www.youtube.com/watch?v=2fbujeH3F0E",
            imageUrlsCsv = imgs("Cable_Crunch"),
            primary = listOf("abs"),
            resistanceProfile = "Равномерно",
            biomechanicsJoint = "Сгибание грудного и поясничного отделов позвоночника с точным прогрессивным весом.",
            biomechanicsAngles = "Зафиксируй угол в коленях и тазу: если садишься на пятки, работу забирают вес тела и спина."
        ),
        SeedExercise(
            name = "Подъём ног в висе",
            equipment = "Свой вес",
            instructions = "Подкручивай таз вверх в конце подъёма, чтобы нагружать именно пресс, а не сгибатели бедра.",
            mistakes = "Сильная раскачка и подъём только до 90° без подкрутки таза.",
            videoUrl = "https://www.youtube.com/watch?v=Pr1ieGZ5atk",
            imageUrlsCsv = imgs("Hanging_Leg_Raise"),
            primary = listOf("abs"),
            stabilizer = listOf("forearms", "lats"),
            resistanceProfile = "В сокращении",
            biomechanicsJoint = "Скручивание таза вверх к рёбрам — именно вторая половина движения активно включает прямую мышцу живота.",
            biomechanicsAngles = "Подъём ног только до 90° в основном нагружает сгибатели бедра."
        ),
        SeedExercise(
            name = "Планка",
            equipment = "Свой вес",
            instructions = "Локти под плечами, ягодицы сжаты, таз слегка подкручен. Держи корпус жёсткой прямой линией.",
            mistakes = "Провал поясницы к полу.",
            videoUrl = "https://www.youtube.com/watch?v=ASdvN_XEl_c",
            imageUrlsCsv = imgs("Plank"),
            primary = listOf("abs"),
            stabilizer = listOf("front_delts", "glutes", "quads"),
            resistanceProfile = "Равномерно",
            biomechanicsJoint = "Анти-разгибание: пресс держит позвоночник и таз от провисания под гравитацией.",
            biomechanicsAngles = "Слегка подкрути таз и сожми ягодицы — так нагрузка вырастет вдвое без лишнего времени."
        ),
        SeedExercise(
            name = "Русские скручивания",
            equipment = "Свой вес",
            instructions = "Отклони корпус назад с ровной спиной. Вращай грудную клетку из стороны в сторону, не болтая одними руками.",
            mistakes = "Круглая спина и повороты только кистями.",
            videoUrl = "https://www.youtube.com/watch?v=wkD8rjkodUI",
            imageUrlsCsv = imgs("Russian_Twist"),
            primary = listOf("abs"),
            stabilizer = listOf("lower_back"),
            resistanceProfile = "Равномерно",
            biomechanicsJoint = "Ротация грудного отдела при удержании корпуса — прорабатывает косые мышцы живота и стабильность кора.",
            biomechanicsAngles = "Веди плечи вместе с весом, взгляд следует за кистями."
        ),
        SeedExercise(
            name = "Изометрика шеи (рукой)",
            equipment = "Свой вес",
            instructions = "Поставь ладонь на лоб, затылок или висок. Мягко дави головой 6–10 секунд, удерживая шею неподвижной и ровной.",
            mistakes = "Резкие рывки и чрезмерное давление через боль.",
            videoUrl = "https://www.youtube.com/watch?v=q5B5tE6z9R8",
            imageUrlsCsv = imgs("Isometric_Neck_Exercise_-_Front_And_Back"),
            primary = listOf("neck"),
            stabilizer = listOf("traps"),
            resistanceProfile = "Равномерно",
            biomechanicsJoint = "Безопасное статическое напряжение мышц шеи без риска смещения позвонков.",
            biomechanicsAngles = "Делай равномерно с 4 сторон: спереди, сзади, слева и справа по 2–3 спокойных подхода."
        )
    )

    val equipmentFilters = listOf("Все", "Штанга", "Гантели", "Тренажёр", "Блок", "Свой вес", "Гиря", "Резинка")

    // Exact names of previously pre-seeded templates so existing installs can clean them up once.
    val legacyStarterTemplateNames = listOf(
        "Push — Грудь / Плечи / Трицепс",
        "Pull — Спина / Задняя дельта / Бицепс",
        "Legs — Ноги / Ягодицы / Пресс"
    )

    data class BiomechanicsCard(
        val title: String,
        val subtitle: String,
        val body: String,
        val example: String
    )

    val biomechanicsGuideCards = listOf(
        BiomechanicsCard(
            title = "Плечо силы и момент",
            subtitle = "Почему в одной точке тяжело, а в другой легко",
            body = "Чем дальше вес по горизонтали от работающего сустава, тем тяжелее мышце. Это и есть плечо силы. Даже 10 кг на вытянутой руке ощущаются тяжелее, чем 30 кг прямо над суставом.",
            example = "Пример: в махах гантелями в стороны внизу нагрузки почти нет (рука вертикально), а на уровне плеч рычаг максимальный."
        ),
        BiomechanicsCard(
            title = "Профиль сопротивления",
            subtitle = "Где именно пиковая нагрузка за повторение",
            body = "У каждого упражнения свой пик: «В растяжении» (груз давит, когда мышца длинная), «В середине» (ровно на угле 90°), «В сокращении» (максимум в конце) или «Равномерно» (чаще в блоках и тренажёрах).",
            example = "Пример: ягодичный мост грузит в сокращении, а румынская тяга — в растяжении. Вместе они дают полную проработку."
        ),
        BiomechanicsCard(
            title = "Рост мышц в растяжении",
            subtitle = "Почему нижняя часть амплитуды важнее дожима",
            body = "Контролируемое растяжение под весом запускает самый сильный стимул к росту. Урезая нижнюю половину движения ради большого веса на штанге, ты теряешь главную часть результата.",
            example = "Пример: сгибание ног сидя, жим гантелей на наклонной 30° и подъём на носки с паузой внизу дают заметно лучший эффект."
        ),
        BiomechanicsCard(
            title = "Углы и линия тяги",
            subtitle = "Как направить работу именно в целевую мышцу",
            body = "Мышца тянет только по линии своих волокон. Если предплечье или направление троса совпадает с волокнами, нагрузка идёт в цель. Если угол сбит — вес воруют соседи и суставы.",
            example = "Пример: тяга гантели одной рукой по дуге к тазу включает широчайшие, а прямой рывок вверх уводит работу в бицепс и плечо."
        ),
        BiomechanicsCard(
            title = "Антропометрия и своя техника",
            subtitle = "Почему техника друга тебе не обязана подходить",
            body = "Длина бедра, корпуса и рук у всех разная. Идеальной картинки «как на постере» не существует: правильно — это когда работа идёт в нужную мышцу, спина нейтральная, а суставы не болят.",
            example = "Пример: при длинном бедре в приседе корпус наклоняется сильнее — это норма, а штангетки или подкладка под пятки выравнивают баланс."
        )
    )
}
