package app.practicepal.engine

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** The server replays BKT from content/bkt_params.json; it must agree with the engine defaults. */
class SharedParamsTest {
    private val json = File(System.getProperty("practicepal.contentDir"), "bkt_params.json").readText()

    private fun number(key: String): Double =
        Regex("\"$key\"\\s*:\\s*(-?[0-9.]+)").find(json)?.groupValues?.get(1)?.toDouble()
            ?: error("$key missing from bkt_params.json")

    @Test
    fun `bkt_params json matches the engine defaults`() {
        val p = BktParams()
        assertEquals(p.pInit, number("pInit"))
        assertEquals(p.pTransit, number("pTransit"))
        assertEquals(p.pSlip, number("pSlip"))
        assertEquals(p.pGuessMcq, number("pGuessMcq"))
        assertEquals(p.pGuessNumeric, number("pGuessNumeric"))
        assertEquals(p.pGuessAfterHint, number("pGuessAfterHint"))
        assertEquals(p.masteryThreshold, number("masteryThreshold"))
        val intervals = Regex("\"revisionIntervalsDays\"\\s*:\\s*\\[([^]]*)]").find(json)!!.groupValues[1]
            .split(',').map { it.trim().toInt() }
        assertEquals(p.revisionIntervalsDays, intervals)
    }
}
