package com.kaz.midnight

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

// FALSE fullModeHidesDreamsWhileLocked() - in Full mode, while locked, even normal dreams should not be visible
// FALSE fullModeHidesLockedDreamsWhileLocked() - in Full mode, while locked, specific locked dreams shouldn't be visible
//  - useful if a user switches from select to full and we don't clean up afterwards for some reason??
// TRUE selectModeShowsNormalDreamsWhileLocked() - in Select mode, we should still be able to see normal dreams
// FALSE selectModeHidesLockedDreamsWhileLocked() - in Select mode, we should not be able to see dreams that are locked


class DreamLockTest {
    // runs before every test, so each one starts locked
    @Before
    fun lock() {
        DreamLock.isUnlocked = false
    }

    @Test
    fun fullModeHidesDreamsWhileLocked() {
        assertFalse(DreamLock.canView(LockMode.FULL, dreamIsLocked = false))
    }

    @Test
    fun fullModeHidesLockedDreamsWhileLocked() {
        assertFalse(DreamLock.canView(LockMode.FULL, dreamIsLocked = true))
    }

    @Test
    fun selectModeShowsNormalDreamsWhileLocked() {
        assertTrue(DreamLock.canView(LockMode.SELECT, dreamIsLocked = false))
    }

    @Test
    fun selectModeHidesLockedDreamsWhileLocked() {
        assertFalse(DreamLock.canView(LockMode.SELECT, dreamIsLocked = true))
    }

    @Test
    fun fullModeLockedDreamShowsAfterUnlocking() {
        DreamLock.isUnlocked = true
        assertTrue(DreamLock.canView(LockMode.FULL, dreamIsLocked = true))
        DreamLock.isUnlocked = false
    }

    @Test
    fun selectModeLockedDreamShowsAfterUnlocking() {
        DreamLock.isUnlocked = true
        assertTrue(DreamLock.canView(LockMode.SELECT, dreamIsLocked = true))
        DreamLock.isUnlocked = false
    }
}
