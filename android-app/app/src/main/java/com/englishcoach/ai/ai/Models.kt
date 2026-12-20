package com.englishcoach.ai.ai

import kotlinx.serialization.Serializable

/** Small instruction-tuned models in LiteRT-LM format, free to download (Apache-2.0, not gated). */
data class OnDeviceModel(
    val id: String,
    val title: String,
    val description: String,
    val url: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val minRamGb: Int,
)

object ModelCatalog {
    val QWEN_1_5B = OnDeviceModel(
        id = "qwen2.5-1.5b",
        title = "Standard tutor (Qwen2.5 1.5B)",
        description = "Good corrections, works on most phones with 4 GB+ RAM.",
        url = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
        fileName = "qwen2.5-1.5b-instruct-q8.litertlm",
        sizeBytes = 1_597_922_856L,
        sha256 = "c4a9b7289365ab80fe599b844b77ad253eb3c53fb0e5d963d699146a6f01255e",
        minRamGb = 4,
    )
    val GEMMA4_E2B = OnDeviceModel(
        id = "gemma-4-e2b",
        title = "Advanced tutor (Gemma 4 E2B)",
        description = "More natural explanations. Needs a phone with 8 GB+ RAM.",
        url = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
        fileName = "gemma-4-e2b-it.litertlm",
        sizeBytes = 2_481_831_936L,
        sha256 = "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415",
        minRamGb = 8,
    )
    val all = listOf(QWEN_1_5B, GEMMA4_E2B)
    fun byId(id: String?) = all.firstOrNull { it.id == id }
}

/** Shape of every tutor turn (blueprint 8.2). */
@Serializable
data class TutorResponse(
    val answer: String = "",
    val transcript: String? = null,
    val correction: String? = null,
    val explanation: String? = null,
    val naturalAlternative: String? = null,
    val nextQuestion: String? = null,
    val mistakeTags: List<String> = emptyList(),
    val isCorrect: Boolean = true,
    val usageSecondsRemaining: Int? = null,
    /** "model" when the on-device LLM answered, "basic" for the offline rule-based coach. */
    val source: String = "model",
)

data class WordFeedback(val word: String, val status: String) // ok | unclear | missing

data class EvaluateResponse(val score: Int, val words: List<WordFeedback>, val feedback: String)

class AiLimitException(message: String) : Exception(message)
