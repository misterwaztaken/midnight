package com.kaz.midnight

import org.junit.Assert.assertEquals
import org.junit.Test

class LikePatternTest {

    @Test
    fun plainTextIsWrappedInWildcards() {
        assertEquals("%whales%", likeContainsPattern("whales"))
        assertEquals("%%", likeContainsPattern(""))
    }

    @Test
    fun percentIsEscaped() {
        assertEquals("%\\%%", likeContainsPattern("%"))
        assertEquals("%100\\% sure%", likeContainsPattern("100% sure"))
    }

    @Test
    fun underscoreIsEscaped() {
        assertEquals("%w\\_ales%", likeContainsPattern("w_ales"))
    }

    @Test
    fun backslashIsEscapedBeforeWildcards() {
        assertEquals("%a\\\\b\\%c\\_d%", likeContainsPattern("a\\b%c_d"))
    }
}
