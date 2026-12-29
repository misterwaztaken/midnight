package com.kaz.midnight

import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object Passcode {
    // random bytes, so the same passcode doesn't always give the same hash
    fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    fun hash(passcode: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(passcode.toCharArray(), salt, 100_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
            .generateSecret(spec)
            .encoded
    }

    fun matches(attempt: String, salt: ByteArray, savedHash: ByteArray): Boolean {
        val attemptHash = hash(attempt, salt)
        return (attemptHash.contentEquals(savedHash))
    }
}
