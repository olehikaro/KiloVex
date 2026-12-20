package dev.oleghikaro.kilovex.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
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
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedModelsKeyHash: Int = 0
    @Volatile
    private var cachedRankedModels: List<String> = emptyList()
    @Volatile
    private var preferredWorkingModel: String? = null

    private val systemPrompt = """
        Ты — спортивный физиолог и силовой тренер внутри приложения KiloVex.
        Отвечай на русском языке кратко, чётко и по делу, опираясь на научные принципы гипертрофии/силы и конкретные цифры из контекста пользователя.
        Используй понятное форматирование (короткие списки, жирный шрифт для ключевых выводов). Не пиши воду.
        Когда пользователь просит составить тренировку, программу или план на день, обязательно вызови инструмент create_workout_template с конкретными упражнениями на русском языке, подходами, диапазоном повторений и отдыхом, а в тексте кратко объясни выбор.
    """.trimIndent()

    suspend fun testApiKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isBlank()) return@withContext Result.failure(IllegalArgumentException("API-ключ пуст"))

        val candidates = getCandidatesForRequest(key)
        var lastError = "Не удалось подключиться к Gemini"

        for (model in candidates) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
            val body = JSONObject().apply {
                put("contents", JSONArray().put(JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", "Reply OK")))
                }))
            }
            val req = Request.Builder()
                .url(url)
                .header("x-goog-api-key", key)
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()

            try {
                http.newCall(req).execute().use { resp ->
                    Log.i(TAG, "test model=$model code=${resp.code}")
                    if (resp.isSuccessful) {
                        preferredWorkingModel = model
                        return@withContext Result.success("Ключ работает! ИИ-тренер готов")
                    }
                    val rawBody = resp.body?.string().orEmpty()
                    Log.w(TAG, "test fail model=$model code=${resp.code} msg=${extractErrorMessage(rawBody).take(140)}")
                    if (isFatalKeyOrRegionError(resp.code, rawBody)) {
                        return@withContext Result.failure(IllegalStateException(friendlyHttpError(resp.code, rawBody)))
                    }
                    lastError = friendlyHttpError(resp.code, rawBody)
                    if (!isRetryableModelError(resp.code)) {
                        return@withContext Result.failure(IllegalStateException(lastError))
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "test exc model=$model ${e.javaClass.simpleName}: ${e.message}")
                lastError = "Ошибка сети: ${e.localizedMessage ?: "нет соединения"}"
            }
        }
        Result.failure(IllegalStateException(lastError))
    }

    fun streamChat(
        apiKey: String,
        contextSummary: String,
        history: List<ChatMessageEntity>,
        userText: String,
        imageUri: String?
    ): Flow<GeminiStreamEvent> = flow {
        val key = apiKey.trim()
        if (key.isBlank()) {
            emit(GeminiStreamEvent.Error("Добавьте API-ключ Gemini в разделе «Профиль»."))
            return@flow
        }

        val contents = JSONArray()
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

        val bodyBytes = payload.toString().toRequestBody("application/json".toMediaType())
        val candidates = getCandidatesForRequest(key)
        var lastError = "Не удалось получить ответ от Gemini."

        for (model in candidates) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse"
            val req = Request.Builder()
                .url(url)
                .header("x-goog-api-key", key)
                .post(bodyBytes)
                .build()

            var emittedAnything = false
            try {
                http.newCall(req).execute().use { resp ->
                    Log.i(TAG, "chat model=$model code=${resp.code}")
                    if (!resp.isSuccessful) {
                        val rawBody = resp.body?.string().orEmpty()
                        Log.w(TAG, "chat fail model=$model code=${resp.code} msg=${extractErrorMessage(rawBody).take(140)}")
                        if (isFatalKeyOrRegionError(resp.code, rawBody)) {
                            emit(GeminiStreamEvent.Error(friendlyHttpError(resp.code, rawBody)))
                            return@flow
                        }
                        lastError = friendlyHttpError(resp.code, rawBody)
                        if (isRetryableModelError(resp.code)) {
                            return@use
                        }
                        emit(GeminiStreamEvent.Error(lastError))
                        return@flow
                    }

                    val source = resp.body?.source() ?: return@use
                    while (true) {
                        val line = source.readUtf8Line() ?: break
                        if (!line.startsWith("data:")) continue
                        val jsonStr = line.removePrefix("data:").trim()
                        if (jsonStr.isEmpty() || jsonStr == "[DONE]") continue
                        val chunk = runCatching { JSONObject(jsonStr) }.getOrNull() ?: continue
                        val candidatesArr = chunk.optJSONArray("candidates") ?: continue
                        for (c in 0 until candidatesArr.length()) {
                            val parts = candidatesArr.getJSONObject(c)
                                .optJSONObject("content")
                                ?.optJSONArray("parts") ?: continue
                            for (p in 0 until parts.length()) {
                                val part = parts.getJSONObject(p)
                                if (part.has("text")) {
                                    val t = part.optString("text")
                                    if (t.isNotEmpty()) {
                                        emittedAnything = true
                                        preferredWorkingModel = model
                                        emit(GeminiStreamEvent.TextDelta(t))
                                    }
                                }
                                if (part.has("functionCall")) {
                                    val fc = part.getJSONObject("functionCall")
                                    if (fc.optString("name") == "create_workout_template") {
                                        val args = fc.optJSONObject("args") ?: continue
                                        parseProposal(args)?.let {
                                            emittedAnything = true
                                            preferredWorkingModel = model
                                            emit(GeminiStreamEvent.ProposedTemplate(it))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (emittedAnything) return@flow
                }
            } catch (e: Exception) {
                Log.w(TAG, "chat exc model=$model ${e.javaClass.simpleName}: ${e.message}")
                if (emittedAnything) {
                    emit(GeminiStreamEvent.Error("Связь прервалась: ${e.localizedMessage ?: "нет соединения"}"))
                    return@flow
                }
                lastError = "Ошибка сети: ${e.localizedMessage ?: "таймаут"}"
            }
        }

        emit(GeminiStreamEvent.Error(lastError))
    }.flowOn(Dispatchers.IO)

    private fun getCandidatesForRequest(apiKey: String): List<String> {
        val ranked = getRankedModels(apiKey)
        val pref = preferredWorkingModel
        val ordered = if (pref != null && pref in ranked) listOf(pref) + ranked.filter { it != pref } else ranked
        return ordered.take(5)
    }

    private fun getRankedModels(apiKey: String): List<String> {
        val keyHash = apiKey.hashCode()
        if (cachedModelsKeyHash == keyHash && cachedRankedModels.isNotEmpty()) {
            return cachedRankedModels
        }
        val discovered = discoverModels(apiKey)
        val ranked = if (discovered.isNotEmpty()) rankModels(discovered) else FALLBACK_CASCADE
        Log.i(TAG, "discovered=${discovered.size} top=${ranked.take(5)}")
        cachedModelsKeyHash = keyHash
        cachedRankedModels = ranked
        return ranked
    }

    private fun discoverModels(apiKey: String): List<String> = runCatching {
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=100")
            .header("x-goog-api-key", apiKey)
            .get()
            .build()
        http.newCall(req).execute().use { resp ->
            Log.i(TAG, "discover code=${resp.code}")
            if (!resp.isSuccessful) return@runCatching emptyList()
            val root = JSONObject(resp.body?.string().orEmpty())
            val arr = root.optJSONArray("models") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val m = arr.getJSONObject(i)
                    val methods = m.optJSONArray("supportedGenerationMethods") ?: continue
                    val supportsGen = (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                    if (!supportsGen) continue
                    val name = m.optString("name").removePrefix("models/")
                    if (name.isNotBlank()) add(name)
                }
            }
        }
    }.getOrDefault(emptyList())

    private fun isRetryableModelError(code: Int): Boolean =
        code == 404 || code == 429 || code == 500 || code == 503

    private fun isFatalKeyOrRegionError(code: Int, rawBody: String): Boolean {
        if (code == 401) return true
        val low = rawBody.lowercase()
        if (code == 400 && low.contains("api_key_invalid")) return true
        if (code == 400 && low.contains("location is not supported")) return true
        if (code == 403 && (low.contains("api_key") || low.contains("permission_denied") || low.contains("location"))) return true
        return false
    }

    private fun extractErrorMessage(rawBody: String): String = runCatching {
        JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
    }.getOrDefault("")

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
        val detail = extractErrorMessage(rawBody)
        val low = detail.lowercase()
        if (low.contains("location is not supported")) {
            return "Gemini API недоступен в вашем регионе без VPN."
        }
        return when (code) {
            400 -> if (low.contains("api_key")) "Неверный API-ключ из Google AI Studio." else "Некорректный запрос к ИИ ($detail)"
            401, 403 -> "Ключ не имеет доступа (${detail.take(80).ifBlank { "проверьте ключ из Google AI Studio" }})."
            429 -> "Лимит бесплатного тарифа временно исчерпан. Подождите минуту."
            else -> "ИИ временно недоступен ($code). Попробуйте позже."
        }
    }

    companion object {
        private const val TAG = "KiloVexAI"
        val FALLBACK_CASCADE = listOf(
            "gemini-3.8-flash",
            "gemini-3.7-flash",
            "gemini-3.6-flash",
            "gemini-3.1-pro",
            "gemini-3-flash",
            "gemini-3-flash-preview",
            "gemini-4-hydrogen",
            "gemini-helium",
            "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite",
            "gemini-3-flash-lite",
            "gemini-2.5-flash",
            "gemini-2.5-flash-lite"
        )

        private val NON_CHAT_TOKENS = listOf(
            "embedding", "imagen", "veo", "tts", "audio", "image",
            "aqa", "lyria", "robotics", "computer-use", "gemma", "learnlm", "bisheng"
        )

        /**
         * Filters non-chat models and ranks newest modern Gemini 3.x / 4.x models first,
         * automatically cascading down to lighter models when quotas or access gates apply.
         */
        fun rankModels(discovered: List<String>): List<String> {
            val chatOnly = discovered
                .map { it.removePrefix("models/").trim() }
                .filter { name ->
                    val low = name.lowercase()
                    low.startsWith("gemini-") && NON_CHAT_TOKENS.none { low.contains(it) }
                }
                .distinct()

            if (chatOnly.isEmpty()) return FALLBACK_CASCADE

            val exactRank = FALLBACK_CASCADE.withIndex().associate { it.value to it.index }
            return chatOnly.sortedWith(
                compareBy<String>(
                    { name -> exactRank[name] ?: 1000 },
                    { name ->
                        val low = name.lowercase()
                        when {
                            low.startsWith("gemini-4") -> 0
                            low.startsWith("gemini-3") -> 1
                            low.startsWith("gemini-helium") -> 2
                            low.startsWith("gemini-2.5") -> 3
                            low.startsWith("gemini-2.0") -> 4
                            else -> 5
                        }
                    },
                    { name ->
                        val low = name.lowercase()
                        when {
                            low.contains("flash-lite") -> 2
                            low.contains("flash") -> 0
                            low.contains("pro") -> 1
                            else -> 3
                        }
                    },
                    { name -> name }
                )
            )
        }
    }
}
