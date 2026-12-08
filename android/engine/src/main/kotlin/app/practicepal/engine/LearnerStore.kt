package app.practicepal.engine

/** Where learner state lives. The app backs this with the student's encrypted database. */
interface LearnerStore {
    fun load(studentId: String): LearnerState
    fun save(studentId: String, state: LearnerState)
}

class InMemoryLearnerStore : LearnerStore {
    private val states = mutableMapOf<String, LearnerState>()
    override fun load(studentId: String): LearnerState = states[studentId] ?: LearnerState()
    override fun save(studentId: String, state: LearnerState) {
        states[studentId] = state
    }
}
