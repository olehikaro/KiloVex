package dev.oleghikaro.kilovex.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import dev.oleghikaro.kilovex.data.ChatMessageEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

data class AiTemplateProposal(
    val name: String,
    val description: String,
    val exercises: List<AiExerciseProposal>
) {
    fun toJson(): String = JSONObject().apply {
        put("name", name)
        put("description", description)
        put("exercises", JSONArray().apply {
            exercises.forEach { e ->
                put(JSONObject().apply {
                    put("name", e.name)
                    put("sets", e.sets)
                    put("repsMin", e.repsMin)
                    put("repsMax", e.repsMax)
                    put("restSeconds", e.restSeconds)
                })
            }
        })
    }.toString()

    companion object {
        fun fromJson(json: String): AiTemplateProposal? = runCatching {
            val o = JSONObject(json)
            val arr = o.optJSONArray("exercises") ?: JSONArray()
            val list = buildList {
                for (i in 0 until arr.length()) {
                    val eo = arr.getJSONObject(i)
                    add(
                        AiExerciseProposal(
                            name = eo.getString("name"),
                            sets = eo.optInt("sets", 3).coerceIn(1, 10),
                            repsMin = eo.optInt("repsMin", 8).coerceIn(1, 50),
                            repsMax = eo.optInt("repsMax", 12).coerceIn(1, 60),
                            restSeconds = eo.optInt("restSeconds", 90).coerceIn(30, 300)
                        )
                    )
                }
            }
            AiTemplateProposal(
                name = o.getString("name"),
                description = o.optString("description", "Создано ИИ-тренером KiloVex"),
                exercises = list
            )
        }.getOrNull()
    }
}

data class AiExerciseProposal(
    val name: String,
    val sets: Int,
    val repsMin: Int,
    val repsMax: Int,
    val restSeconds: Int
)

sealed class GeminiStreamEvent {
    data class TextDelta(val text: String) : GeminiStreamEvent()
    data class ProposedTemplate(val proposal: AiTemplateProposal) : GeminiStreamEvent()
    data class Error(val message: String) : GeminiStreamEvent()
}

