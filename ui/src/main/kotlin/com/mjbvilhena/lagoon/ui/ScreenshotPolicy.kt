package com.mjbvilhena.lagoon.ui

import android.app.Activity
import android.os.Build
import android.view.WindowManager

/**
 * FLAG_SECURE is per screen. App lock, on API 33 or newer, also blocks the
 * recents screenshot. App lock off restores recents screenshots.
 */
fun Activity.applyScreenshotPolicy(
    protectContent: Boolean,
    appLockEnabled: Boolean,
) {
    if (protectContent) {
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }
    if (Build.VERSION.SDK_INT >= 33) {
        setRecentsScreenshotEnabled(!appLockEnabled)
    }
}
