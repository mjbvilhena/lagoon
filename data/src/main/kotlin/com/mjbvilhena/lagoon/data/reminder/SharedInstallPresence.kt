package com.mjbvilhena.lagoon.data.reminder

import android.content.Context
import com.mjbvilhena.lagoon.data.crypto.InstallIdFile
import com.mjbvilhena.lagoon.domain.reminder.InstallPresence
import com.mjbvilhena.lagoon.domain.reminder.mayWriteCheckIn
import java.io.File

/**
 * This phone's check-in and release marker. Other installs' check-ins arrive
 * only when Drive sync is in the build. Room schema stays 3.
 */
class SharedInstallPresence(
    context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val installIds = InstallIdFile(File(context.filesDir, INSTALL_ID_FILE))

    fun installId(): String =
        installIds
            .getOrCreate()
            .joinToString("") { byte -> "%02x".format(byte) }

    fun writeCheckIn(
        now: Long,
        holdsVaultKey: Boolean,
    ) {
        if (!mayWriteCheckIn(holdsVaultKey)) {
            return
        }
        prefs.edit().putLong(CHECK_IN, now).apply()
    }

    fun markReleased() {
        prefs
            .edit()
            .putBoolean(RELEASE, true)
            .putBoolean(SIGNED_IN, false)
            .apply()
    }

    fun presence(holdsVaultKey: Boolean): InstallPresence {
        val signedIn = prefs.getBoolean(SIGNED_IN, false)
        val released = prefs.getBoolean(RELEASE, false)
        val checkIn = if (prefs.contains(CHECK_IN)) prefs.getLong(CHECK_IN, 0L) else null
        return InstallPresence(
            installId = installId(),
            holdsVaultKey = holdsVaultKey,
            signedIn = signedIn,
            neverSignedIn = !signedIn && !released,
            releaseMarker = released,
            forgotten = prefs.getBoolean(FORGOTTEN, false),
            pendingDelete = prefs.getBoolean(PENDING_DELETE, false),
            checkInAt = if (holdsVaultKey) checkIn else null,
        )
    }

    private companion object {
        const val PREFS = "lagoon-install"
        const val CHECK_IN = "checkInAt"
        const val RELEASE = "releaseMarker"
        const val SIGNED_IN = "signedIn"
        const val FORGOTTEN = "forgotten"
        const val PENDING_DELETE = "pendingDelete"
        const val INSTALL_ID_FILE = "install-id"
    }
}
