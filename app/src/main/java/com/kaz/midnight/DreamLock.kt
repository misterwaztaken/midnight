package com.kaz.midnight

enum class LockMode { OFF, SELECT, FULL }

object DreamLock {
    var isUnlocked = false

    fun canView(mode: LockMode, dreamIsLocked: Boolean): Boolean {
        return when (mode) {
            LockMode.OFF -> true
            LockMode.FULL -> isUnlocked
            LockMode.SELECT -> isUnlocked || !dreamIsLocked
        }
    }
}
