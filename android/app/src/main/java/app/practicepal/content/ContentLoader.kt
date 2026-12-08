package app.practicepal.content

import android.content.Context
import app.practicepal.engine.Answer
import app.practicepal.engine.ItemType
import org.json.JSONArray
import org.json.JSONObject

/** Reads content/items.json from the APK assets (copied there from the repo's content/ at build time). */
object ContentLoader {
    private const val ASSET = "content/items.json"

    fun load(context: Context): Content =
        parse(context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() })

    fun parse(json: String): Content {
        val root = JSONObject(json)
        val topics = root.getJSONArray("topics").objects().map { Topic(it.getString("id"), it.getJSONObject("name").text()) }
        val outcomes = root.getJSONObject("outcomes").let { o -> o.keys().asSequence().associateWith { o.getJSONObject(it).text() } }
        val items = root.getJSONArray("items").objects().map(::item)
        return Content(topics, outcomes, items)
    }

    private fun item(o: JSONObject): Item {
        val type = when (val t = o.getString("type")) {
            "mcq" -> ItemType.MCQ
            "numeric" -> ItemType.NUMERIC
            else -> error("unknown item type $t")
        }
        val options = o.getJSONObject("options").let { opts ->
            val bn = opts.getJSONArray("bn").strings()
            val en = opts.getJSONArray("en").strings()
            require(bn.size == en.size) { "item ${o.getString("id")}: option counts differ" }
            bn.zip(en) { b, e -> Text(b, e) }
        }
        return Item(
            id = o.getString("id"),
            topic = o.getString("topic"),
            outcome = o.getString("outcome"),
            difficulty = o.getDouble("difficulty"),
            type = type,
            stem = o.getJSONObject("stem").text(),
            options = options,
            answer = if (type == ItemType.MCQ) Answer.Choice(o.getInt("answer")) else Answer.Numeric(o.getDouble("answer")),
            solution = o.getJSONObject("solution").text(),
            hints = o.optJSONArray("hints")?.objects()?.map { it.text() } ?: emptyList(),
            bnChecked = o.getBoolean("bn_checked"),
        )
    }

    private fun JSONObject.text() = Text(bn = getString("bn"), en = getString("en"))
    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
}
