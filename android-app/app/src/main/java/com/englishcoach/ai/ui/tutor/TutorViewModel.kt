package com.englishcoach.ai.ui.tutor

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.englishcoach.ai.AppContainer
import com.englishcoach.ai.audio.WavRecorder
import com.englishcoach.ai.data.remote.AiException
import com.englishcoach.ai.data.remote.ChatRequest
import com.englishcoach.ai.data.remote.TutorResponse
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
import java.io.File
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
    val elapsedMs: Long = 0,
    val level: Float = 0f,
    val busy: Boolean = false,
    val busyLabel: String = "",
    val error: String? = null,
    val limitReached: Boolean = false,
    val finished: Boolean = false,
)

/**
 * AI speaking tutor (blueprint 8.1): record a short turn → PC transcribes with
 * whisper.cpp → Qwen replies with one correction + one follow-up question →
 * Piper voice (or on-device TTS) → mistakes saved for revision.
 */
class TutorViewModel(
    private val c: AppContainer,
    private val appContext: Context,
    val mode: String,
    val scenario: RoleplayScenario?,
    val lessonId: String?,
) : ViewModel() {

    private val conversationId = UUID.randomUUID().toString()
    private val recorder = WavRecorder()
    private var tickJob: Job? = null
    private val _state = MutableStateFlow(TutorUiState())
    val state: StateFlow<TutorUiState> = _state.asStateFlow()

    var category: String = scenario?.let { s -> Categories.all.firstOrNull { c -> c.roleplays.any { it.id == s.id } }?.slug } ?: "daily-life"
        private set
    var level: Level = Level.BEGINNER
        private set

    init {
        viewModelScope.launch {
            val s = c.settings.current()
            if (scenario == null) category = s.category
            val premium = c.billing.isPremium.value
            level = Level.fromSlug(s.level).let { if (!premium) Level.BEGINNER else it }
            val opening = scenario?.opening
                ?: "Hi! I'm your English tutor. Tell me about your day, or ask me anything about English."
            _state.update { it.copy(items = listOf(ChatItem(fromLearner = false, text = opening))) }
            speak(opening, allowPc = false)
        }
    }

    fun setTopic(category: String, level: Level) { this.category = category; this.level = level }

    fun startRecording() {
        if (_state.value.recording || _state.value.busy) return
        c.speech.stop()
        val file = File(appContext.cacheDir, "turn.wav")
        try {
            recorder.start(file, viewModelScope, onAutoStop = { stopRecording() })
        } catch (e: Exception) {
            _state.update { it.copy(error = "Microphone unavailable: ${e.message}") }
            return
        }
        _state.update { it.copy(recording = true, error = null, elapsedMs = 0) }
        tickJob = viewModelScope.launch {
            while (recorder.isRecording) {
                _state.update { it.copy(elapsedMs = recorder.elapsedMs, level = recorder.level) }
                delay(100)
            }
        }
    }

    fun stopRecording() {
        if (!_state.value.recording) return
        viewModelScope.launch {
            recorder.stop()
            tickJob?.cancel()
            val file = File(appContext.cacheDir, "turn.wav")
            val ms = _state.value.elapsedMs
            _state.update { it.copy(recording = false, level = 0f) }
            if (ms < 700) {
                file.delete()
                _state.update { it.copy(error = "That was very short. Hold the mic and speak a full sentence.") }
                return@launch
            }
            _state.update { it.copy(busy = true, busyLabel = "Transcribing on your PC…") }
            try {
                val t = c.ai.transcribe(file)
                c.connection.updateUsageRemaining(t.usageSecondsRemaining)
                if (t.text.isBlank()) {
                    _state.update { it.copy(busy = false, error = "I couldn't hear any speech. Please try again closer to the mic.") }
                } else {
                    sendText(t.text, t.durationSeconds)
                }
            } catch (e: Exception) {
                handleError(e)
            } finally {
                file.delete() // never keep raw audio
            }
        }
    }

    fun sendText(text: String, audioSeconds: Double = 0.0) {
        val clean = text.trim().take(1500)
        if (clean.isEmpty()) return
        val learnerItem = ChatItem(fromLearner = true, text = clean)
        _state.update { it.copy(items = it.items + learnerItem, busy = true, busyLabel = "Tutor is thinking…", error = null) }
        viewModelScope.launch {
            try {
                val r = c.ai.chat(
                    ChatRequest(
                        conversationId = conversationId, category = category, level = level.slug,
                        lessonId = lessonId, message = clean,
                        mode = if (scenario != null) "roleplay" else "tutor",
                        scenario = scenario?.let { "${it.title}. Learner is the ${it.learnerRole}; you are the ${it.tutorRole}." },
                        audioSeconds = audioSeconds,
                    )
                )
                c.connection.updateUsageRemaining(r.usageSecondsRemaining)
                var mistakeId: Long? = null
                val corrected = r.correction
                if (!r.isCorrect && !corrected.isNullOrBlank() && !corrected.equals(clean, ignoreCase = true)) {
                    mistakeId = c.learning.saveMistake(clean, corrected, r.explanation.orEmpty(), r.naturalAlternative.orEmpty(), r.mistakeTags)
                }
                c.learning.saveTurn(conversationId, "learner", clean, corrected, r.explanation)
                c.learning.saveTurn(conversationId, "tutor", r.answer)
                c.learning.logActivity(false)
                _state.update { s ->
                    s.copy(
                        items = s.items.map { if (it.id == learnerItem.id) it.copy(response = r, mistakeId = mistakeId) else it } +
                            ChatItem(fromLearner = false, text = listOfNotNull(r.answer.ifBlank { null }, r.nextQuestion?.takeIf { q -> !r.answer.contains(q) }).joinToString("\n\n")),
                        busy = false,
                    )
                }
                speak(listOfNotNull(r.answer, r.nextQuestion?.takeIf { q -> !r.answer.contains(q) }).joinToString(" "), allowPc = true)
            } catch (e: Exception) {
                handleError(e)
            }
        }
    }

    private fun handleError(e: Exception) {
        val code = (e as? AiException)?.code ?: 0
        val msg = when (code) {
            429 -> "You've used today's AI speaking allowance. Lessons, quizzes and vocabulary are still available."
            401, 403 -> "This phone is no longer paired with your PC. Pair again in Profile → Local PC pairing."
            413 -> "That recording was too long. Keep each turn under 30 seconds."
            else -> e.message?.takeIf { it.isNotBlank() && e is AiException }
                ?: "Local AI unavailable. Make sure your PC is on and connected to the same Wi-Fi."
        }
        _state.update { it.copy(busy = false, recording = false, error = msg, limitReached = code == 429) }
        viewModelScope.launch { c.connection.refreshPc() }
    }

    fun replay(text: String) = speak(text, allowPc = true)

    private fun speak(text: String, allowPc: Boolean) {
        viewModelScope.launch {
            val usePc = allowPc && c.settings.current().tutorVoiceFromPc &&
                c.connection.pc.value.health?.models?.get("tts") == "ready"
            if (usePc) {
                try {
                    val f = c.ai.speak(text, File(appContext.cacheDir, "tutor.wav"))
                    c.speech.playFile(f)
                    return@launch
                } catch (_: Exception) { /* fall back to on-device voice */ }
            }
            c.speech.speak(text)
        }
    }

    fun stopAudio() = c.speech.stop()

    fun finish() {
        _state.update { it.copy(finished = true) }
        c.speech.stop()
    }

    fun clearError() = _state.update { it.copy(error = null) }

    override fun onCleared() {
        recorder.cancel()
        c.speech.stop()
    }
}
