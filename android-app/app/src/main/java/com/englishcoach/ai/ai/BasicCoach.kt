package com.englishcoach.ai.ai

/**
 * Offline rule-based coach. Used when no AI model is downloaded (or the phone is too
 * small to run one) and as a safety net when the model's output can't be parsed.
 * It catches the most common learner errors with explicit rules.
 */
object BasicCoach {

    data class Fix(val corrected: String, val explanation: String, val tag: String)

    private val numberWords = "(\\d+|a|one|two|three|four|five|six|seven|eight|nine|ten|many|several|a few)"
    private val irregularPast = mapOf(
        "go" to "went", "come" to "came", "eat" to "ate", "see" to "saw", "take" to "took", "make" to "made",
        "buy" to "bought", "give" to "gave", "write" to "wrote", "have" to "had", "do" to "did", "get" to "got",
        "meet" to "met", "find" to "found", "think" to "thought", "tell" to "told", "say" to "said", "leave" to "left",
        "feel" to "felt", "drink" to "drank", "run" to "ran", "sleep" to "slept", "speak" to "spoke", "teach" to "taught",
    )
    private val pastToBase = irregularPast.entries.associate { (k, v) -> v to k }
    private val thirdPerson = mapOf(
        "go" to "goes", "do" to "does", "have" to "has", "want" to "wants", "like" to "likes", "work" to "works",
        "live" to "lives", "play" to "plays", "watch" to "watches", "need" to "needs", "know" to "knows",
        "make" to "makes", "come" to "comes", "eat" to "eats", "study" to "studies", "speak" to "speaks",
        "teach" to "teaches", "drive" to "drives", "love" to "loves", "get" to "gets", "take" to "takes",
    )
    private val modalsBefore = setOf("can", "will", "did", "does", "should", "would", "could", "must", "to", "may", "might", "doesn't", "didn't", "won't", "can't", "not")
    private val uncountable = mapOf("informations" to "information", "advices" to "advice", "furnitures" to "furniture",
        "luggages" to "luggage", "equipments" to "equipment", "homeworks" to "homework", "knowledges" to "knowledge")
    private val anExceptions = listOf("uni", "use", "usu", "eu", "one", "once", "ur")
    private val anH = listOf("hour", "honest", "honour", "honor", "heir")

    private data class Rule(val regex: Regex, val tag: String, val explanation: String, val replace: (MatchResult) -> String)

    private val rules: List<Rule> = listOf(
        Rule(Regex("\\b(i|we|they|you)\\s+(am|are|'m|'re)\\s+(\\w+ing)\\b(.*?)\\bsince\\s+$numberWords\\s+(years?|months?|weeks?|days?|hours?)", RegexOption.IGNORE_CASE),
            "tense", "For an action that started in the past and continues now, use the present perfect continuous (have been + -ing) and 'for' with a length of time.") { m ->
            "${m.groupValues[1]} have been ${m.groupValues[3]}${m.groupValues[4]}for ${m.groupValues[5]} ${m.groupValues[6]}"
        },
        Rule(Regex("\\b(he|she|it)\\s+(is)\\s+(\\w+ing)\\b(.*?)\\bsince\\s+$numberWords\\s+(years?|months?|weeks?|days?|hours?)", RegexOption.IGNORE_CASE),
            "tense", "For an action that started in the past and continues now, use 'has been + -ing' and 'for' with a length of time.") { m ->
            "${m.groupValues[1]} has been ${m.groupValues[3]}${m.groupValues[4]}for ${m.groupValues[5]} ${m.groupValues[6]}"
        },
        Rule(Regex("\\bsince\\s+$numberWords\\s+(years?|months?|weeks?|days?|hours?)\\b", RegexOption.IGNORE_CASE),
            "preposition", "Use 'for' with a length of time (for two years) and 'since' with a starting point (since 2020).") { m ->
            "for ${m.groupValues[1]} ${m.groupValues[2]}"
        },
        Rule(Regex("\\b(i|we|they|you)\\s+(am|are)\\s+agree\\b", RegexOption.IGNORE_CASE),
            "verb", "'Agree' is a verb, so we don't use 'am/are' before it: I agree.") { m -> "${m.groupValues[1]} agree" },
        Rule(Regex("\\b(\\d+|two|three|four|five|six|seven|eight|nine|ten)\\s+years?\\s+experience\\b", RegexOption.IGNORE_CASE),
            "preposition", "Say 'years of experience' – use 'of' between the time and 'experience'.") { m -> "${m.groupValues[1]} years of experience" },
        Rule(Regex("\\bi\\s+have\\s+(\\d+|\\w+)\\s+years\\s+old\\b", RegexOption.IGNORE_CASE),
            "verb", "In English we use 'be' for age: I am 25 years old.") { m -> "I am ${m.groupValues[1]} years old" },
        Rule(Regex("\\bdid(n't| not)?\\s+(${pastToBase.keys.joinToString("|")})\\b", RegexOption.IGNORE_CASE),
            "tense", "After 'did' / 'didn't', use the base form of the verb.") { m -> "did${m.groupValues[1]} ${pastToBase[m.groupValues[2].lowercase()]}" },
        Rule(Regex("\\bmore\\s+(better|worse|easier|bigger|smaller|faster|cheaper|happier|older|younger)\\b", RegexOption.IGNORE_CASE),
            "comparative", "'${"$"}{word}' is already a comparative, so don't add 'more'.") { m -> m.groupValues[1] },
        Rule(Regex("\\b(discuss|explain)\\s+about\\b", RegexOption.IGNORE_CASE),
            "preposition", "We discuss or explain something directly – no 'about'.") { m -> m.groupValues[1] },
        Rule(Regex("\\bexplain\\s+me\\b", RegexOption.IGNORE_CASE),
            "preposition", "We explain something TO someone: explain to me.") { _ -> "explain to me" },
        Rule(Regex("\\breturn\\s+back\\b", RegexOption.IGNORE_CASE),
            "vocabulary", "'Return' already means 'go back', so 'back' is not needed.") { _ -> "return" },
        Rule(Regex("\\bpeople\\s+is\\b", RegexOption.IGNORE_CASE),
            "agreement", "'People' is plural, so use 'are'.") { _ -> "people are" },
        Rule(Regex("\\b(${uncountable.keys.joinToString("|")})\\b", RegexOption.IGNORE_CASE),
            "plural", "This noun is uncountable, so it has no plural -s.") { m -> uncountable.getValue(m.groupValues[1].lowercase()) },
        Rule(Regex("\\bcan\\s+able\\s+to\\b", RegexOption.IGNORE_CASE),
            "verb", "Use either 'can' or 'am able to', not both.") { _ -> "can" },
    )

