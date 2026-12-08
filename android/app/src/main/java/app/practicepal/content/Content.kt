package app.practicepal.content

import app.practicepal.engine.Answer
import app.practicepal.engine.EngineItem
import app.practicepal.engine.ItemType

enum class Lang { BN, EN }

/** A string in both languages. */
data class Text(val bn: String, val en: String) {
    operator fun get(lang: Lang): String = if (lang == Lang.BN) bn else en
}

data class Topic(val id: String, val name: Text)

data class Item(
    val id: String,
    val topic: String,
    val outcome: String,
    val difficulty: Double,
    val type: ItemType,
    val stem: Text,
    /** Empty for numeric items. */
    val options: List<Text>,
    val answer: Answer,
    val solution: Text,
    /** Empty, or exactly three steps: rethink, concept reminder, worked step. */
    val hints: List<Text>,
    /** False until a native Bengali reader has checked this item's Bengali text. */
    val bnChecked: Boolean,
) {
    fun toEngineItem() = EngineItem(id, topic, difficulty, type, answer)
}

data class Content(
    val topics: List<Topic>,
    val outcomes: Map<String, Text>,
    val items: List<Item>,
) {
    fun topic(id: String): Topic = topics.first { it.id == id }
    fun item(id: String): Item = items.first { it.id == id }
}
