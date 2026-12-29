package com.kaz.midnight

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
// import org.junit.Before
import org.junit.Test

class PasscodeTest {
    @Test
    fun rightPasscodeMatches() {
        val salt = Passcode.newSalt()
        val saved = Passcode.hash("1234", salt)

        assertTrue(Passcode.matches("1234", salt, saved))
    }

    @Test
    fun wrongPasscodeFails() {
        val salt = Passcode.newSalt()
        val saved = Passcode.hash("1234", salt)

        assertFalse(Passcode.matches("4321", salt, saved))
    }
}
