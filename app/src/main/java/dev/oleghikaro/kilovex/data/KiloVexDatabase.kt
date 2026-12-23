package dev.oleghikaro.kilovex.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.oleghikaro.kilovex.domain.ExerciseMatcher

@Database(
    entities = [
        MuscleGroupEntity::class,
        ExerciseEntity::class,
        ExerciseMuscleCrossRef::class,
        WorkoutTemplateEntity::class,
        TemplateExerciseEntity::class,
        WorkoutSessionEntity::class,
        WorkoutSetEntity::class,
        BodyMetricEntity::class,
        ChatMessageEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class KiloVexDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun templateDao(): TemplateDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun bodyMetricDao(): BodyMetricDao
    abstract fun chatDao(): ChatDao

    suspend fun ensureSeeded(context: Context? = null) {
        val exDao = exerciseDao()
        val seeds = loadCatalogSeeds(context) ?: SeedData.exercises
        withTransaction {
            // Idempotently ensure all muscle groups (including newly added adductors & neck) exist
            val existingMuscleIds = exDao.getAllMuscles().map { it.id }.toSet()
            val missingMuscles = SeedData.muscles.filter { it.id !in existingMuscleIds }
            if (missingMuscles.isNotEmpty()) {
                exDao.insertMuscles(missingMuscles)
            }

            // Load existing exercise names once for ultra-fast seeding of 210+ exercises (<150ms)
            val existingByName = exDao.getAllExercises().associateBy { it.name.trim().lowercase() }
            for (seed in seeds) {
                val existing = existingByName[seed.name.trim().lowercase()]
                if (existing == null) {
                    val exId = exDao.insertExercise(
                        ExerciseEntity(
                            name = seed.name,
                            equipment = seed.equipment,
                            instructions = seed.instructions,
                            mistakes = seed.mistakes,
                            imageUrlsCsv = seed.imageUrlsCsv,
                            videoUrl = seed.videoUrl,
                            resistanceProfile = seed.resistanceProfile,
                            biomechanicsJoint = seed.biomechanicsJoint,
                            biomechanicsAngles = seed.biomechanicsAngles
                        )
                    )
                    val refs = buildList {
                        seed.primary.forEach { add(ExerciseMuscleCrossRef(exId, it, "PRIMARY", 1.0f)) }
                        seed.secondary.forEach { add(ExerciseMuscleCrossRef(exId, it, "SECONDARY", 0.5f)) }
                        seed.stabilizer.forEach { add(ExerciseMuscleCrossRef(exId, it, "STABILIZER", 0.25f)) }
                    }
                    exDao.insertMuscleLinks(refs)
                } else if (existing.imageUrlsCsv.isBlank() || existing.resistanceProfile.isBlank() ||
                    existing.biomechanicsJoint.isBlank() || existing.biomechanicsAngles.isBlank()
                ) {
                    exDao.backfillExerciseMetaByName(
                        name = existing.name,
                        imageUrlsCsv = seed.imageUrlsCsv,
                        resistanceProfile = seed.resistanceProfile,
                        biomechanicsJoint = seed.biomechanicsJoint,
                        biomechanicsAngles = seed.biomechanicsAngles
                    )
                }
            }

            // Auto-heal any custom/AI exercises missing muscle links so the 3D map NEVER shows 0/18
            val allLinks = exDao.getAllMuscleLinks()
            val linksByExId = allLinks.groupBy { it.exerciseId }
            val allExercises = exDao.getAllExercises()
            val catalogWithLinks = allExercises.filter { !it.isCustom && it.id in linksByExId }
            for (ex in allExercises) {
                if (ex.id !in linksByExId) {
                    val matched = ExerciseMatcher.findBestMatch(ex.name, catalogWithLinks)
                    val matchedLinks = matched?.let { linksByExId[it.id] }
                    if (!matchedLinks.isNullOrEmpty()) {
                        exDao.insertMuscleLinks(matchedLinks.map { it.copy(exerciseId = ex.id) })
                        if (ex.imageUrlsCsv.isBlank() || ex.resistanceProfile.isBlank()) {
                            exDao.backfillExerciseMetaByName(
                                name = ex.name,
                                imageUrlsCsv = matched.imageUrlsCsv,
                                resistanceProfile = matched.resistanceProfile,
                                biomechanicsJoint = matched.biomechanicsJoint,
                                biomechanicsAngles = matched.biomechanicsAngles
                            )
                        }
                    } else {
                        exDao.insertMuscleLinks(ExerciseMatcher.inferMuscleRefs(ex.id, ex.name))
                    }
                }
            }
        }
    }

    private fun loadCatalogSeeds(context: Context?): List<SeedData.SeedExercise>? {
        val ctx = context ?: return null
        return runCatching {
            val raw = ctx.assets.open("exercises_catalog_ru.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
            val arr = org.json.JSONArray(raw)
            val validMuscles = SeedData.muscles.map { it.id }.toSet()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    fun strList(key: String): List<String> {
                        val ja = o.optJSONArray(key) ?: return emptyList()
                        return buildList {
                            for (j in 0 until ja.length()) {
                                val id = ja.optString(j)
                                if (id in validMuscles) add(id)
                            }
                        }
                    }
                    add(
                        SeedData.SeedExercise(
                            name = o.getString("name"),
                            equipment = o.optString("equipment", "Штанга"),
                            instructions = o.optString("instructions", ""),
                            mistakes = o.optString("mistakes", ""),
                            videoUrl = o.optString("videoUrl", ""),
                            imageUrlsCsv = o.optString("imageUrlsCsv", ""),
                            primary = strList("primary"),
                            secondary = strList("secondary"),
                            stabilizer = strList("stabilizer"),
                            resistanceProfile = o.optString("resistanceProfile", ""),
                            biomechanicsJoint = o.optString("biomechanicsJoint", ""),
                            biomechanicsAngles = o.optString("biomechanicsAngles", "")
                        )
                    )
                }
            }
        }.getOrNull()
    }

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE exercises ADD COLUMN resistanceProfile TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE exercises ADD COLUMN biomechanicsJoint TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE exercises ADD COLUMN biomechanicsAngles TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE workout_templates ADD COLUMN programName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE workout_templates ADD COLUMN dayOrder INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE template_exercises ADD COLUMN targetWeightKg REAL NOT NULL DEFAULT 0.0")
            }
        }

        @Volatile
        private var instance: KiloVexDatabase? = null

        fun getInstance(context: Context): KiloVexDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    KiloVexDatabase::class.java,
                    "kilovex.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
