package com.mjbvilhena.lagoon.domain.reminder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceElectionTest {
    @Test
    fun newestCheckInAmongSignedInInstallsThatHoldTheKeyPosts() {
        val older = signedIn("install-a", checkInAt = 1_000L)
        val newer = signedIn("install-b", checkInAt = 2_000L)
        assertEquals("install-b", whichInstallPosts(listOf(older, newer)))
        assertFalse(thisInstallPosts(listOf(older, newer), "install-a"))
        assertTrue(thisInstallPosts(listOf(older, newer), "install-b"))
    }

    @Test
    fun aSoleSignedInInstallThatHoldsTheKeyAlwaysPosts() {
        val sole = signedIn("only", checkInAt = 1L)
        assertEquals("only", whichInstallPosts(listOf(sole)))
        val ancient = signedIn("only", checkInAt = 0L)
        assertEquals("only", whichInstallPosts(listOf(ancient)))
        val neverCheckedIn = signedIn("only", checkInAt = null)
        assertEquals("only", whichInstallPosts(listOf(neverCheckedIn)))
    }

    @Test
    fun equalCheckInsBreakTiesByLowerInstallId() {
        val higher = signedIn("install-b", checkInAt = 5_000L)
        val lower = signedIn("install-a", checkInAt = 5_000L)
        assertEquals("install-a", whichInstallPosts(listOf(higher, lower)))
        assertTrue("install-a" < "install-b")
    }

    @Test
    fun aCheckInIsWrittenAndCountedOnlyOnceTheInstallHoldsTheVaultKey() {
        assertFalse(mayWriteCheckIn(holdsVaultKey = false))
        assertTrue(mayWriteCheckIn(holdsVaultKey = true))
        val keyed = signedIn("keyed", checkInAt = 1_000L)
        val unkeyed = signedIn("newer-unkeyed", checkInAt = 9_000L).copy(holdsVaultKey = false)
        assertEquals("keyed", whichInstallPosts(listOf(keyed, unkeyed)))
    }

    @Test
    fun forgottenInstallsAndPendingDeletesAreNotCounted() {
        val forgotten = signedIn("forgotten", checkInAt = 9_000L).copy(forgotten = true)
        val pending = signedIn("pending", checkInAt = 8_000L).copy(pendingDelete = true)
        val live = signedIn("live", checkInAt = 1_000L)
        assertEquals("live", whichInstallPosts(listOf(forgotten, pending, live)))
        assertNull(whichInstallPosts(listOf(forgotten, pending)))
    }

    @Test
    fun aSignedOutInstallWithAReleaseMarkerDoesNotPost() {
        val signedOut =
            signedIn("gone", checkInAt = 9_000L).copy(
                signedIn = false,
                neverSignedIn = false,
                releaseMarker = true,
            )
        assertNull(whichInstallPosts(listOf(signedOut)))
        val local = neverSignedIn("local", checkInAt = 1_000L)
        assertEquals("local", whichInstallPosts(listOf(signedOut, local)))
    }

    @Test
    fun aNeverSignedInInstallWithNoReleaseMarkerStillPosts() {
        val local = neverSignedIn("fresh", checkInAt = 1_000L)
        assertEquals("fresh", whichInstallPosts(listOf(local)))
        assertTrue(thisInstallPosts(listOf(local), "fresh"))
    }

    @Test
    fun aNewInstallWithoutTheKeyPostsNothing() {
        val fresh =
            neverSignedIn("new", checkInAt = null).copy(
                holdsVaultKey = false,
            )
        assertNull(whichInstallPosts(listOf(fresh)))
        assertFalse(thisInstallPosts(listOf(fresh), "new"))
        val ready = neverSignedIn("new", checkInAt = 2_000L)
        assertEquals("new", whichInstallPosts(listOf(ready)))
    }

    @Test
    fun twoInstallsPickTheNewerCheckIn() {
        val day = 24L * 60L * 60L * 1000L
        val installA = signedIn("A", checkInAt = 10L * day)
        val installB = signedIn("B", checkInAt = 11L * day)
        assertEquals("B", whichInstallPosts(listOf(installA, installB)))
    }

    private fun signedIn(
        id: String,
        checkInAt: Long?,
    ): InstallPresence =
        InstallPresence(
            installId = id,
            holdsVaultKey = true,
            signedIn = true,
            neverSignedIn = false,
            releaseMarker = false,
            forgotten = false,
            pendingDelete = false,
            checkInAt = checkInAt,
        )

    private fun neverSignedIn(
        id: String,
        checkInAt: Long?,
    ): InstallPresence =
        InstallPresence(
            installId = id,
            holdsVaultKey = true,
            signedIn = false,
            neverSignedIn = true,
            releaseMarker = false,
            forgotten = false,
            pendingDelete = false,
            checkInAt = checkInAt,
        )
}
