package app.practicepal.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * A random 32-byte master key, stored wrapped by a non-exportable Android Keystore key.
 * Each database gets its own SQLCipher passphrase derived from it, so one student's file
 * cannot be opened with another's key.
 */
class DeviceKeys(private val context: Context) {
    private val prefs = context.getSharedPreferences("device_keys", Context.MODE_PRIVATE)
    private val master: ByteArray by lazy { loadOrCreate() }

    fun databasePassphrase(databaseName: String): ByteArray = hmac(master, "db:$databaseName")

    /** A stable, non-reversible file name for a student's database. */
    fun studentDatabaseName(studentId: String): String =
        "student_" + hmac(master, "student:$studentId").take(12).joinToString("") { "%02x".format(it) }

    private fun loadOrCreate(): ByteArray {
        val wrapped = prefs.getString(KEY_WRAPPED, null)
        val iv = prefs.getString(KEY_IV, null)
        if (wrapped != null && iv != null) {
            return unwrap(Base64.decode(wrapped, Base64.NO_WRAP), Base64.decode(iv, Base64.NO_WRAP))
        }
        val fresh = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val (cipherText, newIv) = wrap(fresh)
        prefs.edit()
            .putString(KEY_WRAPPED, Base64.encodeToString(cipherText, Base64.NO_WRAP))
            .putString(KEY_IV, Base64.encodeToString(newIv, Base64.NO_WRAP))
            .apply()
        return fresh
    }

    private fun wrap(plain: ByteArray): Pair<ByteArray, ByteArray> {
        if (noKeystore) return plain to ByteArray(0)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, wrappingKey())
        return cipher.doFinal(plain) to cipher.iv
    }

    private fun unwrap(cipherText: ByteArray, iv: ByteArray): ByteArray {
        if (noKeystore) return cipherText
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, wrappingKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(cipherText)
    }

    private fun wrappingKey(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private fun hmac(key: ByteArray, label: String): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(label.toByteArray())
        }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "practicepal_master_wrap"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_WRAPPED = "master_wrapped"
        const val KEY_IV = "master_iv"

        /** JVM screenshot tests (Robolectric) have no Android Keystore. Never true on a phone. */
        val noKeystore = Build.FINGERPRINT == "robolectric"
    }
}
