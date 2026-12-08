package app.practicepal.engine

import kotlin.math.abs

/** Checks a student's response against an item's answer. */
object Scoring {
    private const val TOLERANCE = 1e-6

    fun isCorrectChoice(item: EngineItem, selectedIndex: Int): Boolean =
        (item.answer as? Answer.Choice)?.index == selectedIndex

    /** Accepts Western or Bengali digits, a leading minus sign, decimals and simple fractions such as 3/4. */
    fun isCorrectNumeric(item: EngineItem, typed: String): Boolean {
        val expected = (item.answer as? Answer.Numeric)?.value ?: return false
        val value = parseNumber(typed) ?: return false
        return abs(value - expected) <= TOLERANCE * maxOf(1.0, abs(expected))
    }

    fun parseNumber(typed: String): Double? {
        val text = normaliseDigits(typed).replace(" ", "").replace('−', '-')
        if (text.isEmpty()) return null
        val parts = text.split('/')
        return when (parts.size) {
            1 -> text.toDoubleOrNull()
            2 -> {
                val n = parts[0].toDoubleOrNull() ?: return null
                val d = parts[1].toDoubleOrNull() ?: return null
                if (d == 0.0) null else n / d
            }
            else -> null
        }
    }

    /** Maps Bengali digits ০-৯ to 0-9. */
    fun normaliseDigits(text: String): String = buildString(text.length) {
        for (c in text) append(if (c in '০'..'৯') '0' + (c - '০') else c)
    }
}
