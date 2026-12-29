package com.kaz.midnight

import android.content.Context
import androidx.core.content.edit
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

    fun saveMode(context: Context, mode: LockMode) {
        context.getSharedPreferences("prefs", Context.MODE_PRIVATE).edit {
            putString("lock_mode", mode.name)
        }
    }

    fun loadMode(context: Context): LockMode {
        val prefs = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)
        val name = prefs.getString("lock_mode", null) ?: "OFF"
        return LockMode.valueOf(name)
    }
}
