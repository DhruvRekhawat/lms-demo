package app.practicepal.security

import java.nio.charset.StandardCharsets.UTF_8
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** What a printed student QR card says once its signature checks out. */
data class StudentCard(val studentId: String, val classId: String, val displayName: String)

/**
 * The QR card format: `PP1.<payload>.<signature>`, both base64url without padding.
 * The payload is `studentId \n classId \n displayName` in UTF-8; the signature is
 * HMAC-SHA256 over `PP1.<payload>` with the demo card key. content/cards.py writes the same format.
 */
object CardToken {
    private const val PREFIX = "PP1"
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()

    fun sign(card: StudentCard, key: ByteArray): String {
        require(listOf(card.studentId, card.classId, card.displayName).none { '\n' in it }) { "fields cannot contain newlines" }
        val payload = encoder.encodeToString("${card.studentId}\n${card.classId}\n${card.displayName}".toByteArray(UTF_8))
        val signed = "$PREFIX.$payload"
        return "$signed.${encoder.encodeToString(hmac(key, signed))}"
    }

    /** Returns the card if the token is well formed and correctly signed, otherwise null. */
    fun verify(token: String, key: ByteArray): StudentCard? {
        val parts = token.trim().split('.')
        if (parts.size != 3 || parts[0] != PREFIX) return null
        val signature = runCatching { decoder.decode(parts[2]) }.getOrNull() ?: return null
        if (!MessageDigest.isEqual(signature, hmac(key, "${parts[0]}.${parts[1]}"))) return null
        val fields = runCatching { String(decoder.decode(parts[1]), UTF_8) }.getOrNull()?.split('\n') ?: return null
        if (fields.size != 3 || fields.any { it.isBlank() }) return null
        return StudentCard(fields[0], fields[1], fields[2])
    }

    fun hexKey(hex: String): ByteArray {
        require(hex.length % 2 == 0 && hex.isNotEmpty()) { "card key must be non-empty hex" }
        return ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    private fun hmac(key: ByteArray, data: String): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(data.toByteArray(UTF_8))
        }
}
