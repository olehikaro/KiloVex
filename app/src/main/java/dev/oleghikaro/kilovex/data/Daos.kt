package dev.oleghikaro.kilovex.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM muscle_groups ORDER BY side, nameRu")
    fun observeMuscles(): Flow<List<MuscleGroupEntity>>

    @Query("SELECT * FROM muscle_groups")
    suspend fun getAllMuscles(): List<MuscleGroupEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMuscles(muscles: List<MuscleGroupEntity>)

    @Query("SELECT COUNT(*) FROM exercises")
    suspend fun countExercises(): Int

    @Query("SELECT * FROM exercises ORDER BY isCustom DESC, name ASC")
    fun observeAllExercises(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises ORDER BY name ASC")
    suspend fun getAllExercises(): List<ExerciseEntity>

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun getExerciseById(id: Long): ExerciseEntity?

    @Query("SELECT * FROM exercise_muscles")
    fun observeAllMuscleLinks(): Flow<List<ExerciseMuscleCrossRef>>

    @Query("SELECT * FROM exercise_muscles")
    suspend fun getAllMuscleLinks(): List<ExerciseMuscleCrossRef>

    @Query("SELECT * FROM exercise_muscles WHERE exerciseId = :exerciseId")
    suspend fun getMusclesForExercise(exerciseId: Long): List<ExerciseMuscleCrossRef>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExercise(exercise: ExerciseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMuscleLinks(links: List<ExerciseMuscleCrossRef>)

    @Query("SELECT * FROM exercises WHERE name = :name LIMIT 1")
    suspend fun getExerciseByName(name: String): ExerciseEntity?

    @Query("UPDATE exercises SET equipment = :equipment WHERE id = :exerciseId")
    suspend fun updateEquipment(exerciseId: Long, equipment: String)

    @Query("UPDATE exercises SET personalNote = :note WHERE id = :exerciseId")
    suspend fun updatePersonalNote(exerciseId: Long, note: String)

    @Query(
        """
        UPDATE exercises
        SET imageUrlsCsv = CASE WHEN imageUrlsCsv IS NULL OR imageUrlsCsv = '' THEN :imageUrlsCsv ELSE imageUrlsCsv END,
            resistanceProfile = CASE WHEN resistanceProfile IS NULL OR resistanceProfile = '' THEN :resistanceProfile ELSE resistanceProfile END,
            biomechanicsJoint = CASE WHEN biomechanicsJoint IS NULL OR biomechanicsJoint = '' THEN :biomechanicsJoint ELSE biomechanicsJoint END,
            biomechanicsAngles = CASE WHEN biomechanicsAngles IS NULL OR biomechanicsAngles = '' THEN :biomechanicsAngles ELSE biomechanicsAngles END
        WHERE name = :name
        """
    )
    suspend fun backfillExerciseMetaByName(
        name: String,
        imageUrlsCsv: String,
        resistanceProfile: String,
        biomechanicsJoint: String,
        biomechanicsAngles: String
    )

    @Delete
    suspend fun deleteExercise(exercise: ExerciseEntity)

    @Transaction
    suspend fun insertCustomExercise(
        exercise: ExerciseEntity,
        links: List<Pair<String, String>> // muscleId to role
    ): Long {
        val id = insertExercise(exercise.copy(isCustom = true))
        val refs = links.map { (muscleId, role) ->
            val w = when (role) {
                "PRIMARY" -> 1.0f
                "SECONDARY" -> 0.5f
                else -> 0.25f
            }
            ExerciseMuscleCrossRef(exerciseId = id, muscleId = muscleId, role = role, weight = w)
        }
        insertMuscleLinks(refs)
        return id
    }
}

@Dao
interface TemplateDao {
    @Query("SELECT * FROM workout_templates ORDER BY programName ASC, dayOrder ASC, id ASC")
    fun observeTemplates(): Flow<List<WorkoutTemplateEntity>>

    @Query("SELECT * FROM workout_templates ORDER BY programName ASC, dayOrder ASC, id ASC")
    suspend fun getAllTemplates(): List<WorkoutTemplateEntity>

    @Query("SELECT * FROM template_exercises ORDER BY templateId, sortOrder ASC")
    fun observeAllTemplateExercises(): Flow<List<TemplateExerciseEntity>>

    @Query("SELECT * FROM template_exercises ORDER BY templateId, sortOrder ASC")
    suspend fun getAllTemplateExercises(): List<TemplateExerciseEntity>

    @Query("SELECT * FROM template_exercises WHERE templateId = :templateId ORDER BY sortOrder ASC")
    suspend fun getExercisesForTemplate(templateId: Long): List<TemplateExerciseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplate(template: WorkoutTemplateEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplateExercises(items: List<TemplateExerciseEntity>)

    @Query("DELETE FROM template_exercises WHERE templateId = :templateId")
    suspend fun clearTemplateExercises(templateId: Long)

    @Delete
    suspend fun deleteTemplate(template: WorkoutTemplateEntity)

    @Query("DELETE FROM workout_templates WHERE name IN (:names)")
    suspend fun deleteByExactNames(names: List<String>)

    @Query("DELETE FROM workout_templates WHERE id IN (:ids)")
    suspend fun deleteTemplatesByIds(ids: List<Long>)

    @Transaction
    suspend fun saveTemplateWithExercises(
        template: WorkoutTemplateEntity,
        items: List<TemplateExerciseEntity>
    ): Long {
        val id = insertTemplate(template)
        clearTemplateExercises(id)
        insertTemplateExercises(items.mapIndexed { idx, item -> item.copy(templateId = id, sortOrder = idx) })
        return id
    }

    @Transaction
    suspend fun saveProgramDays(
        existingIdsToDelete: List<Long>,
        days: List<Pair<WorkoutTemplateEntity, List<TemplateExerciseEntity>>>
    ) {
        if (existingIdsToDelete.isNotEmpty()) {
            deleteTemplatesByIds(existingIdsToDelete)
        }
        days.forEachIndexed { dayIdx, (tpl, items) ->
            val id = insertTemplate(tpl.copy(dayOrder = dayIdx))
            clearTemplateExercises(id)
            insertTemplateExercises(items.mapIndexed { idx, item -> item.copy(templateId = id, sortOrder = idx) })
        }
    }
}

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM workout_sessions WHERE isActive = 1 ORDER BY startedAt DESC LIMIT 1")
    fun observeActiveSession(): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM workout_sessions WHERE isActive = 1 ORDER BY startedAt DESC LIMIT 1")
    suspend fun getActiveSession(): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions WHERE isActive = 0 ORDER BY startedAt DESC")
    fun observeCompletedSessions(): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM workout_sessions WHERE isActive = 0 ORDER BY startedAt DESC")
    suspend fun getCompletedSessions(): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_sessions ORDER BY startedAt ASC")
    suspend fun getAllSessions(): List<WorkoutSessionEntity>

    @Query("SELECT * FROM workout_sets WHERE sessionId = :sessionId ORDER BY id ASC")
    fun observeSetsForSession(sessionId: Long): Flow<List<WorkoutSetEntity>>

    @Query("SELECT * FROM workout_sets WHERE sessionId = :sessionId ORDER BY id ASC")
    suspend fun getSetsForSession(sessionId: Long): List<WorkoutSetEntity>

    @Query("SELECT * FROM workout_sets ORDER BY sessionId ASC, id ASC")
    fun observeAllSets(): Flow<List<WorkoutSetEntity>>

    @Query("SELECT * FROM workout_sets ORDER BY sessionId ASC, id ASC")
    suspend fun getAllSets(): List<WorkoutSetEntity>

    @Query(
        """
        SELECT ws.* FROM workout_sets ws
        INNER JOIN workout_sessions s ON ws.sessionId = s.id
        WHERE ws.exerciseId = :exerciseId
          AND ws.isCompleted = 1
          AND s.isActive = 0
          AND (ws.weightKg > 0 OR ws.reps > 0)
        ORDER BY s.startedAt DESC, ws.setNumber DESC
        LIMIT 1
        """
    )
    suspend fun getLastNonZeroSetForExercise(exerciseId: Long): WorkoutSetEntity?

    @Query("SELECT * FROM workout_sets WHERE isCompleted = 1")
    suspend fun getAllCompletedSets(): List<WorkoutSetEntity>

    @Query("SELECT * FROM workout_sessions WHERE isActive = 0 ORDER BY startedAt DESC")
    suspend fun getAllCompletedSessions(): List<WorkoutSessionEntity>

    @Query(
        """
        SELECT ws.* FROM workout_sets ws
        INNER JOIN workout_sessions s ON ws.sessionId = s.id
        WHERE ws.exerciseId = :exerciseId
          AND ws.isCompleted = 1
          AND s.isActive = 0
          AND s.id = (
              SELECT s2.id FROM workout_sessions s2
              INNER JOIN workout_sets ws2 ON ws2.sessionId = s2.id
              WHERE ws2.exerciseId = :exerciseId AND ws2.isCompleted = 1 AND s2.isActive = 0
              ORDER BY s2.startedAt DESC LIMIT 1
          )
        ORDER BY ws.setNumber ASC
        """
    )
    suspend fun getPreviousCompletedSets(exerciseId: Long): List<WorkoutSetEntity>

    @Query(
        """
        SELECT ws.* FROM workout_sets ws
        INNER JOIN workout_sessions s ON ws.sessionId = s.id
        WHERE ws.exerciseId = :exerciseId
          AND ws.isCompleted = 1
          AND ws.setType != 'W'
          AND s.isActive = 0
          AND s.id != :excludeSessionId
        """
    )
    suspend fun getHistoricalWorkingSets(exerciseId: Long, excludeSessionId: Long): List<WorkoutSetEntity>

    @Query(
        """
        SELECT ws.* FROM workout_sets ws
        INNER JOIN workout_sessions s ON ws.sessionId = s.id
        WHERE s.isActive = 0 AND s.startedAt >= :sinceMillis AND ws.isCompleted = 1 AND ws.setType != 'W'
        """
    )
    suspend fun getCompletedWorkingSetsSince(sinceMillis: Long): List<WorkoutSetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Update
    suspend fun updateSession(session: WorkoutSessionEntity)

    @Delete
    suspend fun deleteSession(session: WorkoutSessionEntity)

    @Query("DELETE FROM workout_sessions WHERE id = :sessionId")
    suspend fun deleteSessionById(sessionId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSet(set: WorkoutSetEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSets(sets: List<WorkoutSetEntity>)

    @Update
    suspend fun updateSet(set: WorkoutSetEntity)

    @Delete
    suspend fun deleteSet(set: WorkoutSetEntity)
}

@Dao
interface BodyMetricDao {
    @Query("SELECT * FROM body_metrics ORDER BY dateMillis DESC")
    fun observeAll(): Flow<List<BodyMetricEntity>>

    @Query("SELECT * FROM body_metrics ORDER BY dateMillis DESC")
    suspend fun getAll(): List<BodyMetricEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(metric: BodyMetricEntity): Long

    @Delete
    suspend fun delete(metric: BodyMetricEntity)
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC, id ASC")
    fun observeMessages(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC, id ASC")
    suspend fun getAll(): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: ChatMessageEntity): Long

    @Update
    suspend fun update(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages")
    suspend fun clear()
}
