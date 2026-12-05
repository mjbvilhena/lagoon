package com.mjbvilhena.lagoon.data.crypto

import com.mjbvilhena.lagoon.domain.vault.ROOT_KEY_BYTES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PurposeSubkeysTest {
    @Test
    fun fourPurposesAreDistinctAndAreNotTheRoot() {
        val root = ByteArray(ROOT_KEY_BYTES) { index -> (index + 1).toByte() }
        val keys = SubkeyPurpose.entries.map { purposeSubkey(root, it) }
        keys.forEach { subkey ->
            assertEquals(ROOT_KEY_BYTES, subkey.size)
            assertFalse(subkey.contentEquals(root))
        }
        assertEquals(keys.size, keys.map { it.toList() }.toSet().size)
        val again = purposeSubkey(root, SubkeyPurpose.DATABASE)
        assertEquals(keys[0].toList(), again.toList())
    }
}
