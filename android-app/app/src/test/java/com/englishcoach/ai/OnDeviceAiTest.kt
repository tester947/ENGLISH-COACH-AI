package com.englishcoach.ai

import com.englishcoach.ai.ai.BasicCoach
import com.englishcoach.ai.ai.ModelCatalog
import com.englishcoach.ai.ai.PronunciationEvaluator
import com.englishcoach.ai.ai.TutorPrompt
import org.junit.Assert.*
import org.junit.Test

class OnDeviceAiTest {

    @Test fun basicCoachFixesCommonMistakes() {
        val cases = mapOf(
            "I am agree with you" to "agree",
            "He go to office every day" to "goes",
            "I have 25 years old" to "I am 25 years old",
            "Please explain me the process" to "explain to me",
            "I can able to do it" to "can do",
            "I need some informations" to "information",
            "This is more better" to "better",
        )
        cases.forEach { (wrong, expect) ->
            val fix = BasicCoach.check(wrong)
            assertNotNull("no fix for: $wrong", fix)
            assertTrue("'$wrong' -> '${fix!!.corrected}' should contain '$expect'", fix.corrected.contains(expect, ignoreCase = true))
        }
    }

    @Test fun basicCoachAcceptsCorrectSentences() {
        listOf(
            "I have five years of experience in sales.",
            "She works at a hospital.",
            "Can you explain the process to me?",
            "I agree with you.",
        ).forEach { assertNull("false correction for: $it", BasicCoach.check(it)) }
    }

    @Test fun basicCoachReplyAlwaysAsksNext() {
        val r = BasicCoach.reply("I am agree", listOf("What do you do?"), 0)
        assertFalse(r.isCorrect)
        assertEquals("basic", r.source)
        assertFalse(r.nextQuestion.isNullOrBlank())
    }

    @Test fun pronunciationScores() {
        val perfect = PronunciationEvaluator.evaluate("I would like a coffee", "i would like a coffee")
        assertTrue(perfect.score >= 95)
        val partial = PronunciationEvaluator.evaluate("I would like a coffee please", "I like coffee")
        assertTrue(partial.score in 1..80)
        assertTrue(partial.words.any { it.status == "missing" })
        assertEquals(0, PronunciationEvaluator.evaluate("hello there", "").score)
    }

    @Test fun tutorJsonParsingIsLenient() {
        val raw = """<think>hmm</think>```json
            {"answer":"Good try!","correction":"I agree with you.","explanation":"Agree is a verb.","natural_alternative":"I totally agree.","next_question":"Why?","mistake_tags":["grammar"],"is_correct":false}
            ```"""
        val r = TutorPrompt.parse(raw, "I am agree with you")
        assertNotNull(r)
        assertEquals("I agree with you.", r!!.correction)
        assertFalse(r.isCorrect)
        assertNull(TutorPrompt.parse("not json at all", "x"))
    }

    @Test fun modelCatalogIsValid() {
        ModelCatalog.all.forEach {
            assertTrue(it.url.startsWith("https://huggingface.co/"))
            assertEquals(64, it.sha256.length)
            assertTrue(it.sizeBytes > 500_000_000L)
        }
    }
}
