package com.kaz.midnight

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DreamFilterTest {

    @Test
    fun matchesPlainSubstring() {
        assertTrue(matchesDreamQuery("I flew over the ocean", "ocean"))
        assertFalse(matchesDreamQuery("I flew over the ocean", "desert"))
    }

    @Test
    fun matchesAsciiCaseInsensitively() {
        assertTrue(matchesDreamQuery("I met a WHALE", "whale"))
        assertTrue(matchesDreamQuery("I met a whale", "WHALE"))
    }

    @Test
    fun matchesAccentedTextCaseInsensitively() {
        assertTrue(matchesDreamQuery("Étoile filante", "étoile"))
        assertTrue(matchesDreamQuery("étoile filante", "ÉTOILE"))
        assertTrue(matchesDreamQuery("Un CAFÉ au lait", "café"))
        assertTrue(matchesDreamQuery("Über den Wolken", "über"))
    }

    @Test
    fun emptyQueryMatchesEverything() {
        assertTrue(matchesDreamQuery("anything", ""))
    }
}
