package app.practicepal

import app.practicepal.security.CardToken
import app.practicepal.security.StudentCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CardTokenTest {
    private val key = ByteArray(32) { it.toByte() }

    // Produced by content/cards.py's sign() with the same key, so the printer and the app agree.
    private val pythonAnanya = "PP1.Uy0wMDEKSVgtQQpBbmFueWE.peP7RjDx76BQy1h1FXN7dqTHqhkSxsV2n0X5gNyNHrE"
    private val pythonBengali = "PP1.Uy0wMDkKSVgtQgrgpoXgpqjgpqjgp43gpq_gpr4.H-HG_Q7WcNEmEYVR3jSsnPyM3hRjIPCI8P1ZzNFxgGE"

    @Test
    fun `matches tokens printed by cards py`() {
        assertEquals(pythonAnanya, CardToken.sign(StudentCard("S-001", "IX-A", "Ananya"), key))
        assertEquals(StudentCard("S-009", "IX-B", "অনন্যা"), CardToken.verify(pythonBengali, key))
    }

    @Test
    fun `round trips`() {
        val card = StudentCard("S-002", "IX-A", "Rahul")
        assertEquals(card, CardToken.verify(CardToken.sign(card, key), key))
    }

    @Test
    fun `rejects a tampered payload or signature`() {
        val parts = pythonAnanya.split('.')
        val otherPayload = CardToken.sign(StudentCard("S-002", "IX-A", "Rahul"), key).split('.')[1]
        assertNull(CardToken.verify("${parts[0]}.$otherPayload.${parts[2]}", key))
        assertNull(CardToken.verify("${parts[0]}.${parts[1]}.${parts[2].reversed()}", key))
    }

    @Test
    fun `rejects a card signed with another key`() {
        assertNull(CardToken.verify(pythonAnanya, ByteArray(32) { 7 }))
    }

    @Test
    fun `rejects junk`() {
        listOf("", "hello", "PP1.a.b", "PP2.Uy0wMDEKSVgtQQpBbmFueWE.x", "https://example.com").forEach {
            assertNull(it, CardToken.verify(it, key))
        }
    }
}
