package com.mjbvilhena.lagoon.data.item

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.mjbvilhena.lagoon.data.crypto.SubkeyPurpose
import com.mjbvilhena.lagoon.data.crypto.purposeSubkey
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class EncryptedVaultTest {
    private val root = ByteArray(32) { index -> (index + 8).toByte() }

    @Test
    fun theRoomFactoryPassesAnEmptyPasswordAndTheHexPragma() {
        val subkey = purposeSubkey(root, SubkeyPurpose.DATABASE)
        val pragma = databaseKeyPragma(subkey)
        assertTrue(pragma.startsWith("PRAGMA key = \"x'"))
        assertEquals(64, pragma.removePrefix("PRAGMA key = \"x'").removeSuffix("'\"").length)
        assertFalse(SQLCIPHER_POST_KEY.any { it.contains("kdf_iter") })
        assertTrue(SQLCIPHER_POST_KEY.contains("PRAGMA temp_store = MEMORY"))
        assertTrue(SQLCIPHER_POST_KEY.contains("PRAGMA cipher_use_hmac = ON"))
        val factory = sqlCipherSupportFactory(subkey) as SupportOpenHelperFactory
        val passwordField = SupportOpenHelperFactory::class.java.getDeclaredField("password")
        passwordField.isAccessible = true
        val password = passwordField.get(factory) as ByteArray
        assertEquals(0, password.size)
        val hookField = SupportOpenHelperFactory::class.java.getDeclaredField("hook")
        hookField.isAccessible = true
        val hook = hookField.get(factory)
        val pragmaField = hook.javaClass.getDeclaredField("pragma")
        pragmaField.isAccessible = true
        assertEquals(pragma, pragmaField.get(hook))
    }

    @Test
    fun aPlaintextDatabaseIsRefusedAndLeftInPlace() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val plain = context.getDatabasePath("plain.db")
        plain.parentFile?.mkdirs()
        val sqlite = SQLiteDatabase.openOrCreateDatabase(plain, null)
        sqlite.execSQL("CREATE TABLE item (id TEXT)")
        sqlite.close()
        val before = plain.readBytes()
        assertThrows(IllegalStateException::class.java) {
            openEncryptedVault(context, root, "plain.db")
        }
        assertTrue(plain.readBytes().contentEquals(before))
        assertTrue(plain.isPlaintextSqlite())
    }
}
