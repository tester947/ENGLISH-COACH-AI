package com.englishcoach.ai.domain.content

import com.englishcoach.ai.domain.model.*

internal val B = Level.BEGINNER
internal val I = Level.INTERMEDIATE
internal val A = Level.ADVANCED

internal fun v(word: String, phonetic: String, definition: String, example: String, level: Level) =
    VocabWord(word, definition, example, phonetic, level)

internal fun q(prompt: String, vararg options: String, answer: Int, why: String = "", audio: String? = null) =
    QuizQuestion(prompt, options.toList(), answer, why, audio)

/** Lines are written as "Speaker: text". */
internal fun dialogue(id: String, title: String, level: Level, lines: List<String>, vararg questions: QuizQuestion) =
    ListeningItem(
        id = id,
        title = title,
        lines = lines.map { l ->
            val i = l.indexOf(':')
            DialogueLine(l.substring(0, i).trim(), l.substring(i + 1).trim())
        },
        questions = questions.toList(),
        level = level,
    )

internal fun roleplay(id: String, title: String, level: Level, learner: String, tutor: String, opening: String, vararg hints: String) =
    RoleplayScenario(id, title, learner, tutor, opening, hints.toList(), level)
