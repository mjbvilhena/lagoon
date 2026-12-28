package com.mjbvilhena.lagoon.data.vault

import android.content.Context

/** Phone preference for the optional app lock. Off until he turns it on. */
class SharedAppLockSettings(
    context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun enabled(): Boolean = prefs.getBoolean(ENABLED, false)

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(ENABLED, enabled).apply()
    }

    private companion object {
        const val PREFS = "lagoon-app-lock"
        const val ENABLED = "enabled"
    }
}

class MemoryAppLockSettings(
    initial: Boolean = false,
) {
    private var enabled = initial

    fun enabled(): Boolean = enabled

    fun setEnabled(enabled: Boolean) {
        this.enabled = enabled
    }
}
