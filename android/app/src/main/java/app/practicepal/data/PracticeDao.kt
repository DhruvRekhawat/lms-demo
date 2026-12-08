package app.practicepal.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PracticeDao {
    // Settings
    @Query("SELECT value FROM kv WHERE `key` = :key")
    fun kv(key: String): String?

    @Query("SELECT value FROM kv WHERE `key` = :key")
    fun kvFlow(key: String): Flow<String?>

    @Upsert
    fun putKv(entity: KvEntity)

    // Learner model
    @Query("SELECT * FROM topic_state")
    fun topicStates(): List<TopicStateEntity>

    @Query("SELECT * FROM topic_state")
    fun topicStatesFlow(): Flow<List<TopicStateEntity>>

    @Query("SELECT * FROM seen_item")
    fun seenItems(): List<SeenItemEntity>

    @Upsert
    fun putTopicStates(states: List<TopicStateEntity>)

    @Upsert
    fun putSeenItems(items: List<SeenItemEntity>)

    // Quiz attempts
    @Query("SELECT * FROM attempt WHERE quizId = :quizId")
    fun attempt(quizId: String): AttemptEntity?

    @Query("SELECT * FROM attempt WHERE quizId = :quizId")
    fun attemptFlow(quizId: String): Flow<AttemptEntity?>

    @Query("SELECT * FROM attempt ORDER BY startedAt DESC")
    fun attemptsFlow(): Flow<List<AttemptEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertAttempt(attempt: AttemptEntity)

    @Query("UPDATE attempt SET currentIndex = :index WHERE quizId = :quizId AND status = 'OPEN'")
    fun moveTo(quizId: String, index: Int): Int

    @Query("UPDATE attempt SET status = 'SEALED', sealedAt = :at, score = :score WHERE quizId = :quizId AND status = 'OPEN'")
    fun seal(quizId: String, at: Long, score: Int): Int

    @Query("SELECT * FROM attempt_answer WHERE quizId = :quizId ORDER BY position")
    fun answers(quizId: String): List<AnswerEntity>

    @Query("SELECT * FROM attempt_answer WHERE quizId = :quizId ORDER BY position")
    fun answersFlow(quizId: String): Flow<List<AnswerEntity>>

    @Upsert
    fun putAnswer(answer: AnswerEntity)

    /** Writes an answer only while the attempt is open, so a sealed attempt cannot change. */
    @Transaction
    fun saveAnswer(answer: AnswerEntity): Boolean {
        val attempt = attempt(answer.quizId) ?: return false
        if (attempt.isSealed) return false
        putAnswer(answer)
        return true
    }

    // Outbox
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun enqueue(events: List<OutboxEntity>): List<Long>

    @Query("SELECT * FROM outbox WHERE sentAt IS NULL ORDER BY seq LIMIT :limit")
    fun pending(limit: Int): List<OutboxEntity>

    @Query("SELECT COUNT(*) FROM outbox WHERE sentAt IS NULL")
    fun pendingCountFlow(): Flow<Int>

    @Query("UPDATE outbox SET sentAt = :at WHERE eventId IN (:eventIds) AND sentAt IS NULL")
    fun markSent(eventIds: List<String>, at: Long): Int

    /** Marks a whole sync batch as sent: every pending event up to [maxSeq]. */
    @Query("UPDATE outbox SET sentAt = :at WHERE seq <= :maxSeq AND sentAt IS NULL")
    fun markSentUpTo(maxSeq: Long, at: Long): Int

    // Teacher: quizzes and results
    @Upsert
    fun putQuiz(quiz: QuizEntity)

    @Query("SELECT * FROM quiz WHERE id = :id")
    fun quiz(id: String): QuizEntity?

    @Query("SELECT * FROM quiz ORDER BY createdAt DESC")
    fun quizzesFlow(): Flow<List<QuizEntity>>

    @Upsert
    fun putResult(result: ResultEntity)

    @Query("SELECT * FROM quiz_result WHERE quizId = :quizId ORDER BY receivedAt")
    fun resultsFlow(quizId: String): Flow<List<ResultEntity>>
}
