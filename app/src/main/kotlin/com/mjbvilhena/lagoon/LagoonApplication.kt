package com.mjbvilhena.lagoon

import android.app.Application
import com.mjbvilhena.lagoon.data.capture.ShareIntake
import com.mjbvilhena.lagoon.data.crypto.AesGcmKeyCheck
import com.mjbvilhena.lagoon.data.crypto.AndroidVaultWrap
import com.mjbvilhena.lagoon.data.crypto.Argon2RootDeriver
import com.mjbvilhena.lagoon.data.crypto.AssetCommonPasswords
import com.mjbvilhena.lagoon.data.crypto.FileVaultKeyStore
import com.mjbvilhena.lagoon.data.reminder.AndroidReminderAlarms
import com.mjbvilhena.lagoon.data.reminder.ReminderHost
import com.mjbvilhena.lagoon.data.reminder.ReminderNotifier
import com.mjbvilhena.lagoon.data.reminder.SharedReminderSettings
import com.mjbvilhena.lagoon.domain.vault.SALT_BYTES
import com.mjbvilhena.lagoon.domain.vault.VaultKeySetup
import com.mjbvilhena.lagoon.ui.VaultHost
import com.mjbvilhena.lagoon.ui.VaultSession
import java.security.SecureRandom

open class LagoonApplication :
    Application(),
    VaultHost,
    ReminderHost {
    override val vault: VaultSession by lazy { newVault() }

    override fun onReminderAlarm(itemId: String) {
        vault.deliverReminder(itemId)
    }

    protected open fun newVault(): VaultSession {
        val keys =
            VaultKeySetup(
                deriver = Argon2RootDeriver(),
                wrapper = AndroidVaultWrap(),
                check = AesGcmKeyCheck(),
                store = FileVaultKeyStore(this),
                passwords = AssetCommonPasswords(this),
                clock = { System.currentTimeMillis() },
                salts = {
                    val salt = ByteArray(SALT_BYTES)
                    SecureRandom().nextBytes(salt)
                    salt
                },
            )
        val intake = ShareIntake(this)
        return RoomVaultSession(
            SwitchingVaultStore(this),
            keys,
            inspectShare = intake::resolve,
            alarms = AndroidReminderAlarms(this),
            reminderSettings = SharedReminderSettings(this),
            notifier = ReminderNotifier(this) { item -> reminderTapIntent(this, item) },
        )
    }
}
