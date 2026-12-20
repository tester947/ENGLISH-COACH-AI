package com.englishcoach.ai.data.repository

import com.englishcoach.ai.data.local.*
import com.englishcoach.ai.domain.content.PlanGenerator
import com.englishcoach.ai.domain.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.ZoneId

/** All learning data lives on the phone (Room) so lessons and progress work without the PC. */
class LearningRepository(private val db: AppDatabase) {

    val activePlan: Flow<PlanEntity?> = db.plans().activePlan()
    val allProgress = db.progress().all()
    val mistakes = db.mistakes().all()
    val assessments = db.assessments().all()
    val activityLog = db.activity().all()
    val vocabStatus = db.vocab().all()

    fun progressFor(planKey: String) = db.progress().forPlan(planKey)
    fun observeProgress(lessonId: String) = db.progress().observe(lessonId)
    fun observeMistake(id: Long) = db.mistakes().observe(id)

    suspend fun startPlan(category: String, level: Level, duration: PlanDuration) {
        val key = PlanGenerator.planKey(category, level, duration)
        val existing = db.plans().get(key)
        db.plans().activate(
            existing ?: PlanEntity(key, category, level.slug, duration.days, System.currentTimeMillis(), true)
        )
        // Seed progress records for the plan (blueprint screen 06).
        for (day in 1..duration.days) {
            val id = PlanGenerator.lesson(category, level, duration, day).id
            if (db.progress().get(id) == null) db.progress().upsert(LessonProgressEntity(id, key, day))
        }
    }

    fun lessonFor(plan: PlanEntity, day: Int): DailyLesson =
        PlanGenerator.lesson(plan.category, Level.fromSlug(plan.level), PlanDuration.fromDays(plan.durationDays), day)

    /** The first day in the plan that is not complete. */
    fun currentDay(progress: List<LessonProgressEntity>, plan: PlanEntity): Int =
        progress.sortedBy { it.day }.firstOrNull { !it.isComplete }?.day ?: plan.durationDays

    suspend fun markActivity(lesson: DailyLesson, activity: Activity, score: Int = 0, max: Int = 0): Boolean {
        val cur = db.progress().get(lesson.id) ?: LessonProgressEntity(lesson.id, lesson.planKey, lesson.day)
        val wasComplete = cur.isComplete
        var next = when (activity) {
            Activity.VOCABULARY -> cur.copy(vocabularyDone = true)
            Activity.GRAMMAR -> cur.copy(grammarDone = true)
            Activity.LISTENING -> cur.copy(listeningDone = true)
            Activity.SPEAKING -> cur.copy(speakingDone = true)
            Activity.TEST -> cur.copy(testDone = true, testScore = score, testMax = max)
        }
        val nowComplete = next.isComplete && !wasComplete
        if (nowComplete) next = next.copy(completedAt = System.currentTimeMillis())
        db.progress().upsert(next)
        logActivity(lessonCompleted = nowComplete)
        if (activity == Activity.TEST) {
            db.assessments().insert(
                AssessmentEntity(
                    type = if (lesson.isFinalAssessment) "final" else "daily",
                    planKey = lesson.planKey, skill = "mixed", score = score, maxScore = max,
                    createdAt = System.currentTimeMillis(),
                )
            )
        }
        return nowComplete
    }

    suspend fun recordAssessment(type: String, skill: String, score: Int, max: Int, planKey: String? = null) {
        db.assessments().insert(AssessmentEntity(type = type, planKey = planKey, skill = skill, score = score, maxScore = max, createdAt = System.currentTimeMillis()))
        logActivity(false)
    }

    suspend fun logActivity(lessonCompleted: Boolean) {
        val today = LocalDate.now().toString()
        val cur = db.activity().get(today) ?: ActivityLogEntity(today, 0, 0)
        db.activity().upsert(cur.copy(activities = cur.activities + 1, lessonsCompleted = cur.lessonsCompleted + if (lessonCompleted) 1 else 0))
    }

    fun streak(): Flow<Int> = activityLog.map { logs -> computeStreak(logs.map { it.date }.toSet()) }

    private fun computeStreak(dates: Set<String>): Int {
        var day = LocalDate.now()
        if (day.toString() !in dates) day = day.minusDays(1) // streak still alive until end of today
        var count = 0
        while (day.toString() in dates) { count++; day = day.minusDays(1) }
        return count
    }

    // ---------------- Vocabulary review ----------------
    suspend fun setWordStatus(word: String, status: String) {
        val cur = db.vocab().get(word) ?: VocabStatusEntity(word, status)
        val reviews = if (status == "known") cur.reviewCount + 1 else 0
        val intervalDays = listOf(1, 3, 7, 14, 30)[reviews.coerceIn(0, 4)]
        db.vocab().upsert(cur.copy(status = status, reviewCount = reviews, nextReviewAt = System.currentTimeMillis() + intervalDays * DAY))
    }

    suspend fun toggleFavourite(word: String) {
        val cur = db.vocab().get(word) ?: VocabStatusEntity(word, "learning")
        db.vocab().upsert(cur.copy(favourite = !cur.favourite))
    }

    // ---------------- Mistakes (blueprint 8.1 step 8) ----------------
    suspend fun saveMistake(original: String, correction: String, explanation: String, natural: String, tags: List<String>): Long {
        val now = System.currentTimeMillis()
        val existing = db.mistakes().findByCorrection(correction)
        return if (existing != null) {
            val count = existing.repeatCount + 1
            db.mistakes().update(existing.copy(repeatCount = count, nextReviewAt = now + DAY, resolved = false, originalText = original))
            existing.id
        } else {
            db.mistakes().insert(
                MistakeEntity(
                    originalText = original, correction = correction, explanation = explanation,
                    naturalAlternative = natural, tag = tags.firstOrNull() ?: "grammar",
                    createdAt = now, nextReviewAt = now + DAY,
                )
            )
        }
    }

    suspend fun reviewMistake(m: MistakeEntity, gotItRight: Boolean) {
        val now = System.currentTimeMillis()
        db.mistakes().update(
            if (gotItRight) m.copy(resolved = m.repeatCount <= 1, repeatCount = (m.repeatCount - 1).coerceAtLeast(0), nextReviewAt = now + 3 * DAY)
            else m.copy(repeatCount = m.repeatCount + 1, nextReviewAt = now + DAY)
        )
    }

    suspend fun mistakesDue(limit: Int = 5) = db.mistakes().dueForReview(System.currentTimeMillis(), limit)

    suspend fun saveTurn(conversationId: String, role: String, text: String, correction: String? = null, explanation: String? = null) =
        db.conversations().insert(ConversationTurnEntity(conversationId = conversationId, role = role, text = text, correction = correction, explanation = explanation, createdAt = System.currentTimeMillis()))

    fun turns(conversationId: String) = db.conversations().turns(conversationId)

    /** Privacy: delete stored transcripts, mistakes and progress (blueprint section 15). */
    suspend fun deleteAllLearningData() = withContext(Dispatchers.IO) { db.clearAllTables() }

    companion object {
        const val DAY = 24L * 60 * 60 * 1000
        fun startOfToday(): Long = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}
