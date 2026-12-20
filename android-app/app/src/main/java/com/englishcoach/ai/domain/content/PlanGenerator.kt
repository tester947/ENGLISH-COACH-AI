package com.englishcoach.ai.domain.content

import com.englishcoach.ai.domain.model.*
import kotlin.random.Random

/**
 * Generates a learning plan from category + level + duration (blueprint section 7).
 * Plans share the grammar and vocabulary libraries but use category-specific
 * scenarios, dialogues, roleplays and prompts. Generation is deterministic, so the
 * same plan always produces the same lessons (progress stays valid across restarts).
 */
object PlanGenerator {

    data class Theme(val range: IntRange, val title: String, val objective: String)

    private val themes30 = listOf(
        Theme(1..5, "Foundation and introductions", "Introduce yourself in 5–8 sentences"),
        Theme(6..10, "Vocabulary and sentence formation", "Use new words in original sentences"),
        Theme(11..15, "Grammar and tenses", "Correct common tense errors"),
        Theme(16..20, "Listening and pronunciation", "Understand short dialogues and repeat phrases"),
        Theme(21..25, "Category conversations", "Complete category roleplays"),
        Theme(26..29, "Speaking challenges and revision", "Answer open questions and revisit mistakes"),
        Theme(30..30, "Final assessment", "Compare baseline and final performance"),
    )

    private val themes45 = listOf(
        Theme(1..5, "Foundation and baseline", "Build confidence with core sentences"),
        Theme(6..10, "Vocabulary expansion", "Learn and use new category words"),
        Theme(11..15, "Grammar and sentence accuracy", "Form accurate sentences"),
        Theme(16..20, "Listening and pronunciation", "Understand dialogues and repeat phrases clearly"),
        Theme(21..25, "Everyday conversations", "Hold short everyday conversations"),
        Theme(26..30, "Selected category practice", "Practise your category scenarios"),
        Theme(31..35, "Real-world roleplay", "Handle realistic roleplays"),
        Theme(36..40, "Advanced communication", "Express opinions and handle difficult moments"),
        Theme(41..44, "Mock speaking tests and revision", "Answer test questions and fix repeated mistakes"),
        Theme(45..45, "Final assessment and progress report", "Compare baseline and final performance"),
    )

    fun planKey(category: String, level: Level, duration: PlanDuration) =
        "$category-${level.slug}-${duration.days}"

    fun themes(duration: PlanDuration) = if (duration == PlanDuration.D45) themes45 else themes30

    fun themeFor(duration: PlanDuration, day: Int): Theme =
        themes(duration).first { day in it.range }

    fun lesson(categorySlug: String, level: Level, duration: PlanDuration, day: Int): DailyLesson {
        val category = Categories.bySlug(categorySlug)
        val key = planKey(categorySlug, level, duration)
        val rnd = Random(key.hashCode() * 31 + day)
        val theme = themeFor(duration, day)
        val isFinal = day == duration.days

        // ---- Vocabulary: category words at the learner's level first, then other categories.
        val levelsUpTo = Level.entries.filter { it.ordinal <= level.ordinal }
        val ownWords = category.vocabulary.filter { it.level in levelsUpTo }
            .sortedByDescending { it.level.ordinal }
        val otherWords = Categories.all.filter { it.slug != categorySlug }
            .flatMap { c -> c.vocabulary.filter { it.level == level } }
        val wordPool = (ownWords + otherWords).distinctBy { it.word }
        val start = ((day - 1) * 5) % wordPool.size
        val vocab = (0 until 5).map { wordPool[(start + it) % wordPool.size] }

        // ---- Grammar: current level rules, plus review of lower levels.
        val grammarPool = Grammar.forLevel(level) + Grammar.all.filter { it.level.ordinal < level.ordinal }
        val grammarFocus = theme.title.contains("Grammar", ignoreCase = true)
        val grammarCandidates = if (grammarFocus) grammarPool.filter { it.tag == "tense" }.ifEmpty { grammarPool } else grammarPool
        val grammar = grammarCandidates[(day - 1) % grammarCandidates.size]

        // ---- Listening: own category dialogue on category days, otherwise any dialogue at level.
        val ownDialogues = category.dialogues.filter { it.level == level }.ifEmpty { category.dialogues }
        val levelDialogues = Categories.all.flatMap { it.dialogues }.filter { it.level == level }
        val categoryDay = theme.title.contains("category", true) || theme.title.contains("roleplay", true) || day % 3 == 1
        val listening = if (categoryDay) ownDialogues[rnd.nextInt(ownDialogues.size)]
        else levelDialogues[(day + key.length) % levelDialogues.size]

        // ---- Speaking and roleplay.
        val prompts = category.speakingPrompts[level].orEmpty().ifEmpty { listOf("Talk about your day.") }
        val speakingTask = when {
            day in 1..5 -> "Introduce yourself in 5–8 sentences and connect it to ${category.title.lowercase()}."
            isFinal -> "Final speaking task: ${prompts.last()}"
            else -> prompts[(day - 1) % prompts.size]
        }
        val roleplays = category.roleplays.filter { it.level.ordinal <= level.ordinal }.ifEmpty { category.roleplays }
        val roleplay = roleplays[(day - 1) % roleplays.size]

        // ---- Daily test: 5 questions (10 for the final assessment).
        val test = buildTest(vocab, grammar, listening, wordPool, rnd, if (isFinal) 10 else 5, level)

        return DailyLesson(
            id = "$key-day-${day.toString().padStart(2, '0')}",
            planKey = key,
            day = day,
            theme = theme.title,
            objective = theme.objective,
            vocabulary = vocab,
            grammar = grammar,
            listening = listening,
            speakingTask = speakingTask,
            roleplay = roleplay,
            test = test,
            isFinalAssessment = isFinal,
        )
    }

