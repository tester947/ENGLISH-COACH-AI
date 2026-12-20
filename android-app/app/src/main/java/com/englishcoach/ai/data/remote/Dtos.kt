package com.englishcoach.ai.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class HealthResponse(
    val status: String = "unknown",
    val version: String = "",
    val models: Map<String, String> = emptyMap(),
)

@Serializable
data class PairConfirmRequest(
    val code: String,
    @SerialName("device_id") val deviceId: String,
    @SerialName("device_name") val deviceName: String,
)

@Serializable
data class PairConfirmResponse(
    val token: String,
    @SerialName("user_id") val userId: Int = 0,
)

@Serializable
data class ChatRequest(
    @SerialName("conversation_id") val conversationId: String,
    val category: String,
    val level: String,
    @SerialName("lesson_id") val lessonId: String? = null,
    val message: String,
    val mode: String = "tutor", // tutor | roleplay
    val scenario: String? = null,
    @SerialName("audio_seconds") val audioSeconds: Double = 0.0,
)

@Serializable
data class TutorResponse(
    val answer: String = "",
    val transcript: String? = null,
    val correction: String? = null,
    val explanation: String? = null,
    @SerialName("natural_alternative") val naturalAlternative: String? = null,
    @SerialName("next_question") val nextQuestion: String? = null,
    @SerialName("mistake_tags") val mistakeTags: List<String> = emptyList(),
    @SerialName("is_correct") val isCorrect: Boolean = true,
    @SerialName("usage_seconds_remaining") val usageSecondsRemaining: Int? = null,
)

@Serializable
data class TranscribeResponse(
    val text: String,
    @SerialName("duration_seconds") val durationSeconds: Double = 0.0,
    @SerialName("usage_seconds_remaining") val usageSecondsRemaining: Int? = null,
)

@Serializable
data class SpeakRequest(val text: String)

@Serializable
data class EvaluateRequest(
    val target: String,
    val transcript: String,
    val level: String = "beginner",
)

@Serializable
data class WordFeedback(val word: String, val status: String) // ok | unclear | missing

@Serializable
data class EvaluateResponse(
    val score: Int,
    val words: List<WordFeedback> = emptyList(),
    val feedback: String = "",
)

@Serializable
data class UsageResponse(
    val date: String = "",
    @SerialName("seconds_used") val secondsUsed: Int = 0,
    @SerialName("seconds_limit") val secondsLimit: Int = 300,
    @SerialName("seconds_remaining") val secondsRemaining: Int = 300,
    val plan: String = "free",
)

@Serializable
data class EntitlementRequest(
    val premium: Boolean,
    @SerialName("product_id") val productId: String,
    @SerialName("purchase_token") val purchaseToken: String?,
    @SerialName("package_name") val packageName: String,
)

@Serializable
data class EntitlementResponse(val premium: Boolean, val verified: Boolean = false)

@Serializable
data class ErrorBody(val detail: String = "")
