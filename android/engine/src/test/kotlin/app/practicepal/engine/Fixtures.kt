package app.practicepal.engine

/** A clock tests can move by hand. */
class FakeClock(var now: Long = 1_700_000_000_000L) : Clock {
    override fun nowMillis(): Long = now
    fun advanceDays(days: Double) {
        now += (days * Clock.DAY_MILLIS).toLong()
    }
}

/** Four topics of five items each, difficulties -2 to +2, alternating MCQ and numeric. */
fun sampleItems(topics: List<String> = listOf("le", "poly", "cg", "ns")): List<EngineItem> =
    topics.flatMap { topic ->
        (-2..2).map { d ->
            val numeric = (d + 2) % 2 == 1
            EngineItem(
                id = "$topic${d + 3}",
                topic = topic,
                difficulty = d.toDouble(),
                type = if (numeric) ItemType.NUMERIC else ItemType.MCQ,
                answer = if (numeric) Answer.Numeric(7.0) else Answer.Choice(1),
            )
        }
    }

/** Item id in [sampleItems] for a topic and difficulty. */
fun id(topic: String, difficulty: Int) = "$topic${difficulty + 3}"

const val EPS = 1e-6
