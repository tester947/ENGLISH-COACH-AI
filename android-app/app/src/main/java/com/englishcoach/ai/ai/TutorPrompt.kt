package com.englishcoach.ai.ai

import kotlinx.serialization.json.*

/** Prompt and robust output parsing for the on-device tutor. */
object TutorPrompt {

    private val levelGuide = mapOf(
        "beginner" to "Use short, simple sentences and common words.",
        "intermediate" to "Use natural everyday English.",
        "advanced" to "Use rich, professional English and point out nuance.",
    )

    fun system(level: String, categoryTitle: String, scenario: String?): String = buildString {
        append("You are a kind English tutor in a speaking practice app. Use English only.\n")
        append("Learner level: $level. ${levelGuide[level] ?: levelGuide.getValue("beginner")}\n")
        append("Topic: $categoryTitle.\n")
        if (scenario != null) append("Roleplay: $scenario Stay in character.\n")
        append(
            """
            For each learner message:
            1. If it has a grammar or word-choice mistake, correct the most important one.
            2. Explain why in one short sentence.
            3. Continue with exactly one follow-up question.
            Keep "answer" under 50 words.
            Reply with JSON only, no other text:
            {"is_correct": true or false, "correction": "learner sentence corrected", "explanation": "why", "natural_alternative": "how a fluent speaker says it", "answer": "your friendly reply ending with the question", "next_question": "the question", "mistake_tags": ["tense"]}
            Allowed tags: tense, article, preposition, word-order, vocabulary, agreement, plural, pronoun, naturalness.
            """.trimIndent()
        )
    }

    fun parse(raw: String, learner: String): TutorResponse? {
        val cleaned = raw.replace(Regex("(?s)<think>.*?</think>"), "").replace("```json", "").replace("```", "").trim()
        val start = cleaned.indexOf('{')
        val end = cleaned.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val obj = runCatching { Json { isLenient = true }.parseToJsonElement(cleaned.substring(start, end + 1)).jsonObject }.getOrNull() ?: return null
        fun str(k: String) = (obj[k] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        val correction = str("correction").ifBlank { learner }
        var isCorrect = (obj["is_correct"] as? JsonPrimitive)?.booleanOrNull ?: true
        if (normalize(correction) == normalize(learner)) isCorrect = true
        val answer = str("answer")
        if (answer.isBlank()) return null
        return TutorResponse(
            answer = answer.take(600),
            correction = correction,
            explanation = if (isCorrect) "" else str("explanation"),
            naturalAlternative = str("natural_alternative"),
            nextQuestion = str("next_question"),
            mistakeTags = (obj["mistake_tags"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.lowercase()?.take(20) }?.take(3).orEmpty(),
            isCorrect = isCorrect,
            source = "model",
        )
    }

    fun normalize(s: String) = s.lowercase().replace(Regex("[^a-z0-9' ]"), "").replace(Regex("\\s+"), " ").trim()
}
