package dev.oleghikaro.kilovex.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class BackupManager(
    private val context: Context,
    private val db: KiloVexDatabase
) {
    suspend fun exportJson(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject().apply {
                put("schemaVersion", 1)
                put("exportedAt", System.currentTimeMillis())

                put("exercises", JSONArray().apply {
                    db.exerciseDao().getAllExercises().forEach { e ->
                        put(JSONObject().apply {
                            put("id", e.id)
                            put("name", e.name)
                            put("equipment", e.equipment)
                            put("instructions", e.instructions)
                            put("mistakes", e.mistakes)
                            put("imageUrlsCsv", e.imageUrlsCsv)
                            put("videoUrl", e.videoUrl)
                            put("personalNote", e.personalNote)
                            put("isCustom", e.isCustom)
                            put("resistanceProfile", e.resistanceProfile)
                            put("biomechanicsJoint", e.biomechanicsJoint)
                            put("biomechanicsAngles", e.biomechanicsAngles)
                        })
                    }
                })
                put("exerciseMuscles", JSONArray().apply {
                    db.exerciseDao().getAllMuscleLinks().forEach { l ->
                        put(JSONObject().apply {
                            put("exerciseId", l.exerciseId)
                            put("muscleId", l.muscleId)
                            put("role", l.role)
                            put("weight", l.weight.toDouble())
                        })
                    }
                })
                put("templates", JSONArray().apply {
                    db.templateDao().getAllTemplates().forEach { t ->
                        put(JSONObject().apply {
                            put("id", t.id)
                            put("name", t.name)
                            put("description", t.description)
                            put("programName", t.programName)
                            put("dayOrder", t.dayOrder)
                        })
                    }
                })
                put("templateExercises", JSONArray().apply {
                    db.templateDao().getAllTemplateExercises().forEach { te ->
                        put(JSONObject().apply {
                            put("id", te.id)
                            put("templateId", te.templateId)
                            put("exerciseId", te.exerciseId)
                            put("sortOrder", te.sortOrder)
                            put("targetSets", te.targetSets)
                            put("targetRepsMin", te.targetRepsMin)
                            put("targetRepsMax", te.targetRepsMax)
                            put("restSeconds", te.restSeconds)
                            put("targetWeightKg", te.targetWeightKg)
                            if (te.supersetGroup != null) put("supersetGroup", te.supersetGroup)
                        })
                    }
                })
                val sessions = db.workoutDao().getAllSessions()
                put("sessions", JSONArray().apply {
                    sessions.forEach { s ->
                        put(JSONObject().apply {
                            put("id", s.id)
                            if (s.templateId != null) put("templateId", s.templateId)
                            put("title", s.title)
                            put("startedAt", s.startedAt)
                            if (s.finishedAt != null) put("finishedAt", s.finishedAt)
                            put("durationSeconds", s.durationSeconds)
                            put("notes", s.notes)
                            put("totalVolumeKg", s.totalVolumeKg)
                            put("isActive", s.isActive)
                        })
                    }
                })
                put("sets", JSONArray().apply {
                    db.workoutDao().getAllSets().forEach { ws ->
                        put(JSONObject().apply {
                            put("id", ws.id)
                            put("sessionId", ws.sessionId)
                            put("exerciseId", ws.exerciseId)
                            put("setNumber", ws.setNumber)
                            put("weightKg", ws.weightKg)
                            put("reps", ws.reps)
                            if (ws.rir != null) put("rir", ws.rir)
                            put("setType", ws.setType)
                            if (ws.supersetGroup != null) put("supersetGroup", ws.supersetGroup)
                            put("isCompleted", ws.isCompleted)
                            put("isPR", ws.isPR)
                            put("restSeconds", ws.restSeconds)
                        })
                    }
                })
                put("bodyMetrics", JSONArray().apply {
                    db.bodyMetricDao().getAll().forEach { m ->
                        put(JSONObject().apply {
                            put("id", m.id)
                            put("dateMillis", m.dateMillis)
                            put("weightKg", m.weightKg)
                            m.bodyFatPercent?.let { put("bodyFatPercent", it) }
                            m.chestCm?.let { put("chestCm", it) }
                            m.waistCm?.let { put("waistCm", it) }
                            m.bicepsCm?.let { put("bicepsCm", it) }
                            m.thighCm?.let { put("thighCm", it) }
                            m.photoUri?.let { put("photoUri", it) }
                        })
                    }
                })
                put("chatMessages", JSONArray().apply {
                    db.chatDao().getAll().forEach { c ->
                        put(JSONObject().apply {
                            put("id", c.id)
                            put("role", c.role)
                            put("text", c.text)
                            put("timestamp", c.timestamp)
                            c.imageUri?.let { put("imageUri", it) }
                            c.proposedTemplateJson?.let { put("proposedTemplateJson", it) }
                        })
                    }
                })
            }

            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(root.toString(2).toByteArray(Charsets.UTF_8))
            } ?: error("Не удалось открыть файл для записи")

            db.workoutDao().getAllSessions().size
        }
    }

    suspend fun importJson(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use {
                it.readBytes().toString(Charsets.UTF_8)
            } ?: error("Не удалось прочитать файл")

            val root = JSONObject(raw)
            val version = root.optInt("schemaVersion", 0)
            require(version == 1) { "Неподдерживаемая версия бэкапа: $version" }

            var importedSessions = 0
            db.withTransaction {
                db.clearAllTables()
                db.exerciseDao().insertMuscles(SeedData.muscles)

                root.optJSONArray("exercises")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.exerciseDao().insertExercise(
                            ExerciseEntity(
                                id = o.getLong("id"),
                                name = o.getString("name"),
                                equipment = o.optString("equipment", "Штанга"),
                                instructions = o.optString("instructions", ""),
                                mistakes = o.optString("mistakes", ""),
                                imageUrlsCsv = o.optString("imageUrlsCsv", ""),
                                videoUrl = o.optString("videoUrl", ""),
                                personalNote = o.optString("personalNote", ""),
                                isCustom = o.optBoolean("isCustom", false),
                                resistanceProfile = o.optString("resistanceProfile", ""),
                                biomechanicsJoint = o.optString("biomechanicsJoint", ""),
                                biomechanicsAngles = o.optString("biomechanicsAngles", "")
                            )
                        )
                    }
                }
                root.optJSONArray("exerciseMuscles")?.let { arr ->
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            add(
                                ExerciseMuscleCrossRef(
                                    exerciseId = o.getLong("exerciseId"),
                                    muscleId = o.getString("muscleId"),
                                    role = o.getString("role"),
                                    weight = o.getDouble("weight").toFloat()
                                )
                            )
                        }
                    }
                    db.exerciseDao().insertMuscleLinks(list)
                }
                root.optJSONArray("templates")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.templateDao().insertTemplate(
                            WorkoutTemplateEntity(
                                id = o.getLong("id"),
                                name = o.getString("name"),
                                description = o.optString("description", ""),
                                programName = o.optString("programName", ""),
                                dayOrder = o.optInt("dayOrder", 0)
                            )
                        )
                    }
                }
                root.optJSONArray("templateExercises")?.let { arr ->
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            add(
                                TemplateExerciseEntity(
                                    id = o.getLong("id"),
                                    templateId = o.getLong("templateId"),
                                    exerciseId = o.getLong("exerciseId"),
                                    sortOrder = o.optInt("sortOrder", i),
                                    targetSets = o.optInt("targetSets", 3),
                                    targetRepsMin = o.optInt("targetRepsMin", 8),
                                    targetRepsMax = o.optInt("targetRepsMax", 12),
                                    restSeconds = o.optInt("restSeconds", 90),
                                    supersetGroup = if (o.has("supersetGroup")) o.getInt("supersetGroup") else null,
                                    targetWeightKg = o.optDouble("targetWeightKg", 0.0)
                                )
                            )
                        }
                    }
                    db.templateDao().insertTemplateExercises(list)
                }
                root.optJSONArray("sessions")?.let { arr ->
                    importedSessions = arr.length()
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.workoutDao().insertSession(
                            WorkoutSessionEntity(
                                id = o.getLong("id"),
                                templateId = if (o.has("templateId")) o.getLong("templateId") else null,
                                title = o.getString("title"),
                                startedAt = o.getLong("startedAt"),
                                finishedAt = if (o.has("finishedAt")) o.getLong("finishedAt") else null,
                                durationSeconds = o.optLong("durationSeconds", 0),
                                notes = o.optString("notes", ""),
                                totalVolumeKg = o.optDouble("totalVolumeKg", 0.0),
                                isActive = o.optBoolean("isActive", false)
                            )
                        )
                    }
                }
                root.optJSONArray("sets")?.let { arr ->
                    val list = buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.getJSONObject(i)
                            add(
                                WorkoutSetEntity(
                                    id = o.getLong("id"),
                                    sessionId = o.getLong("sessionId"),
                                    exerciseId = o.getLong("exerciseId"),
                                    setNumber = o.optInt("setNumber", 1),
                                    weightKg = o.optDouble("weightKg", 0.0),
                                    reps = o.optInt("reps", 0),
                                    rir = if (o.has("rir")) o.getInt("rir") else null,
                                    setType = o.optString("setType", "N"),
                                    supersetGroup = if (o.has("supersetGroup")) o.getInt("supersetGroup") else null,
                                    isCompleted = o.optBoolean("isCompleted", false),
                                    isPR = o.optBoolean("isPR", false),
                                    restSeconds = o.optInt("restSeconds", 90)
                                )
                            )
                        }
                    }
                    db.workoutDao().insertSets(list)
                }
                root.optJSONArray("bodyMetrics")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.bodyMetricDao().insert(
                            BodyMetricEntity(
                                id = o.getLong("id"),
                                dateMillis = o.getLong("dateMillis"),
                                weightKg = o.getDouble("weightKg"),
                                bodyFatPercent = if (o.has("bodyFatPercent")) o.getDouble("bodyFatPercent") else null,
                                chestCm = if (o.has("chestCm")) o.getDouble("chestCm") else null,
                                waistCm = if (o.has("waistCm")) o.getDouble("waistCm") else null,
                                bicepsCm = if (o.has("bicepsCm")) o.getDouble("bicepsCm") else null,
                                thighCm = if (o.has("thighCm")) o.getDouble("thighCm") else null,
                                photoUri = o.optString("photoUri").takeIf { it.isNotEmpty() }
                            )
                        )
                    }
                }
                root.optJSONArray("chatMessages")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        db.chatDao().insert(
                            ChatMessageEntity(
                                id = o.getLong("id"),
                                role = o.getString("role"),
                                text = o.getString("text"),
                                timestamp = o.getLong("timestamp"),
                                imageUri = o.optString("imageUri").takeIf { it.isNotEmpty() },
                                proposedTemplateJson = o.optString("proposedTemplateJson").takeIf { it.isNotEmpty() }
                            )
                        )
                    }
                }
            }
            importedSessions
        }
    }

    suspend fun exportCsv(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val exercisesById = db.exerciseDao().getAllExercises().associateBy { it.id }
            val sessionsById = db.workoutDao().getCompletedSessions().associateBy { it.id }
            val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault())
            val sb = StringBuilder("date,workout,exercise,set,type,weight_kg,reps,rir,volume_kg,is_pr\n")
            var rows = 0
            for (ws in db.workoutDao().getAllSets()) {
                val s = sessionsById[ws.sessionId] ?: continue
                if (!ws.isCompleted) continue
                val date = fmt.format(Instant.ofEpochMilli(s.startedAt))
                val title = csvEscape(s.title)
                val ex = csvEscape(exercisesById[ws.exerciseId]?.name ?: "#${ws.exerciseId}")
                val vol = if (ws.setType == "W") 0.0 else ws.weightKg * ws.reps
                sb.append("$date,$title,$ex,${ws.setNumber},${ws.setType},${ws.weightKg},${ws.reps},${ws.rir ?: ""},$vol,${ws.isPR}\n")
                rows++
            }
            context.contentResolver.openOutputStream(uri)?.use {
                it.write(sb.toString().toByteArray(Charsets.UTF_8))
            } ?: error("Не удалось открыть файл для записи")
            rows
        }
    }

    private fun csvEscape(v: String): String =
        if (v.contains(',') || v.contains('"') || v.contains('\n')) "\"${v.replace("\"", "\"\"")}\"" else v
}
