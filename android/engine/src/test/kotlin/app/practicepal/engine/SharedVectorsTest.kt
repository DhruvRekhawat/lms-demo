package app.practicepal.engine

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * content/bkt_vectors.json holds answer sequences with the mastery expected after each answer,
 * computed independently by content/make_bkt_vectors.py. The server's tests replay the same
 * file, so the phone and the dashboard agree on every number.
 */
class SharedVectorsTest {
    private val json = File(System.getProperty("practicepal.contentDir"), "bkt_vectors.json").readText()

    @Test
    fun `the engine reproduces every shared vector`() {
        val blocks = json.split("\"name\":").drop(1)
        assertTrue(blocks.size >= 5, "expected the shared vectors")
        val answerRe = Regex("\"itemType\":\\s*\"(\\w+)\",\\s*\"correct\":\\s*(true|false),\\s*\"hintsUsed\":\\s*(\\d+)")
        blocks.forEach { block ->
            val name = Regex("^\\s*\"([^\"]+)\"").find(block)!!.groupValues[1]
            val answers = answerRe.findAll(block).map { m ->
                Triple(if (m.groupValues[1] == "mcq") ItemType.MCQ else ItemType.NUMERIC, m.groupValues[2].toBoolean(), m.groupValues[3].toInt())
            }.toList()
            val expected = Regex("\"expected\":\\s*\\[([^]]*)]").find(block)!!.groupValues[1]
                .split(',').map { it.trim().toDouble() }
            assertEquals(expected.size, answers.size, name)

            val params = BktParams()
            var p = params.pInit
            answers.zip(expected).forEachIndexed { i, (a, want) ->
                val (type, correct, hints) = a
                p = Bkt.update(p, correct, params.pSlip, Bkt.guessFor(type, correct, hints, params), params.pTransit)
                assertEquals(want, p, 1e-9, "$name, answer ${i + 1}")
            }
        }
    }
}
