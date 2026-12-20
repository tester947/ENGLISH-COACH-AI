package com.englishcoach.ai.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "plans")
data class PlanEntity(
    @PrimaryKey val planKey: String,
    val category: String,
    val level: String,
    val durationDays: Int,
    val startedAt: Long,
    val isActive: Boolean,
)

@Entity(tableName = "lesson_progress", indices = [Index("planKey")])
data class LessonProgressEntity(
    @PrimaryKey val lessonId: String,
    val planKey: String,
    val day: Int,
    val vocabularyDone: Boolean = false,
    val grammarDone: Boolean = false,
    val listeningDone: Boolean = false,
    val speakingDone: Boolean = false,
    val testDone: Boolean = false,
    val testScore: Int = 0,
    val testMax: Int = 0,
    val completedAt: Long? = null,
) {
    val doneCount get() = listOf(vocabularyDone, grammarDone, listeningDone, speakingDone, testDone).count { it }
    val isComplete get() = doneCount == 5
}

@Entity(tableName = "vocab_status")
data class VocabStatusEntity(
    @PrimaryKey val word: String,
    val status: String, // learning | known
    val favourite: Boolean = false,
    val reviewCount: Int = 0,
    val nextReviewAt: Long = 0,
)

@Entity(tableName = "mistakes")
data class MistakeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val originalText: String,
    val correction: String,
    val explanation: String,
    val naturalAlternative: String = "",
    val tag: String,
    val repeatCount: Int = 1,
    val createdAt: Long,
    val nextReviewAt: Long,
    val resolved: Boolean = false,
)

@Entity(tableName = "assessments")
data class AssessmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String, // placement | daily | final | listening | pronunciation | bonus
    val planKey: String?,
    val skill: String, // grammar | vocabulary | listening | speaking | mixed
    val score: Int,
    val maxScore: Int,
    val createdAt: Long,
    val resultJson: String = "{}",
)

@Entity(tableName = "activity_log")
data class ActivityLogEntity(
    @PrimaryKey val date: String, // yyyy-MM-dd
    val activities: Int,
    val lessonsCompleted: Int,
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val packageId: String,
    val status: String, // downloading | ready | failed
    val sizeBytes: Long,
    val fileCount: Int,
    val version: Int,
    val localPath: String,
    val updatedAt: Long,
)

@Entity(tableName = "conversation_turns", indices = [Index("conversationId")])
data class ConversationTurnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: String,
    val role: String, // learner | tutor
    val text: String,
    val correction: String? = null,
    val explanation: String? = null,
    val createdAt: Long,
)
