package app.practicepal.quiz

import app.practicepal.core.DeviceClock
import app.practicepal.core.Json
import app.practicepal.data.Kv
import app.practicepal.data.KvEntity
import app.practicepal.data.PracticeDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** The class quiz this phone has received, shared by every student who signs in on it. */
class ActiveQuizStore(private val db: () -> PracticeDb, private val clock: DeviceClock) {
    val active: Flow<ActiveQuiz?>
        get() = db().dao().kvFlow(Kv.CURRENT_QUIZ).distinctUntilChanged().map { it?.let(Json::active) }

    suspend fun current(): ActiveQuiz? = withContext(Dispatchers.IO) { db().dao().kv(Kv.CURRENT_QUIZ)?.let(Json::active) }

    /**
     * Stores a quiz pushed by the teacher, [teacherElapsedMs] into its time. A quiz already
     * held keeps its first anchor, so receiving it again can never add time.
     */
    suspend fun receive(definition: QuizDefinition, teacherElapsedMs: Long) = withContext(Dispatchers.IO) {
        val existing = db().dao().kv(Kv.CURRENT_QUIZ)?.let(Json::active)
        if (existing?.definition?.id == definition.id) return@withContext
        val active = ActiveQuiz(definition, QuizAnchor.now(teacherElapsedMs, clock))
        db().dao().putKv(KvEntity(Kv.CURRENT_QUIZ, Json.active(active)))
    }
}
