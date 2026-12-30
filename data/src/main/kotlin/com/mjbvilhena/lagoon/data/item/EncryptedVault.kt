package com.mjbvilhena.lagoon.data.item

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import com.mjbvilhena.lagoon.data.crypto.SubkeyPurpose
import com.mjbvilhena.lagoon.data.crypto.purposeSubkey
import com.mjbvilhena.lagoon.domain.vault.ROOT_KEY_BYTES
import com.mjbvilhena.lagoon.domain.vault.wipe
import net.zetetic.database.sqlcipher.SQLiteConnection
import net.zetetic.database.sqlcipher.SQLiteDatabaseHook
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File

const val VAULT_DATABASE_NAME = "vault.db"

const val VAULT_GENERATION = 1L

/**
 * Statements run after the raw-key pragma. `kdf_iter` is not one of them.
 * HMAC is turned on explicitly. `temp_store` is MEMORY, which SQLCipher reports as 2.
 */
internal val SQLCIPHER_POST_KEY =
    listOf(
        "PRAGMA temp_store = MEMORY",
        "PRAGMA cipher_use_hmac = ON",
    )

/**
 * Opens the on-disk vault with Room on `net.zetetic:sqlcipher-android`.
 * The password passed to the library is empty. The database subkey is the
 * ADR-0006 hex pragma, set before SQLCipher's own key call.
 * In-memory rows are not read and are not copied.
 */
fun openEncryptedVault(
    context: Context,
    root: ByteArray,
    name: String = VAULT_DATABASE_NAME,
): VaultDatabase {
    val file = context.getDatabasePath(name)
    if (file.isPlaintextSqlite()) {
        throw IllegalStateException("refusing to open a plaintext vault database")
    }
    System.loadLibrary("sqlcipher")
    val subkey = purposeSubkey(root, SubkeyPurpose.DATABASE)
    try {
        val factory = sqlCipherSupportFactory(subkey)
        return try {
            val database =
                Room
                    .databaseBuilder(context, VaultDatabase::class.java, name)
                    .openHelperFactory(factory)
                    .addMigrations(ITEM_MIGRATION_1_2, ITEM_MIGRATION_2_3, ITEM_MIGRATION_3_4)
                    .addCallback(EmptyVaultGeneration)
                    .allowMainThreadQueries()
                    .build()
            database.prepareSearch()
            database
        } catch (error: RuntimeException) {
            if (mentionsRawKey(error)) {
                throw IllegalStateException("the encrypted vault did not open")
            }
            throw error
        }
    } finally {
        subkey.wipe()
    }
}

internal fun databaseKeyPragma(subkey: ByteArray): String {
    require(subkey.size == ROOT_KEY_BYTES)
    val hex = subkey.joinToString(separator = "") { byte -> "%02x".format(byte) }
    require(hex.length == 64)
    require(hex.all { it in '0'..'9' || it in 'a'..'f' })
    return "PRAGMA key = \"x'$hex'\""
}

internal fun sqlCipherSupportFactory(subkey: ByteArray): SupportSQLiteOpenHelper.Factory {
    val hook = RawKeyHook(databaseKeyPragma(subkey))
    return SupportOpenHelperFactory(ByteArray(0), hook, false)
}

fun closeVault(database: VaultDatabase) {
    database.close()
}

fun VaultDatabase.vaultGeneration(): Long {
    val db = openHelper.writableDatabase
    db.query("SELECT generation FROM vault_generation WHERE id = 1").use { cursor ->
        check(cursor.moveToFirst()) { "the vault generation row is missing" }
        return cursor.getLong(0)
    }
}

internal fun File.isPlaintextSqlite(): Boolean {
    if (!isFile || length() < 15) {
        return false
    }
    val header = ByteArray(15)
    inputStream().use { stream ->
        if (stream.read(header) != 15) {
            return false
        }
    }
    return header.decodeToString() == "SQLite format 3"
}

private class RawKeyHook(
    private val pragma: String,
) : SQLiteDatabaseHook {
    override fun preKey(connection: SQLiteConnection) {
        connection.executeRaw(pragma, null, null)
    }

    override fun postKey(connection: SQLiteConnection) {
        SQLCIPHER_POST_KEY.forEach { sql ->
            connection.execute(sql, null, null)
        }
    }
}

private object EmptyVaultGeneration : RoomDatabase.Callback() {
    override fun onOpen(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS vault_generation (" +
                "id INTEGER NOT NULL, generation INTEGER NOT NULL, PRIMARY KEY(id))",
        )
        db.query("SELECT generation FROM vault_generation WHERE id = 1").use { cursor ->
            if (!cursor.moveToFirst()) {
                db.execSQL(
                    "INSERT INTO vault_generation (id, generation) VALUES (1, $VAULT_GENERATION)",
                )
            }
        }
    }
}

private fun mentionsRawKey(error: Throwable?): Boolean {
    var current = error
    while (current != null) {
        val message = current.message ?: ""
        if (message.contains("PRAGMA key") || message.contains("x'")) {
            return true
        }
        current = current.cause
    }
    return false
}
