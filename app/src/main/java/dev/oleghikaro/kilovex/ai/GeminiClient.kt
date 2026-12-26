package dev.oleghikaro.kilovex.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import dev.oleghikaro.kilovex.data.ChatMessageEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
                    if (e.weightKg > 0.0) put("weightKg", e.weightKg)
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
                            restSeconds = eo.optInt("restSeconds", 90).coerceIn(30, 300),
                            weightKg = eo.optDouble("weightKg", 0.0).let {
                                if (it.isNaN() || it.isInfinite()) 0.0 else it.coerceIn(0.0, 500.0)
                            }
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
    val restSeconds: Int,
    val weightKg: Double = 0.0
)

data class AiProgramProposal(
    val programName: String,
    val description: String,
    val days: List<AiTemplateProposal>
) {
    fun toJson(): String = JSONObject().apply {
        put("kind", "program")
        put("programName", programName)
        put("description", description)
        put("days", JSONArray().apply {
            days.forEach { d -> put(JSONObject(d.toJson())) }
        })
    }.toString()

    companion object {
        fun fromJson(json: String): AiProgramProposal? = runCatching {
            val o = JSONObject(json)
            if (o.optString("kind") != "program") return null
            val arr = o.optJSONArray("days") ?: return null
            val days = buildList {
                for (i in 0 until arr.length()) {
                    AiTemplateProposal.fromJson(arr.getJSONObject(i).toString())?.let { add(it) }
                }
            }
            if (days.isEmpty()) null
            else AiProgramProposal(
                programName = o.optString("programName", "Программа от ИИ"),
                description = o.optString("description", "Создано ИИ-тренером KiloVex"),
                days = days
            )
        }.getOrNull()
    }
}

sealed class GeminiStreamEvent {
    data class TextDelta(val text: String) : GeminiStreamEvent()
    data class ProposedTemplate(val proposal: AiTemplateProposal) : GeminiStreamEvent()
    data class ProposedProgram(val program: AiProgramProposal) : GeminiStreamEvent()
    data class Error(val message: String) : GeminiStreamEvent()
}

data class ExtractedAiReply(val cleanText: String, val proposalJson: String?)

