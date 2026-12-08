package app.practicepal.security

import android.content.SharedPreferences
import android.os.SystemClock
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** The teacher-mode PIN: set on first entry, stored as a salted PBKDF2 hash, with a short lockout. */
class TeacherPin(private val prefs: SharedPreferences) {
    private var failures = 0
    private var lockedUntil = 0L

    val isSet: Boolean get() = prefs.contains(KEY_HASH)

    fun set(pin: String) {
        require(isValid(pin)) { "PIN must be 4 to 6 digits" }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs.edit()
            .putString(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_HASH, Base64.encodeToString(hash(pin, salt), Base64.NO_WRAP))
            .apply()
    }

    /** Seconds left in a lockout after repeated wrong PINs, or 0. */
    fun lockoutSeconds(): Long = maxOf(0L, (lockedUntil - SystemClock.elapsedRealtime() + 999) / 1000)

    fun check(pin: String): Boolean {
        if (lockoutSeconds() > 0) return false
        val salt = prefs.getString(KEY_SALT, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return false
        val expected = prefs.getString(KEY_HASH, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return false
        val ok = MessageDigest.isEqual(hash(pin, salt), expected)
        if (ok) {
            failures = 0
        } else if (++failures >= MAX_FAILURES) {
            failures = 0
            lockedUntil = SystemClock.elapsedRealtime() + LOCKOUT_MS
        }
        return ok
    }

    companion object {
        private const val KEY_SALT = "teacher_pin_salt"
        private const val KEY_HASH = "teacher_pin_hash"
        private const val MAX_FAILURES = 5
        private const val LOCKOUT_MS = 30_000L

        fun isValid(pin: String) = pin.length in 4..6 && pin.all { it in '0'..'9' }

        private fun hash(pin: String, salt: ByteArray): ByteArray =
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(PBEKeySpec(pin.toCharArray(), salt, 20_000, 256))
                .encoded
    }
}
