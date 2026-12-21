package com.example.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * App-level credential helper used ONLY for Replace Mode content gating
 * (notifications, music controls, camera shortcut).
 *
 * IMPORTANT: This is NOT device security. System screen lock remains disabled
 * when the user opts into Replace Mode.
 */
object AppLockSecurity {

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "lockflow_app_pin_hmac_key"
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    data class PinHashRecord(
        val hashBase64: String,
        val saltBase64: String
    )

    /**
     * Progressive lockout backoff in milliseconds after consecutive failed attempts.
     */
    fun lockoutDelayMillis(failedAttempts: Int): Long = when {
        failedAttempts < 3 -> 0L
        failedAttempts == 3 -> 5_000L
        failedAttempts == 4 -> 15_000L
        failedAttempts == 5 -> 30_000L
        failedAttempts == 6 -> 60_000L
        else -> 300_000L
    }

    fun isLockedOut(lockoutUntilMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        return lockoutUntilMs > nowMs
    }

    fun remainingLockoutSeconds(lockoutUntilMs: Long, nowMs: Long = System.currentTimeMillis()): Long {
        return ((lockoutUntilMs - nowMs).coerceAtLeast(0L) + 999L) / 1000L
    }

    /**
     * Generates a salted PBKDF2 hash, optionally peppered with an Android Keystore HMAC key
     * when running on a real Android device (cleanly skipped on plain JVM unit tests).
     */
    fun hashPin(pin: String, saltBytes: ByteArray = generateSalt()): PinHashRecord {
        require(pin.length in 4..12) { "PIN must be 4 to 12 digits" }
        val derived = derivePbkdf2(pin, saltBytes)
        val finalBytes = pepperWithKeystoreIfAvailable(derived)
        return PinHashRecord(
            hashBase64 = Base64.encodeToString(finalBytes, Base64.NO_WRAP),
            saltBase64 = Base64.encodeToString(saltBytes, Base64.NO_WRAP)
        )
    }

    fun verifyPin(pin: String, expectedHashBase64: String?, saltBase64: String?): Boolean {
        if (expectedHashBase64.isNullOrBlank() || saltBase64.isNullOrBlank()) return false
        return runCatching {
            val salt = Base64.decode(saltBase64, Base64.NO_WRAP)
            val expected = Base64.decode(expectedHashBase64, Base64.NO_WRAP)
            val derived = derivePbkdf2(pin, salt)
            val candidate = pepperWithKeystoreIfAvailable(derived)
            MessageDigest.isEqual(expected, candidate)
        }.getOrDefault(false)
    }

    private fun generateSalt(): ByteArray = ByteArray(SALT_BYTES).also {
        SecureRandom().nextBytes(it)
    }

    private fun derivePbkdf2(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun pepperWithKeystoreIfAvailable(derivedKey: ByteArray): ByteArray {
        return runCatching {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val secretKey: SecretKey = if (keyStore.containsAlias(KEY_ALIAS)) {
                (keyStore.getKey(KEY_ALIAS, null) as SecretKey)
            } else {
                val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, KEYSTORE_PROVIDER)
                generator.init(
                    KeyGenParameterSpec.Builder(
                        KEY_ALIAS,
                        KeyProperties.PURPOSE_SIGN
                    ).build()
                )
                generator.generateKey()
            }
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(secretKey)
            mac.doFinal(derivedKey)
        }.getOrDefault(derivedKey)
    }
}