class GeminiClient(private val context: Context) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private val systemPrompt = """
        Ты — спортивный физиолог и силовой тренер внутри приложения KiloVex.
        Отвечай на русском языке кратко, чётко и по делу, опираясь на научные принципы гипертрофии/силы и конкретные цифры из контекста пользователя.
        Используй понятное форматирование (короткие списки, жирный шрифт для ключевых выводов). Не пиши воду.
        Когда пользователь просит составить тренировку, программу или план на день, обязательно вызови инструмент create_workout_template с конкретными упражнениями на русском языке, подходами, диапазоном повторений и отдыхом, а в тексте кратко объясни выбор.
    """.trimIndent()

    suspend fun testApiKey(apiKey: String, model: String): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext Result.failure(IllegalArgumentException("API-ключ пуст"))
        runCatching {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"
            val body = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", "Ответь одним словом: OK")))
                }))
            }
            val req = Request.Builder()
                .url(url)
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error(friendlyHttpError(resp.code, resp.body?.string().orEmpty()))
                }
                "Ключ рабочий ($model)"
            }
        }
    }

    fun streamChat(
        apiKey: String,
        model: String,
        contextSummary: String,
        history: List<ChatMessageEntity>,
        userText: String,
        imageUri: String?
    ): Flow<GeminiStreamEvent> = flow {
        if (apiKey.isBlank()) {
            emit(GeminiStreamEvent.Error("Добавьте API-ключ Gemini в разделе «Профиль»."))
            return@flow
        }

        val contents = JSONArray()
        // Include last 10 turns for compact token usage
        for (msg in history.takeLast(10)) {
            if (msg.text.isBlank()) continue
            contents.put(JSONObject().apply {
                put("role", if (msg.role == "user") "user" else "model")
                put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
            })
        }

        val userParts = JSONArray().apply {
            put(JSONObject().put("text", userText))
            if (!imageUri.isNullOrBlank()) {
                encodeImageAsBase64(Uri.parse(imageUri))?.let { b64 ->
                    put(JSONObject().apply {
                        put("inlineData", JSONObject().apply {
                            put("mimeType", "image/jpeg")
                            put("data", b64)
                        })
                    })
                }
            }
        }
        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", userParts)
        })

        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", "$systemPrompt\n\nДАННЫЕ ПОЛЬЗОВАТЕЛЯ:\n$contextSummary")))
            })
            put("contents", contents)
            put("tools", JSONArray().put(JSONObject().apply {
                put("functionDeclarations", JSONArray().put(templateToolDeclaration()))
            }))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.6)
            })
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse&key=$apiKey"
        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        try {
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    emit(GeminiStreamEvent.Error(friendlyHttpError(resp.code, resp.body?.string().orEmpty())))
                    return@flow
                }
                val source = resp.body?.source() ?: run {
                    emit(GeminiStreamEvent.Error("Пустой ответ от Gemini."))
                    return@flow
                }
                while (!source.exhausted()) {
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    val jsonStr = line.removePrefix("data:").trim()
                    if (jsonStr.isEmpty() || jsonStr == "[DONE]") continue
                    val chunk = runCatching { JSONObject(jsonStr) }.getOrNull() ?: continue
                    val candidates = chunk.optJSONArray("candidates") ?: continue
                    for (c in 0 until candidates.length()) {
                        val parts = candidates.getJSONObject(c)
                            .optJSONObject("content")
                            ?.optJSONArray("parts") ?: continue
                        for (p in 0 until parts.length()) {
                            val part = parts.getJSONObject(p)
                            if (part.has("text")) {
                                val t = part.optString("text")
                                if (t.isNotEmpty()) emit(GeminiStreamEvent.TextDelta(t))
                            }
                            if (part.has("functionCall")) {
                                val fc = part.getJSONObject("functionCall")
                                if (fc.optString("name") == "create_workout_template") {
                                    val args = fc.optJSONObject("args") ?: continue
                                    parseProposal(args)?.let { emit(GeminiStreamEvent.ProposedTemplate(it)) }
                                }
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            emit(GeminiStreamEvent.Error("Ошибка сети: ${e.localizedMessage ?: "нет соединения"}"))
        }
    }.flowOn(Dispatchers.IO)

    private fun parseProposal(args: JSONObject): AiTemplateProposal? {
        val name = args.optString("name").ifBlank { return null }
        val desc = args.optString("description", "План от ИИ-тренера")
        val arr = args.optJSONArray("exercises") ?: return null
        val list = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val exName = o.optString("name").ifBlank { continue }
                add(
                    AiExerciseProposal(
                        name = exName,
                        sets = o.optInt("sets", 3).coerceIn(1, 10),
                        repsMin = o.optInt("repsMin", 8).coerceIn(1, 50),
                        repsMax = o.optInt("repsMax", 12).coerceIn(1, 60),
                        restSeconds = o.optInt("restSeconds", 90).coerceIn(30, 300)
                    )
                )
            }
        }
        return if (list.isEmpty()) null else AiTemplateProposal(name, desc, list)
    }

    private fun templateToolDeclaration(): JSONObject = JSONObject().apply {
        put("name", "create_workout_template")
        put("description", "Создаёт структурированный шаблон тренировки, который пользователь сможет сохранить в один тап")
        put("parameters", JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("name", JSONObject().put("type", "STRING").put("description", "Название тренировки"))
                put("description", JSONObject().put("type", "STRING").put("description", "Краткое описание цели"))
                put("exercises", JSONObject().apply {
                    put("type", "ARRAY")
                    put("items", JSONObject().apply {
                        put("type", "OBJECT")
                        put("properties", JSONObject().apply {
                            put("name", JSONObject().put("type", "STRING").put("description", "Название упражнения на русском"))
                            put("sets", JSONObject().put("type", "INTEGER").put("description", "Количество рабочих подходов"))
                            put("repsMin", JSONObject().put("type", "INTEGER").put("description", "Минимум повторений"))
                            put("repsMax", JSONObject().put("type", "INTEGER").put("description", "Максимум повторений"))
                            put("restSeconds", JSONObject().put("type", "INTEGER").put("description", "Отдых между подходами в секундах"))
                        })
                        put("required", JSONArray().put("name").put("sets").put("repsMin").put("repsMax"))
                    })
                })
            })
            put("required", JSONArray().put("name").put("exercises"))
        })
    }

    private fun encodeImageAsBase64(uri: Uri): String? = runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
        val maxSide = 1024
        val scale = minOf(maxSide.toFloat() / raw.width, maxSide.toFloat() / raw.height, 1f)
        val bmp = if (scale < 1f) {
            Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt(), (raw.height * scale).toInt(), true)
        } else raw
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 78, out)
        Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()

    private fun friendlyHttpError(code: Int, rawBody: String): String {
        val detail = runCatching {
            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        return when (code) {
            400 -> "Некорректный запрос к Gemini ($detail)"
            401, 403 -> "Неверный API-ключ или нет доступа. Проверьте ключ в Профиле."
            404 -> "Модель не найдена. Попробуйте gemini-2.5-flash."
            429 -> "Превышен лимит запросов (429). Подождите минуту."
            else -> "Ошибка Gemini ($code): ${detail.ifBlank { "попробуйте позже" }}"
        }
    }
}
