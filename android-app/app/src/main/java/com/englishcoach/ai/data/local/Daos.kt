package com.englishcoach.ai.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface PlanDao {
    @Query("SELECT * FROM plans WHERE isActive = 1 LIMIT 1")
    fun activePlan(): Flow<PlanEntity?>

    @Query("SELECT * FROM plans WHERE isActive = 1 LIMIT 1")
    suspend fun activePlanNow(): PlanEntity?

    @Query("UPDATE plans SET isActive = 0")
    suspend fun deactivateAll()

    @Upsert
    suspend fun upsert(plan: PlanEntity)

    @Query("SELECT * FROM plans WHERE planKey = :key")
    suspend fun get(key: String): PlanEntity?

    @Transaction
    suspend fun activate(plan: PlanEntity) {
        deactivateAll()
        upsert(plan.copy(isActive = true))
    }
}

@Dao
interface ProgressDao {
    @Query("SELECT * FROM lesson_progress WHERE planKey = :planKey ORDER BY day")
    fun forPlan(planKey: String): Flow<List<LessonProgressEntity>>

    @Query("SELECT * FROM lesson_progress WHERE lessonId = :id")
    fun observe(id: String): Flow<LessonProgressEntity?>

    @Query("SELECT * FROM lesson_progress WHERE lessonId = :id")
    suspend fun get(id: String): LessonProgressEntity?

    @Upsert
    suspend fun upsert(p: LessonProgressEntity)

    @Query("SELECT COUNT(*) FROM lesson_progress WHERE completedAt IS NOT NULL")
    fun completedCount(): Flow<Int>

    @Query("SELECT * FROM lesson_progress")
    fun all(): Flow<List<LessonProgressEntity>>
}

@Dao
interface VocabDao {
    @Query("SELECT * FROM vocab_status")
    fun all(): Flow<List<VocabStatusEntity>>

    @Query("SELECT * FROM vocab_status WHERE word = :word")
    suspend fun get(word: String): VocabStatusEntity?

    @Upsert
    suspend fun upsert(v: VocabStatusEntity)
}

@Dao
interface MistakeDao {
    @Query("SELECT * FROM mistakes ORDER BY createdAt DESC")
    fun all(): Flow<List<MistakeEntity>>

    @Query("SELECT * FROM mistakes WHERE id = :id")
    fun observe(id: Long): Flow<MistakeEntity?>

    @Query("SELECT * FROM mistakes WHERE resolved = 0 AND nextReviewAt <= :now ORDER BY repeatCount DESC LIMIT :limit")
    suspend fun dueForReview(now: Long, limit: Int): List<MistakeEntity>

    @Query("SELECT * FROM mistakes WHERE lower(correction) = lower(:correction) LIMIT 1")
    suspend fun findByCorrection(correction: String): MistakeEntity?

    @Insert
    suspend fun insert(m: MistakeEntity): Long

    @Update
    suspend fun update(m: MistakeEntity)

    @Query("DELETE FROM mistakes")
    suspend fun clear()
}

@Dao
interface AssessmentDao {
    @Query("SELECT * FROM assessments ORDER BY createdAt DESC")
    fun all(): Flow<List<AssessmentEntity>>

    @Insert
    suspend fun insert(a: AssessmentEntity)

    @Query("DELETE FROM assessments")
    suspend fun clear()
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity_log ORDER BY date DESC")
    fun all(): Flow<List<ActivityLogEntity>>

    @Query("SELECT * FROM activity_log WHERE date = :date")
    suspend fun get(date: String): ActivityLogEntity?

    @Upsert
    suspend fun upsert(a: ActivityLogEntity)
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads")
    fun all(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE packageId = :id")
    suspend fun get(id: String): DownloadEntity?

    @Upsert
    suspend fun upsert(d: DownloadEntity)

    @Query("DELETE FROM downloads WHERE packageId = :id")
    suspend fun delete(id: String)
}

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversation_turns WHERE conversationId = :id ORDER BY createdAt")
    fun turns(id: String): Flow<List<ConversationTurnEntity>>

    @Insert
    suspend fun insert(t: ConversationTurnEntity)

    @Query("DELETE FROM conversation_turns")
    suspend fun clear()
}

@Database(
    entities = [PlanEntity::class, LessonProgressEntity::class, VocabStatusEntity::class, MistakeEntity::class,
        AssessmentEntity::class, ActivityLogEntity::class, DownloadEntity::class, ConversationTurnEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun plans(): PlanDao
    abstract fun progress(): ProgressDao
    abstract fun vocab(): VocabDao
    abstract fun mistakes(): MistakeDao
    abstract fun assessments(): AssessmentDao
    abstract fun activity(): ActivityDao
    abstract fun downloads(): DownloadDao
    abstract fun conversations(): ConversationDao
}