    private fun buildTest(
        vocab: List<VocabWord>,
        grammar: GrammarRule,
        listening: ListeningItem,
        wordPool: List<VocabWord>,
        rnd: Random,
        count: Int,
        level: Level,
    ): List<QuizQuestion> {
        val questions = mutableListOf<QuizQuestion>()
        vocab.shuffled(rnd).take(2).forEach { questions += vocabQuestion(it, wordPool, rnd) }
        questions += grammar.exercises.shuffled(rnd).take(2)
        val lq = listening.questions.first()
        questions += lq.copy(audioText = listening.lines.joinToString(" ") { it.text })
        if (count > 5) {
            // Final assessment: add more grammar and vocabulary from across the level.
            val extraGrammar = (Grammar.forLevel(level) - grammar).flatMap { it.exercises }.shuffled(rnd).take(3)
            questions += extraGrammar
            wordPool.shuffled(rnd).take(2).forEach { questions += vocabQuestion(it, wordPool, rnd) }
        }
        return questions.take(count)
    }

    fun vocabQuestion(word: VocabWord, pool: List<VocabWord>, rnd: Random): QuizQuestion {
        val distractors = pool.filter { it.word != word.word }.shuffled(rnd).take(2).map { it.word }
        val options = (distractors + word.word).shuffled(rnd)
        return QuizQuestion(
            prompt = "Which word or phrase means: \"${word.definition}\"",
            options = options,
            answerIndex = options.indexOf(word.word),
            explanation = "\"${word.word}\" — ${word.example}",
        )
    }

    /** Initial placement assessment (screen 02): grammar, vocabulary and listening. */
    val placementTest: List<Pair<Level, QuizQuestion>> = listOf(
        B to q("She ___ a teacher.", "am", "is", "are", answer = 1),
        B to q("I ___ to work by bus every day.", "goes", "go", "going", answer = 1),
        B to q("Choose the opposite of 'hot'.", "cold", "warm", "big", answer = 0),
        B to q("Listen: what does the speaker want?", "A ticket", "A coffee", "A taxi", answer = 1,
            audio = "Hello. Can I have a coffee, please?"),
        I to q("I have lived here ___ 2018.", "for", "since", "from", answer = 1),
        I to q("___ you send me the report, please?", "Could", "Must", "Shall", answer = 0),
        I to q("'Run out of' means…", "to have no more", "to exercise", "to escape", answer = 0),
        I to q("Listen: why is the train late?", "Bad weather", "A signal problem", "No driver", answer = 1,
            audio = "Attention please. The 9:15 train to Mumbai is delayed by twenty minutes due to a signal problem."),
        A to q("If I ___ known, I would have helped.", "have", "had", "would", answer = 1),
        A to q("The results ___ next week.", "will announce", "will be announced", "announce", answer = 1),
        A to q("Which is the most diplomatic?", "That's wrong.", "I see your point; however, I have a concern.", "No way.", answer = 1),
        A to q("Listen: what does the manager propose?", "Cancel the project", "Extend the deadline by a week", "Hire more staff", answer = 1,
            audio = "Given the scope changes, I'd propose we extend the deadline by one week rather than compromise on quality."),
    )

    fun recommendLevel(correctByLevel: Map<Level, Int>): Level {
        val b = correctByLevel[Level.BEGINNER] ?: 0
        val i = correctByLevel[Level.INTERMEDIATE] ?: 0
        val a = correctByLevel[Level.ADVANCED] ?: 0
        return when {
            b >= 3 && i >= 3 && a >= 3 -> Level.ADVANCED
            b >= 3 && i >= 2 -> Level.INTERMEDIATE
            else -> Level.BEGINNER
        }
    }
}