    fun check(sentence: String): Fix? {
        var text = sentence.trim()
        if (text.isEmpty()) return null
        val explanations = mutableListOf<Pair<String, String>>()

        for (rule in rules) {
            val m = rule.regex.find(text) ?: continue
            val word = m.groupValues.getOrNull(1).orEmpty()
            text = text.replaceRange(m.range, rule.replace(m))
            explanations += rule.explanation.replace("\${word}", word) to rule.tag
        }

        // Token-based rules: third person -s, past time markers, articles, "i".
        val tokens = text.split(" ").toMutableList()
        val pastMarker = Regex("\\b(yesterday|last (week|month|year|night)|\\d+ (days?|weeks?|years?) ago|ago)\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
        for (i in tokens.indices) {
            val w = tokens[i]
            val bare = w.lowercase().trim(',', '.', '!', '?')
            val prev = tokens.getOrNull(i - 1)?.lowercase()?.trim(',', '.')
            val next = tokens.getOrNull(i + 1)?.lowercase()?.trim(',', '.', '!', '?').orEmpty()
            if (bare == "i" && w.startsWith("i")) {
                tokens[i] = w.replaceFirst("i", "I")
            }
            if (prev in listOf("he", "she", "it") && bare in thirdPerson && !pastMarker &&
                tokens.getOrNull(i - 2)?.lowercase() !in modalsBefore) {
                tokens[i] = w.replace(bare, thirdPerson.getValue(bare), ignoreCase = true)
                explanations += "With he, she or it in the present simple, add -s or -es to the verb." to "agreement"
            }
            if (pastMarker && prev in listOf("i", "we", "they", "you", "he", "she") && bare in irregularPast) {
                tokens[i] = w.replace(bare, irregularPast.getValue(bare), ignoreCase = true)
                explanations += "Use the past simple for finished past time (yesterday, last week, ago)." to "tense"
            }
            if (bare == "a" && next.isNotEmpty() && next[0] in "aeiou" && anExceptions.none { next.startsWith(it) }) {
                tokens[i] = if (w[0].isUpperCase()) "An" else "an"
                explanations += "Use 'an' before a vowel sound." to "article"
            }
            if (bare == "a" && anH.any { next.startsWith(it) }) {
                tokens[i] = if (w[0].isUpperCase()) "An" else "an"
                explanations += "Use 'an' before a silent h (an hour)." to "article"
            }
            if (bare == "an" && next.isNotEmpty() && next[0] !in "aeiou" && anH.none { next.startsWith(it) } && next[0].isLetter()) {
                tokens[i] = if (w[0].isUpperCase()) "A" else "a"
                explanations += "Use 'a' before a consonant sound." to "article"
            }
        }
        text = tokens.joinToString(" ")
        text = text.replaceFirstChar { it.uppercase() }

        if (explanations.isEmpty() || TutorPrompt.normalize(text) == TutorPrompt.normalize(sentence)) return null
        if (text.last().isLetterOrDigit()) text += if (sentence.trim().endsWith("?")) "?" else "."
        val (expl, tag) = explanations.first()
        return Fix(text, expl, tag)
    }

    private val praise = listOf("Great sentence!", "Nice, that's correct.", "Well said!", "Good job – that sounds natural.", "Perfect!")
    private val genericQuestions = listOf(
        "Can you tell me more about that?", "Why do you think so?", "What happened next?",
        "How did you feel about it?", "Can you give me an example?", "What would you do differently?",
    )

    fun reply(learner: String, followUps: List<String>, turn: Int): TutorResponse {
        val fix = check(learner)
        val words = learner.trim().split(Regex("\\s+")).size
        val question = (followUps + genericQuestions).let { it[turn % it.size] }
        val nudge = if (words < 5) " Try to answer in a full sentence." else ""
        return if (fix != null) {
            TutorResponse(
                answer = "Good try! A better way to say it: \"${fix.corrected}\".$nudge $question",
                correction = fix.corrected, explanation = fix.explanation, naturalAlternative = fix.corrected,
                nextQuestion = question, mistakeTags = listOf(fix.tag), isCorrect = false, source = "basic",
            )
        } else {
            TutorResponse(
                answer = "${praise[turn % praise.size]}$nudge $question",
                correction = learner, nextQuestion = question, isCorrect = true, source = "basic",
            )
        }
    }
}
