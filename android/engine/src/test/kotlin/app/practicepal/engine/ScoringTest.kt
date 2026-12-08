package app.practicepal.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScoringTest {
    private val mcq = EngineItem("m", "t", 0.0, ItemType.MCQ, Answer.Choice(2))
    private val numeric = EngineItem("n", "t", 0.0, ItemType.NUMERIC, Answer.Numeric(-7.0))
    private val fraction = EngineItem("f", "t", 0.0, ItemType.NUMERIC, Answer.Numeric(0.75))

    @Test
    fun `multiple choice compares the option index`() {
        assertTrue(Scoring.isCorrectChoice(mcq, 2))
        assertFalse(Scoring.isCorrectChoice(mcq, 1))
        assertFalse(Scoring.isCorrectChoice(numeric, 2))
    }

    @Test
    fun `numeric answers accept Western and Bengali digits`() {
        assertTrue(Scoring.isCorrectNumeric(numeric, "-7"))
        assertTrue(Scoring.isCorrectNumeric(numeric, " −7 "))
        assertTrue(Scoring.isCorrectNumeric(numeric, "-৭"))
        assertTrue(Scoring.isCorrectNumeric(numeric, "-7.0"))
        assertFalse(Scoring.isCorrectNumeric(numeric, "7"))
        assertFalse(Scoring.isCorrectNumeric(numeric, "seven"))
        assertFalse(Scoring.isCorrectNumeric(numeric, ""))
    }

    @Test
    fun `numeric answers accept simple fractions`() {
        assertTrue(Scoring.isCorrectNumeric(fraction, "3/4"))
        assertTrue(Scoring.isCorrectNumeric(fraction, "৩/৪"))
        assertTrue(Scoring.isCorrectNumeric(fraction, "0.75"))
        assertNull(Scoring.parseNumber("1/0"))
        assertNull(Scoring.parseNumber("1/2/3"))
    }

    @Test
    fun `Bengali digits map to Western digits`() {
        assertEquals("0123456789", Scoring.normaliseDigits("০১২৩৪৫৬৭৮৯"))
    }
}
