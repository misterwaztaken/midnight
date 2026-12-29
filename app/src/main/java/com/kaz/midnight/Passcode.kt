package com.kaz.midnight

import android.content.Context
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import androidx.core.content.edit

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

    fun save(context: Context, passcode: String) {
        val salt = newSalt()
        val hashed = hash(passcode, salt)

        context.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit {
            putString("lock_salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            putString("lock_hash", Base64.encodeToString(hashed, Base64.NO_WRAP))
        }
    }

    fun check(context: Context, attempt: String): Boolean {
        val prefs = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)

        // nothing saved yet means nothing can match
        val saltText = prefs.getString("lock_salt", null) ?: return false
        val hashText = prefs.getString("lock_hash", null) ?: return false

        val salt = Base64.decode(saltText, Base64.NO_WRAP)
        val savedHash = Base64.decode(hashText, Base64.NO_WRAP)

        return matches(attempt, salt, savedHash)
    }
}
