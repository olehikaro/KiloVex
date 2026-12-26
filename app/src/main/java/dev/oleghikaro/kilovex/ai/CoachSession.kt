package dev.oleghikaro.kilovex.ai

import dev.oleghikaro.kilovex.data.ChatMessageEntity
import dev.oleghikaro.kilovex.data.KiloVexDatabase
import dev.oleghikaro.kilovex.data.SecurePrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Runs AI requests in the application scope, so the answer keeps arriving and gets saved
 * even if the user leaves the coach tab.
 */
class CoachSession(
    private val db: KiloVexDatabase,
    private val prefs: SecurePrefs,
    private val gemini: GeminiClient,
    private val scope: CoroutineScope
) {
    data class State(val isStreaming: Boolean = false, val text: String = "")

    /** [closed] guarantees that exactly one of "finished" / "stopped" writes the reply. */
    private class Run(val closed: AtomicBoolean = AtomicBoolean(false), var job: Job? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    @Volatile
    private var current: Run? = null

    fun send(text: String, imageUri: String?) {
        if (_state.value.isStreaming) return
        val run = Run()
        current = run
        _state.value = State(isStreaming = true)
        run.job = scope.launch {
            var reply = ""
            var proposalJson: String? = null
            var error: String? = null
            try {
                val history = db.chatDao().getAll().filterNot { it.role == "model" && it.text.startsWith(ERROR_MARK) }
                db.chatDao().insert(
                    ChatMessageEntity(role = "user", text = text, timestamp = System.currentTimeMillis(), imageUri = imageUri)
                )
                val summary = ContextBuilder.build(db, prefs.profile.value)
                gemini.streamChat(
                    apiKey = prefs.getApiKey(),
                    contextSummary = summary.text,
                    history = history,
                    userText = text,
                    imageUri = imageUri
                ).collect { ev ->
                    when (ev) {
                        is GeminiStreamEvent.TextDelta -> {
                            reply += ev.text
                            if (!run.closed.get()) _state.value = State(isStreaming = true, text = reply)
                        }
                        is GeminiStreamEvent.ProposedTemplate -> proposalJson = ev.proposal.toJson()
                        is GeminiStreamEvent.ProposedProgram -> proposalJson = ev.program.toJson()
                        is GeminiStreamEvent.Error -> error = ev.message
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.localizedMessage ?: "неизвестная ошибка"
            }
            if (run.closed.compareAndSet(false, true)) {
                db.chatDao().insert(buildReply(reply, proposalJson, error))
                _state.value = State()
            }
        }
    }

    /** Stops the answer; what has already been written stays in the chat. */
    fun stop() {
        val run = current ?: return
        if (!run.closed.compareAndSet(false, true)) return
        val partial = _state.value.text
        run.job?.cancel()
        _state.value = State()
        if (partial.isNotBlank()) {
            scope.launch { db.chatDao().insert(buildReply(partial, null, null)) }
        }
    }

    /** Stops the answer without saving it (the chat is being cleared). */
    fun discard() {
        val run = current ?: return
        if (run.closed.compareAndSet(false, true)) {
            run.job?.cancel()
            _state.value = State()
        }
    }

    companion object {
        private const val ERROR_MARK = "⚠️"

        fun buildReply(reply: String, proposalJson: String?, error: String?): ChatMessageEntity {
            val extracted = GeminiClient.extractProposalFromText(reply)
            val finalProposal = proposalJson ?: extracted.proposalJson
            val body = extracted.cleanText
            val text = when {
                error != null && body.isNotBlank() -> "$body\n\n$ERROR_MARK $error"
                error != null && finalProposal == null -> "$ERROR_MARK $error"
                body.isNotBlank() -> body
                finalProposal != null -> "Собрал план — нажми кнопку ниже, чтобы сохранить его."
                else -> "Ответ пустой. Попробуй переформулировать запрос."
            }
            return ChatMessageEntity(
                role = "model",
                text = text,
                timestamp = System.currentTimeMillis(),
                proposedTemplateJson = finalProposal
            )
        }
    }
}
