package app.practicepal.practice

import app.practicepal.content.Content
import app.practicepal.content.Lang
import app.practicepal.data.TopicStateEntity
import app.practicepal.engine.BktParams
import app.practicepal.engine.Clock
import app.practicepal.ui.screens.TopicProgress
import app.practicepal.ui.screens.TopicStatus

/** The student's progress by topic, in content order, from their stored learner state. */
fun topicProgress(content: Content, states: List<TopicStateEntity>, lang: Lang, nowMillis: Long, params: BktParams = BktParams()): List<TopicProgress> {
    val byTopic = states.associateBy { it.topic }
    return content.topics.map { topic ->
        val s = byTopic[topic.id]
        val mastery = s?.pKnown ?: params.pInit
        val status = when {
            s == null -> TopicStatus.NOT_STARTED
            mastery >= params.masteryThreshold -> TopicStatus.MASTERED
            else -> TopicStatus.LEARNING
        }
        val reviseIn = if (status == TopicStatus.MASTERED) {
            s?.nextReviewAt?.let { at -> ((at - nowMillis + Clock.DAY_MILLIS - 1) / Clock.DAY_MILLIS).toInt().coerceAtLeast(0) }
        } else {
            null
        }
        TopicProgress(topic.name[lang], mastery, status, reviseIn)
    }
}
