package com.englishcoach.ai

import com.englishcoach.ai.data.remote.LocalAiClient
import com.englishcoach.ai.domain.content.Categories
import com.englishcoach.ai.domain.content.Grammar
import com.englishcoach.ai.domain.content.PlanGenerator
import com.englishcoach.ai.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class PlanGeneratorTest {

    @Test fun twelveCategoriesThreeStarters() {
        assertEquals(12, Categories.all.size)
        assertEquals(3, Categories.all.count { it.isStarter })
        assertEquals(12, Categories.all.map { it.slug }.toSet().size)
    }

    @Test fun everyPlanDayGeneratesValidLesson() {
        for (cat in Categories.all) for (level in Level.entries) for (d in PlanDuration.entries) {
            val ids = mutableSetOf<String>()
            for (day in 1..d.days) {
                val l = PlanGenerator.lesson(cat.slug, level, d, day)
                assertEquals(5, l.vocabulary.size)
                assertEquals(5, l.vocabulary.map { it.word }.toSet().size)
                assertTrue(l.test.size == if (day == d.days) 10 else 5)
                l.test.forEach { q -> assertTrue("${l.id}: ${q.prompt}", q.answerIndex in q.options.indices) }
                assertTrue(ids.add(l.id))
                assertEquals(day == d.days, l.isFinalAssessment)
            }
        }
    }

    @Test fun generationIsDeterministic() {
        val a = PlanGenerator.lesson("job", Level.BEGINNER, PlanDuration.D30, 7)
        val b = PlanGenerator.lesson("job", Level.BEGINNER, PlanDuration.D30, 7)
        assertEquals(a, b)
    }

    @Test fun differentCategoriesGetDifferentScenarios() {
        val job = PlanGenerator.lesson("job", Level.BEGINNER, PlanDuration.D30, 22)
        val food = PlanGenerator.lesson("food", Level.BEGINNER, PlanDuration.D30, 22)
        assertNotEquals(job.roleplay.id, food.roleplay.id)
    }

    @Test fun grammarAnswersValid() {
        Grammar.all.flatMap { it.exercises }.forEach { assertTrue(it.answerIndex in it.options.indices) }
        Categories.all.flatMap { it.dialogues }.flatMap { it.questions }.forEach { assertTrue(it.answerIndex in it.options.indices) }
    }

    @Test fun freeAccessRules() {
        assertTrue(AccessPolicy.canOpenDay(7, false))
        assertFalse(AccessPolicy.canOpenDay(8, false))
        assertFalse(AccessPolicy.canUseDuration(PlanDuration.D45, false))
        assertTrue(AccessPolicy.canUseDuration(PlanDuration.D45, true))
        assertFalse(AccessPolicy.canUseLevel(Level.ADVANCED, false))
    }

    @Test fun placementRecommendation() {
        assertEquals(Level.BEGINNER, PlanGenerator.recommendLevel(mapOf(Level.BEGINNER to 2)))
        assertEquals(Level.INTERMEDIATE, PlanGenerator.recommendLevel(mapOf(Level.BEGINNER to 4, Level.INTERMEDIATE to 3)))
        assertEquals(Level.ADVANCED, PlanGenerator.recommendLevel(mapOf(Level.BEGINNER to 4, Level.INTERMEDIATE to 4, Level.ADVANCED to 3)))
    }

    @Test fun onlyPrivateAddressesAllowed() {
        assertEquals("http://192.168.1.20:8000", LocalAiClient.normalizeUrl("192.168.1.20"))
        assertEquals("http://10.0.0.5:9000", LocalAiClient.normalizeUrl("http://10.0.0.5:9000/"))
        assertNull(LocalAiClient.normalizeUrl("8.8.8.8"))
        assertNull(LocalAiClient.normalizeUrl("example.com"))
    }
}
