package com.englishcoach.ai.domain.model

enum class Level(val slug: String, val title: String, val description: String) {
    BEGINNER("beginner", "Beginner", "Build simple sentences and handle familiar situations"),
    INTERMEDIATE("intermediate", "Intermediate", "Maintain everyday conversations with fewer pauses"),
    ADVANCED("advanced", "Advanced", "Communicate fluently and professionally");

    companion object {
        fun fromSlug(slug: String?): Level = entries.firstOrNull { it.slug == slug } ?: BEGINNER
    }
}

enum class PlanDuration(val days: Int, val title: String) {
    D30(30, "30-day plan"), D45(45, "45-day plan");

    companion object {
        fun fromDays(days: Int): PlanDuration = if (days == 45) D45 else D30
    }
}

data class VocabWord(
    val word: String,
    val definition: String,
    val example: String,
    val phonetic: String,
    val level: Level,
)

data class GrammarRule(
    val id: String,
    val title: String,
    val rule: String,
    val examples: List<String>,
    val exercises: List<QuizQuestion>,
    val level: Level,
    val tag: String,
)

data class DialogueLine(val speaker: String, val text: String)

data class ListeningItem(
    val id: String,
    val title: String,
    val lines: List<DialogueLine>,
    val questions: List<QuizQuestion>,
    val level: Level,
)

data class RoleplayScenario(
    val id: String,
    val title: String,
    val learnerRole: String,
    val tutorRole: String,
    val opening: String,
    val hints: List<String>,
    val level: Level,
)

data class QuizQuestion(
    val prompt: String,
    val options: List<String>,
    val answerIndex: Int,
    val explanation: String = "",
    /** Optional text that is spoken aloud (listening question). */
    val audioText: String? = null,
)

data class Category(
    val slug: String,
    val title: String,
    val description: String,
    val scenarios: List<String>,
    val isStarter: Boolean,
    val vocabulary: List<VocabWord>,
    val dialogues: List<ListeningItem>,
    val roleplays: List<RoleplayScenario>,
    val speakingPrompts: Map<Level, List<String>>,
)

enum class Activity(val title: String, val minutes: Int) {
    VOCABULARY("Vocabulary", 3),
    GRAMMAR("Grammar", 4),
    LISTENING("Listening", 3),
    SPEAKING("AI speaking", 7),
    TEST("Daily test", 3),
}

data class DailyLesson(
    val id: String,
    val planKey: String,
    val day: Int,
    val theme: String,
    val objective: String,
    val vocabulary: List<VocabWord>,
    val grammar: GrammarRule,
    val listening: ListeningItem,
    val speakingTask: String,
    val roleplay: RoleplayScenario,
    val test: List<QuizQuestion>,
    val isFinalAssessment: Boolean,
)

data class Entitlement(
    val isPremium: Boolean,
    val state: String,
    val checkedAt: Long,
) {
    companion object {
        val FREE = Entitlement(false, "none", 0)
    }
}

/** Access rules from blueprint section 2.3. */
object AccessPolicy {
    const val FREE_PLAN_PREVIEW_DAYS = 7
    const val FREE_AI_MINUTES = 5
    const val PREMIUM_AI_MINUTES = 30

    fun canUseCategory(category: Category, premium: Boolean) = premium || category.isStarter
    fun canUseLevel(level: Level, premium: Boolean) = premium || level == Level.BEGINNER
    fun canUseDuration(d: PlanDuration, premium: Boolean) = premium || d == PlanDuration.D30
    fun canOpenDay(day: Int, premium: Boolean) = premium || day <= FREE_PLAN_PREVIEW_DAYS
}