class GeminiClient(private val context: Context) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        // A whole program comes in one piece and may take longer than half a minute to generate
        .readTimeout(120, TimeUnit.SECONDS)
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
        Когда пользователь просит составить тренировку или подборку упражнений на 1 день — обязательно вызови инструмент create_workout_template с конкретными упражнениями на русском языке, подходами, диапазоном повторений и отдыхом.
        Когда пользователь просит составить полноценную программу/сплит на несколько дней (2–6 дней, PPL, Верх/Низ, домашняя программа и т.п.) — обязательно вызови create_workout_program со всеми днями и упражнениями, учитывая указанный пользователем инвентарь (зал, гантели, гиря, резинки, свой вес без инвентаря).
        Если пользователь указал рабочие веса или просит прогрессию/корректировку весов в плане — обязательно передавай поле weightKg (число в кг) для каждого упражнения с отягощением.
        В тексте кратко объясни структуру и почему выбраны именно эти упражнения.
        НИКОГДА не выводи JSON, код или блоки ```json в тексте ответа — для составления тренировки или программы ВСЕГДА вызывай инструмент create_workout_template или create_workout_program.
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
                put(
                    "functionDeclarations",
                    JSONArray()
                        .put(templateToolDeclaration())
                        .put(programToolDeclaration())
                )
            }))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.6)
            })
        }

        val bodyBytes = payload.toString().toRequestBody("application/json".toMediaType())
        val candidates = getCandidatesForRequest(key)
        var lastError = "Не удалось получить ответ от Gemini."

        for (model in candidates) {
            currentCoroutineContext().ensureActive()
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
                                    val fnName = fc.optString("name")
                                    val args = fc.optJSONObject("args") ?: continue
                                    when (fnName) {
                                        "create_workout_template" -> {
                                            parseProposal(args)?.let {
                                                emittedAnything = true
                                                preferredWorkingModel = model
                                                emit(GeminiStreamEvent.ProposedTemplate(it))
                                            }
                                        }
                                        "create_workout_program" -> {
                                            parseProgramProposal(args)?.let {
                                                emittedAnything = true
                                                preferredWorkingModel = model
                                                emit(GeminiStreamEvent.ProposedProgram(it))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (emittedAnything) return@flow
                }
            } catch (e: CancellationException) {
                throw e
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

    private fun programToolDeclaration(): JSONObject = JSONObject().apply {
        put("name", "create_workout_program")
        put("description", "Создаёт полноценную программу тренировок из нескольких дней (сплит), которую пользователь сможет сохранить в один тап")
        put("parameters", JSONObject().apply {
            put("type", "OBJECT")
            put("properties", JSONObject().apply {
                put("programName", JSONObject().put("type", "STRING").put("description", "Название программы (напр. PPL 3 дня или Домашний сплит)"))
                put("description", JSONObject().put("type", "STRING").put("description", "Краткое описание программы и инвентаря"))
                put("days", JSONObject().apply {
                    put("type", "ARRAY")
                    put("items", templateToolDeclaration().getJSONObject("parameters"))
                })
            })
            put("required", JSONArray().put("programName").put("days"))
        })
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
                            put("weightKg", JSONObject().put("type", "NUMBER").put("description", "Целевой рабочий вес в кг (если пользователь указал вес или просит прогрессию)"))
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

        private val FENCED_BLOCK_REGEX = Regex("```(?:json)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)

        fun parseProposal(args: JSONObject): AiTemplateProposal? {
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
                            restSeconds = o.optInt("restSeconds", 90).coerceIn(30, 300),
                            weightKg = o.optDouble("weightKg", 0.0).let {
                                if (it.isNaN() || it.isInfinite()) 0.0 else it.coerceIn(0.0, 500.0)
                            }
                        )
                    )
                }
            }
            return if (list.isEmpty()) null else AiTemplateProposal(name, desc, list)
        }

        fun parseProgramProposal(args: JSONObject): AiProgramProposal? {
            val progName = args.optString("programName").ifBlank { args.optString("name") }.ifBlank { "Программа от ИИ" }
            val desc = args.optString("description", "Программа от ИИ-тренера")
            val daysArr = args.optJSONArray("days") ?: return null
            val days = buildList {
                for (i in 0 until daysArr.length()) {
                    val dayObj = daysArr.optJSONObject(i) ?: continue
                    parseProposal(dayObj)?.let { add(it) }
                }
            }
            return if (days.isEmpty()) null else AiProgramProposal(progName, desc, days)
        }

        fun containsRawJsonDraft(text: String): Boolean {
            if (text.contains("```json", ignoreCase = true)) return true
            if (text.contains("\"programName\"") || text.contains("\"exercises\"")) return true
            return false
        }

        fun extractProposalFromText(rawText: String): ExtractedAiReply {
            var proposalJson: String? = null
            var isProgram = false
            var working = rawText

            val fencedMatches = FENCED_BLOCK_REGEX.findAll(rawText).toList()
            val strippedRanges = mutableListOf<IntRange>()
            for (m in fencedMatches) {
                val inner = m.groupValues[1].trim()
                val parsedObj = runCatching { JSONObject(inner) }.getOrNull() ?: continue
                val prog = if (parsedObj.has("days")) parseProgramProposal(parsedObj) else null
                val tpl = if (prog == null && parsedObj.has("exercises")) parseProposal(parsedObj) else null
                if (prog != null || tpl != null) {
                    strippedRanges.add(m.range)
                    if (proposalJson == null) {
                        if (prog != null) {
                            proposalJson = prog.toJson()
                            isProgram = true
                        } else if (tpl != null) {
                            proposalJson = tpl.toJson()
                        }
                    }
                }
            }

            if (strippedRanges.isNotEmpty()) {
                val sb = StringBuilder()
                var cursor = 0
                for (r in strippedRanges) {
                    if (r.first > cursor) sb.append(rawText.substring(cursor, r.first))
                    cursor = r.last + 1
                }
                if (cursor < rawText.length) sb.append(rawText.substring(cursor))
                working = sb.toString()
            } else if (rawText.contains("\"days\"") || rawText.contains("\"exercises\"")) {
                val objRange = findBalancedJsonObject(rawText)
                if (objRange != null) {
                    val jsonStr = rawText.substring(objRange.first, objRange.last + 1)
                    val parsedObj = runCatching { JSONObject(jsonStr) }.getOrNull()
                    if (parsedObj != null) {
                        val prog = if (parsedObj.has("days")) parseProgramProposal(parsedObj) else null
                        val tpl = if (prog == null && parsedObj.has("exercises")) parseProposal(parsedObj) else null
                        if (prog != null || tpl != null) {
                            proposalJson = prog?.toJson() ?: tpl?.toJson()
                            isProgram = prog != null
                            working = (rawText.substring(0, objRange.first) + rawText.substring(objRange.last + 1))
                        }
                    }
                }
            }

            // Also strip any dangling fence if JSON extraction succeeded
            if (proposalJson != null) {
                working = working
                    .replace(Regex("```json\\s*", RegexOption.IGNORE_CASE), "")
                    .replace("```", "")
            }

            val normalized = working
                .replace(Regex("\\n{3,}"), "\n\n")
                .trim()

            val isDanglingIntro = normalized.isBlank() || (
                proposalJson != null && normalized.length < 48 &&
                    (normalized.endsWith(":") || normalized.contains("json", ignoreCase = true))
                )

            val finalText = when {
                isDanglingIntro && isProgram -> "Собрал программу под твои цели — нажми кнопку ниже, чтобы сохранить её в «Тренировки»."
                isDanglingIntro && proposalJson != null -> "Собрал тренировку — нажми «Применить план» ниже."
                else -> normalized
            }
            return ExtractedAiReply(cleanText = finalText, proposalJson = proposalJson)
        }

        private fun findBalancedJsonObject(text: String): IntRange? {
            var idx = text.indexOf('{')
            while (idx >= 0) {
                var depth = 0
                var inStr = false
                var esc = false
                for (i in idx until text.length) {
                    val ch = text[i]
                    if (esc) {
                        esc = false
                        continue
                    }
                    if (ch == '\\' && inStr) {
                        esc = true
                        continue
                    }
                    if (ch == '"') {
                        inStr = !inStr
                        continue
                    }
                    if (!inStr) {
                        if (ch == '{') depth++
                        else if (ch == '}') {
                            depth--
                            if (depth == 0) {
                                val candidate = text.substring(idx, i + 1)
                                if (candidate.contains("\"days\"") || candidate.contains("\"exercises\"")) {
                                    return idx..i
                                }
                                break
                            }
                        }
                    }
                }
                idx = text.indexOf('{', idx + 1)
            }
            return null
        }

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
