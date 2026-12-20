package com.englishcoach.ai.ui.tutor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.englishcoach.ai.AppContainer
import com.englishcoach.ai.ai.AiLimitException
import com.englishcoach.ai.ai.SpeechToText
import com.englishcoach.ai.ai.TutorResponse
import com.englishcoach.ai.ai.TutorTurn
import com.englishcoach.ai.domain.content.Categories
import com.englishcoach.ai.domain.model.Level
import com.englishcoach.ai.domain.model.RoleplayScenario
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class ChatItem(
    val id: String = UUID.randomUUID().toString(),
    val fromLearner: Boolean,
    val text: String,
    val response: TutorResponse? = null,
    val mistakeId: Long? = null,
)

data class TutorUiState(
    val items: List<ChatItem> = emptyList(),
    val recording: Boolean = false,
    val partial: String = "",
    val elapsedMs: Long = 0,
    val level: Float = 0f,
    val busy: Boolean = false,
    val busyLabel: String = "",
    val error: String? = null,
    val limitReached: Boolean = false,
    val finished: Boolean = false,
)

/**
 * AI speaking tutor, fully on the phone: Android speech recognition → on-device
 * LLM (or the basic coach) → Android text-to-speech. Mistakes are saved for revision.
 */
class TutorViewModel(
    private val c: AppContainer,
    val mode: String,
    val scenario: RoleplayScenario?,
    val lessonId: String?,
) : ViewModel() {

    private val conversationId = UUID.randomUUID().toString()
    private var tickJob: Job? = null
    private var recordStart = 0L
    private val _state = MutableStateFlow(TutorUiState())
    val state: StateFlow<TutorUiState> = _state.asStateFlow()

    var category: String = scenario?.let { s -> Categories.all.firstOrNull { c -> c.roleplays.any { it.id == s.id } }?.slug } ?: "daily-life"
        private set
    var level: Level = Level.BEGINNER
        private set

    init {
        c.tutor.warmUp()
        viewModelScope.launch {
            val s = c.settings.current()
            if (scenario == null) category = s.category
            val premium = c.billing.isPremium.value
            level = Level.fromSlug(s.level).let { if (!premium) Level.BEGINNER else it }
            val opening = scenario?.opening
                ?: "Hi! I'm your English tutor. Tell me about your day, or ask me anything about English."
            _state.update { it.copy(items = listOf(ChatItem(fromLearner = false, text = opening))) }
            c.speech.speak(opening)
        }
    }

    fun setTopic(category: String, level: Level) { this.category = category; this.level = level }

    fun startRecording() {
        if (_state.value.recording || _state.value.busy) return
        try { c.tutor.ensureAllowance() } catch (e: AiLimitException) {
            _state.update { it.copy(error = e.message, limitReached = true) }; return
        }
        c.speech.stop()
        recordStart = System.currentTimeMillis()
        _state.update { it.copy(recording = true, error = null, partial = "", elapsedMs = 0) }
        tickJob = viewModelScope.launch {
            while (_state.value.recording) {
                val elapsed = System.currentTimeMillis() - recordStart
                _state.update { it.copy(elapsedMs = elapsed) }
                if (elapsed > MAX_TURN_MS) stopRecording()
                delay(100)
            }
        }
        c.tutor.speech.start(object : SpeechToText.Listener {
            override fun onPartial(text: String) = _state.update { it.copy(partial = text) }
            override fun onLevel(level: Float) = _state.update { it.copy(level = level) }
            override fun onResult(text: String, seconds: Double) {
                tickJob?.cancel()
                _state.update { it.copy(recording = false, level = 0f, partial = "") }
                if (text.isBlank()) _state.update { it.copy(error = "I couldn't hear any speech. Please try again.") }
                else sendText(text, seconds.coerceAtLeast(1.0))
            }
            override fun onError(message: String) {
                tickJob?.cancel()
                _state.update { it.copy(recording = false, level = 0f, partial = "", error = message) }
            }
        })
    }

    fun stopRecording() {
        if (!_state.value.recording) return
        c.tutor.speech.stop() // final result arrives in onResult
    }

    fun sendText(text: String, speechSeconds: Double = 0.0) {
        val clean = text.trim().take(1500)
        if (clean.isEmpty()) return
        val learnerItem = ChatItem(fromLearner = true, text = clean)
        val history = _state.value.items.drop(1).map { it.fromLearner to it.text }
        _state.update { it.copy(items = it.items + learnerItem, busy = true, busyLabel = "Tutor is thinking…", error = null) }
        viewModelScope.launch {
            try {
                val followUps = (scenario?.hints?.map { "Now: ${it.lowercase()}." }.orEmpty()) +
                    Categories.bySlug(category).speakingPrompts[level].orEmpty()
                val r = c.tutor.reply(
                    TutorTurn(
                        conversationHistory = history, message = clean, category = category, level = level.slug,
                        scenario = scenario?.let { "${it.title}. The learner is the ${it.learnerRole}; you are the ${it.tutorRole}." },
                        followUps = followUps, speechSeconds = speechSeconds,
                    )
                )
                var mistakeId: Long? = null
                val corrected = r.correction
                if (!r.isCorrect && !corrected.isNullOrBlank() && !corrected.equals(clean, ignoreCase = true)) {
                    mistakeId = c.learning.saveMistake(clean, corrected, r.explanation.orEmpty(), r.naturalAlternative.orEmpty(), r.mistakeTags)
                }
                c.learning.saveTurn(conversationId, "learner", clean, corrected, r.explanation)
                c.learning.saveTurn(conversationId, "tutor", r.answer)
                c.learning.logActivity(false)
                val tutorText = listOfNotNull(r.answer.ifBlank { null }, r.nextQuestion?.takeIf { q -> q.isNotBlank() && !r.answer.contains(q) }).joinToString("\n\n")
                _state.update { s ->
                    s.copy(
                        items = s.items.map { if (it.id == learnerItem.id) it.copy(response = r, mistakeId = mistakeId) else it } +
                            ChatItem(fromLearner = false, text = tutorText),
                        busy = false,
                    )
                }
                c.speech.speak(tutorText.replace("\n\n", " "))
            } catch (e: AiLimitException) {
                _state.update { it.copy(busy = false, error = e.message, limitReached = true) }
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, error = "Something went wrong: ${e.message}") }
            }
        }
    }

    fun replay(text: String) = c.speech.speak(text)

    fun stopAudio() = c.speech.stop()

    fun finish() {
        _state.update { it.copy(finished = true) }
        c.speech.stop()
        c.tutor.speech.cancel()
    }

    fun clearError() = _state.update { it.copy(error = null) }

    override fun onCleared() {
        c.tutor.speech.cancel()
        c.speech.stop()
    }

    companion object { const val MAX_TURN_MS = 45_000L }
}
