package dev.oleghikaro.kilovex.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction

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
    version = 1,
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
        if (exDao.countExercises() == 0) {
            withTransaction {
                if (exDao.countExercises() > 0) return@withTransaction

                exDao.insertMuscles(SeedData.muscles)
                for (seed in SeedData.exercises) {
                    val exId = exDao.insertExercise(
                        ExerciseEntity(
                            name = seed.name,
                            equipment = seed.equipment,
                            instructions = seed.instructions,
                            mistakes = seed.mistakes,
                            imageUrlsCsv = seed.imageUrlsCsv,
                            videoUrl = seed.videoUrl
                        )
                    )
                    val refs = buildList {
                        seed.primary.forEach { add(ExerciseMuscleCrossRef(exId, it, "PRIMARY", 1.0f)) }
                        seed.secondary.forEach { add(ExerciseMuscleCrossRef(exId, it, "SECONDARY", 0.5f)) }
                        seed.stabilizer.forEach { add(ExerciseMuscleCrossRef(exId, it, "STABILIZER", 0.25f)) }
                    }
                    exDao.insertMuscleLinks(refs)
                }
            }
        } else {
            // Idempotent backfill for existing installs so all built-in exercises get real photos
            withTransaction {
                for (seed in SeedData.exercises) {
                    if (seed.imageUrlsCsv.isNotBlank()) {
                        exDao.backfillImageUrlsByName(seed.name, seed.imageUrlsCsv)
                    }
                }
            }
        }
    }

    companion object {
        @Volatile
        private var instance: KiloVexDatabase? = null

        fun getInstance(context: Context): KiloVexDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    KiloVexDatabase::class.java,
                    "kilovex.db"
                ).build().also { instance = it }
            }
        }
    }
}
