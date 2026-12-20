package com.englishcoach.ai.ai

import android.content.Context
import android.util.Log
import com.englishcoach.ai.billing.BillingManager
import com.englishcoach.ai.data.prefs.SettingsStore
import com.englishcoach.ai.domain.content.Categories
import com.englishcoach.ai.domain.model.AccessPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class TutorMode { MODEL, BASIC }
enum class LoadState { IDLE, LOADING, READY, ERROR }

data class AiStatus(
    val mode: TutorMode = TutorMode.BASIC,
    val model: OnDeviceModel? = null,
    val load: LoadState = LoadState.IDLE,
    val loadError: String? = null,
    val speechAvailable: Boolean = true,
    val speechOnDevice: Boolean = false,
    val secondsUsed: Int = 0,
    val secondsLimit: Int = AccessPolicy.FREE_AI_MINUTES * 60,
) {
    val secondsRemaining get() = (secondsLimit - secondsUsed).coerceAtLeast(0)
}

data class TutorTurn(
    val conversationHistory: List<Pair<Boolean, String>>,
    val message: String,
    val category: String,
    val level: String,
    val scenario: String?,
    val followUps: List<String>,
    val speechSeconds: Double,
)

/**
 * Everything AI, on the phone: Android speech recognition, a small on-device LLM
 * (LiteRT-LM) when downloaded, and the offline rule-based coach otherwise.
 * Daily AI allowance (free 5 min, Premium 30 min) is counted here.
 */
class TutorEngine(
    context: Context,
    private val settings: SettingsStore,
    val models: ModelManager,
    private val billing: BillingManager,
    private val scope: CoroutineScope,
) {
    private val tag = "TutorEngine"
    private val llm = OnDeviceLlm(context)
    val speech = SpeechToText(context)
    private val load = MutableStateFlow(LoadState.IDLE to (null as String?))

    /** The model the user picked, if it is fully downloaded. */
    private val activeModel: StateFlow<OnDeviceModel?> = combine(settings.aiModelId, models.statuses) { id, statuses ->
        val chosen = ModelCatalog.byId(id)
        when {
            chosen != null && statuses.any { it.model == chosen && it.state == ModelState.READY } -> chosen
            // Picked nothing yet: use whichever model is downloaded.
            chosen == null -> statuses.firstOrNull { it.state == ModelState.READY }?.model
            else -> null
        }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    val status: StateFlow<AiStatus> = combine(activeModel, load, settings.usageToday, billing.isPremium) { model, l, used, premium ->
        AiStatus(
            mode = if (model != null && l.first != LoadState.ERROR) TutorMode.MODEL else TutorMode.BASIC,
            model = model,
            load = if (model == null) LoadState.IDLE else l.first,
            loadError = l.second,
            speechAvailable = speech.isAvailable,
            speechOnDevice = speech.isOnDevice,
            secondsUsed = used,
            secondsLimit = (if (premium) AccessPolicy.PREMIUM_AI_MINUTES else AccessPolicy.FREE_AI_MINUTES) * 60,
        )
    }.stateIn(scope, SharingStarted.Eagerly, AiStatus())

    init {
        // Reset load state when the model changes.
        scope.launch { activeModel.collect { llm.close(); load.value = LoadState.IDLE to null } }
    }

    /** Loads the model in the background (call when the tutor opens). */
    fun warmUp() {
        val model = activeModel.value ?: return
        if (llm.isLoaded || load.value.first == LoadState.LOADING) return
        scope.launch {
            load.value = LoadState.LOADING to null
            load.value = try {
                llm.load(models.fileFor(model))
                LoadState.READY to null
            } catch (t: Throwable) {
                Log.e(tag, "Model load failed", t)
                LoadState.ERROR to "The AI model couldn't start on this phone (${t.message ?: "error"}). Using the basic coach instead."
            }
        }
    }

    suspend fun release() { llm.close(); load.value = LoadState.IDLE to null }

    fun ensureAllowance() {
        if (status.value.secondsRemaining <= 0) throw AiLimitException("You've used today's AI speaking allowance. Lessons, quizzes and vocabulary are still available.")
    }

    suspend fun reply(turn: TutorTurn): TutorResponse {
        ensureAllowance()
        val cost = if (turn.speechSeconds > 0) turn.speechSeconds.toInt().coerceAtLeast(3) else TEXT_TURN_SECONDS
        val used = settings.addUsage(cost)
        val remaining = (status.value.secondsLimit - used).coerceAtLeast(0)
        val fallback = { BasicCoach.reply(turn.message, turn.followUps, turn.conversationHistory.size / 2) }

        val model = activeModel.value
        val response = if (model != null && load.value.first != LoadState.ERROR) {
            try {
                if (!llm.isLoaded) { load.value = LoadState.LOADING to null; llm.load(models.fileFor(model)); load.value = LoadState.READY to null }
                val title = Categories.bySlug(turn.category).title
                val raw = llm.generate(TutorPrompt.system(turn.level, title, turn.scenario), turn.conversationHistory.takeLast(6), turn.message)
                val parsed = TutorPrompt.parse(raw, turn.message)
                when {
                    parsed != null -> {
                        // If the model says "correct" but a clear rule fires, trust the rule.
                        val rule = BasicCoach.check(turn.message)
                        if (parsed.isCorrect && rule != null) parsed.copy(isCorrect = false, correction = rule.corrected,
                            explanation = rule.explanation, mistakeTags = listOf(rule.tag)) else parsed
                    }
                    raw.isNotBlank() -> fallback().let { basic -> basic.copy(answer = raw.trim().take(500), source = "model") }
                    else -> fallback()
                }
            } catch (t: Throwable) {
                Log.e(tag, "Generation failed", t)
                load.value = LoadState.ERROR to "The AI model stopped working (${t.message}). Using the basic coach."
                fallback()
            }
        } else fallback()
        return response.copy(usageSecondsRemaining = remaining)
    }

    fun evaluate(target: String, transcript: String) = PronunciationEvaluator.evaluate(target, transcript)

    suspend fun chargeSpeech(seconds: Double) { settings.addUsage(seconds.toInt().coerceAtLeast(2)) }

    companion object { const val TEXT_TURN_SECONDS = 10 }
}
