package com.mjbvilhena.lagoon.domain.share

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenLookingTest {
    @Test
    fun everyNamedQueryParameterIsTokenLooking() {
        TOKEN_PARAMETER_NAMES.forEach { name ->
            assertTrue(name, isTokenLooking("https://example.com/notes/1?$name=abc"))
            assertTrue(name.uppercase(), isTokenLooking("https://example.com/notes/1?${name.uppercase()}=abc"))
        }
    }

    @Test
    fun fragmentParametersAreTokenLooking() {
        TOKEN_PARAMETER_NAMES.forEach { name ->
            assertTrue(name, isTokenLooking("https://example.com/notes/1#$name=abc"))
            assertTrue(name, isTokenLooking("https://example.com/notes/1#${name.uppercase()}=abc"))
        }
        assertTrue(isTokenLooking("https://example.com/callback#access_token=abc"))
    }

    @Test
    fun userInfoPasswordIsTokenLooking() {
        assertTrue(isTokenLooking("https://miguel:secret@example.com/notes/1"))
    }

    @Test
    fun aJwtValueIsTokenLooking() {
        assertTrue(isTokenLooking("https://example.com/notes/1?state=eyJhbGciOi"))
        assertTrue(isTokenLooking("https://example.com/notes/1#payload=xxeyJyy"))
        assertTrue(isTokenLooking("https://example.com/eyJhbGciOiJIUzI1NiJ9"))
    }

    @Test
    fun aLongMixedPathOrValueIsTokenLooking() {
        val mixed = "abcd1234abcd1234abcd1234"
        assertTrue(isTokenLooking("https://example.com/$mixed"))
        assertTrue(isTokenLooking("https://example.com/notes/1?q=$mixed"))
        assertTrue(isTokenLooking("https://example.com/notes/1#q=$mixed"))
    }

    @Test
    fun namedPathSegmentsAreTokenLooking() {
        TOKEN_PATHS.forEach { segment ->
            assertTrue(segment, isTokenLooking("https://example.com/$segment/now"))
            assertTrue(segment, isTokenLooking("https://example.com/${segment.uppercase()}"))
        }
    }

    @Test
    fun ordinaryPublicPagesAreNotTokenLooking() {
        assertFalse(isTokenLooking("https://example.com/notes/1"))
        assertFalse(isTokenLooking("https://example.com/how-to-make-sourdough-bread-at-home"))
        assertFalse(isTokenLooking("https://example.com/how-to-fix-a-leaking-tap-2026"))
    }

    private companion object {
        val TOKEN_PARAMETER_NAMES =
            listOf(
                "token",
                "access_token",
                "id_token",
                "auth",
                "key",
                "api_key",
                "sig",
                "signature",
                "code",
                "otp",
                "session",
                "sid",
                "secret",
                "password",
                "X-Amz-Signature",
                "X-Amz-Credential",
                "X-Goog-Signature",
            )
        val TOKEN_PATHS =
            listOf(
                "reset",
                "verify",
                "magic",
                "confirm",
                "unsubscribe",
                "login",
                "invite",
                "activate",
                "signin",
                "callback",
                "oauth",
            )
    }
}
