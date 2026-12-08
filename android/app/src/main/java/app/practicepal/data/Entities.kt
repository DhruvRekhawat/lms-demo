package app.practicepal.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// One schema serves every database file: device.db (shared outbox and settings), teacher.db
// (quizzes, results, sync outbox) and one student_*.db per student. Unused tables stay empty.

/** Small settings: language, last item seen, sync bookkeeping. */
@Entity(tableName = "kv")
data class KvEntity(@PrimaryKey val key: String, val value: String)

/** Learner model state for one topic (student databases). */
@Entity(tableName = "topic_state")
data class TopicStateEntity(
    @PrimaryKey val topic: String,
    val pKnown: Double,
    val revisionStage: Int,
    val nextReviewAt: Long?,
)

/** When the student last answered an item (student databases). */
@Entity(tableName = "seen_item")
data class SeenItemEntity(@PrimaryKey val itemId: String, val lastSeenAt: Long)

/** A student's attempt at one quiz (student databases). */
@Entity(tableName = "attempt")
data class AttemptEntity(
    @PrimaryKey val quizId: String,
    val studentId: String,
    val title: String,
    /** OPEN until submitted or timed out, then SEALED; a sealed attempt is never changed. */
    val status: String,
    val currentIndex: Int,
    val startedAt: Long,
    val sealedAt: Long?,
    val score: Int?,
    val total: Int,
) {
    val isSealed: Boolean get() = status == SEALED

    companion object {
        const val OPEN = "OPEN"
        const val SEALED = "SEALED"
    }
}

/** One answer in an attempt, written the moment it is chosen (student databases). */
@Entity(tableName = "attempt_answer", primaryKeys = ["quizId", "position"])
data class AnswerEntity(
    val quizId: String,
    val position: Int,
    val itemId: String,
    val response: String,
    val correct: Boolean,
    val answeredAt: Long,
)

/**
 * Events waiting to move on: on a student phone, to the teacher phone over the hub;
 * on the teacher phone, to the server. Payload is the event JSON.
 */
@Entity(tableName = "outbox", indices = [Index(value = ["eventId"], unique = true)])
data class OutboxEntity(
    @PrimaryKey(autoGenerate = true) val seq: Long = 0,
    val eventId: String,
    val type: String,
    val payload: String,
    val createdAt: Long,
    val sentAt: Long? = null,
)

/** A quiz the teacher created (teacher database). */
@Entity(tableName = "quiz")
data class QuizEntity(
    @PrimaryKey val id: String,
    val title: String,
    /** Comma-separated item ids, in order. */
    val itemIds: String,
    val durationSec: Int,
    val createdAt: Long,
    val startedAt: Long?,
)

/** A submitted result received from a student phone (teacher database). */
@Entity(tableName = "quiz_result", primaryKeys = ["quizId", "studentId"])
data class ResultEntity(
    val quizId: String,
    val studentId: String,
    val studentName: String,
    val score: Int,
    val total: Int,
    val submittedAt: Long,
    val receivedAt: Long,
)
