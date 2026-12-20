package dev.oleghikaro.kilovex.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase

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
    version = 3,
    exportSchema = false
)
abstract class KiloVexDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun templateDao(): TemplateDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun bodyMetricDao(): BodyMetricDao
    abstract fun chatDao(): ChatDao

    suspend fun ensureSeeded() {
        val exDao = exerciseDao()
        withTransaction {
            // Idempotently ensure all muscle groups (including newly added adductors & neck) exist
            val existingMuscleIds = exDao.getAllMuscles().map { it.id }.toSet()
            val missingMuscles = SeedData.muscles.filter { it.id !in existingMuscleIds }
            if (missingMuscles.isNotEmpty()) {
                exDao.insertMuscles(missingMuscles)
            }

            // Idempotently insert missing built-in exercises and backfill photos/biomechanics on existing ones
            for (seed in SeedData.exercises) {
                val existing = exDao.getExerciseByName(seed.name)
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
                } else {
                    exDao.backfillExerciseMetaByName(
                        name = seed.name,
                        imageUrlsCsv = seed.imageUrlsCsv,
                        resistanceProfile = seed.resistanceProfile,
                        biomechanicsJoint = seed.biomechanicsJoint,
                        biomechanicsAngles = seed.biomechanicsAngles
                    )
                }
            }
        }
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

        @Volatile
        private var instance: KiloVexDatabase? = null

        fun getInstance(context: Context): KiloVexDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    KiloVexDatabase::class.java,
                    "kilovex.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
