package app.practicepal.data

import app.practicepal.engine.LearnerState
import app.practicepal.engine.LearnerStore
import app.practicepal.engine.TopicState

/**
 * The engine's learner state, kept in the signed-in student's database. Only that student's
 * database is open, so the student id is a check, not a key.
 */
class RoomLearnerStore(private val db: PracticeDb, private val studentId: String) : LearnerStore {
    private val dao get() = db.dao()

    override fun load(studentId: String): LearnerState {
        check(studentId == this.studentId) { "this store belongs to another student" }
        return LearnerState(
            topics = dao.topicStates().associate { it.topic to TopicState(it.pKnown, it.revisionStage, it.nextReviewAt) },
            seen = dao.seenItems().associate { it.itemId to it.lastSeenAt },
            lastItemId = dao.kv(Kv.LAST_ITEM_ID),
        )
    }

    override fun save(studentId: String, state: LearnerState) {
        check(studentId == this.studentId) { "this store belongs to another student" }
        db.runInTransaction {
            dao.putTopicStates(state.topics.map { (topic, s) -> TopicStateEntity(topic, s.pKnown, s.revisionStage, s.nextReviewAtMillis) })
            dao.putSeenItems(state.seen.map { (id, at) -> SeenItemEntity(id, at) })
            state.lastItemId?.let { dao.putKv(KvEntity(Kv.LAST_ITEM_ID, it)) }
        }
    }
}
