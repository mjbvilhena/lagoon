package com.mjbvilhena.lagoon.domain.reminder

/**
 * One install as US-55 "which device posts" sees it.
 * [checkInAt] is counted only when [holdsVaultKey] is true.
 */
data class InstallPresence(
    val installId: String,
    val holdsVaultKey: Boolean,
    val signedIn: Boolean,
    val neverSignedIn: Boolean,
    val releaseMarker: Boolean,
    val forgotten: Boolean,
    val pendingDelete: Boolean,
    val checkInAt: Long?,
) {
    init {
        require(installId.isNotEmpty())
    }
}

/** A check-in is written only once that install holds the vault key. */
fun mayWriteCheckIn(holdsVaultKey: Boolean): Boolean = holdsVaultKey

/**
 * The install that posts a reminder or an expiry, or null when none may post.
 * Drive sync of other installs is not required for this rule.
 */
fun whichInstallPosts(installs: List<InstallPresence>): String? {
    val keyed =
        installs.filter { install ->
            install.holdsVaultKey && !install.forgotten && !install.pendingDelete && !install.releaseMarker
        }
    val signedIn = keyed.filter { it.signedIn }
    val candidates =
        if (signedIn.isNotEmpty()) {
            signedIn
        } else {
            keyed.filter { it.neverSignedIn }
        }
    if (candidates.isEmpty()) {
        return null
    }
    if (candidates.size == 1) {
        return candidates.single().installId
    }
    return candidates
        .sortedWith(
            compareByDescending<InstallPresence> { it.checkInAt ?: Long.MIN_VALUE }
                .thenBy { it.installId },
        ).first()
        .installId
}

fun thisInstallPosts(
    installs: List<InstallPresence>,
    thisInstallId: String,
): Boolean = whichInstallPosts(installs) == thisInstallId
