package com.mjbvilhena.lagoon

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import com.mjbvilhena.lagoon.data.capture.ShareIntake
import com.mjbvilhena.lagoon.data.crypto.AesGcmKeyCheck
import com.mjbvilhena.lagoon.data.crypto.AndroidVaultWrap
import com.mjbvilhena.lagoon.data.crypto.Argon2RootDeriver
import com.mjbvilhena.lagoon.data.crypto.AssetCommonPasswords
import com.mjbvilhena.lagoon.data.crypto.FileVaultKeyStore
import com.mjbvilhena.lagoon.data.crypto.InstallIdFile
import com.mjbvilhena.lagoon.data.ocr.DatabaseOcrStatusStore
import com.mjbvilhena.lagoon.data.ocr.EncryptedAttachmentStore
import com.mjbvilhena.lagoon.data.ocr.IsolatedPdfPages
import com.mjbvilhena.lagoon.data.ocr.MlKitGate
import com.mjbvilhena.lagoon.data.ocr.MlKitTextRecognizer
import com.mjbvilhena.lagoon.data.ocr.OcrHost
import com.mjbvilhena.lagoon.data.ocr.SharedOcrAcceptance
import com.mjbvilhena.lagoon.data.ocr.WorkManagerOcrScheduler
import com.mjbvilhena.lagoon.data.ocr.deleteLegacyOcrStatusPrefs
import com.mjbvilhena.lagoon.data.preview.SafePreviewFetch
import com.mjbvilhena.lagoon.data.preview.SharedPreviewChoices
import com.mjbvilhena.lagoon.data.reminder.AndroidReminderAlarms
import com.mjbvilhena.lagoon.data.reminder.ReminderHost
import com.mjbvilhena.lagoon.data.reminder.ReminderNotifier
import com.mjbvilhena.lagoon.data.reminder.ReminderRescheduleHost
import com.mjbvilhena.lagoon.data.reminder.ReminderRescheduleReceiver
import com.mjbvilhena.lagoon.data.reminder.SharedInstallPresence
import com.mjbvilhena.lagoon.data.reminder.SharedReminderSettings
import com.mjbvilhena.lagoon.data.reminder.notificationsAllowed
import com.mjbvilhena.lagoon.data.vault.SharedAppLockSettings
import com.mjbvilhena.lagoon.domain.ocr.OcrStatus
import com.mjbvilhena.lagoon.domain.reminder.thisInstallPosts
import com.mjbvilhena.lagoon.domain.vault.SALT_BYTES
import com.mjbvilhena.lagoon.domain.vault.VaultKeySetup
import com.mjbvilhena.lagoon.domain.vault.VaultPhase
import com.mjbvilhena.lagoon.ui.VaultHost
import com.mjbvilhena.lagoon.ui.VaultSession
import java.io.File
import java.security.SecureRandom

open class LagoonApplication :
    Application(),
    VaultHost,
    ReminderHost,
    ReminderRescheduleHost,
    OcrHost {
    override val vault: VaultSession by lazy { newVault() }

    private val clockReceiver = ReminderRescheduleReceiver()
    private var startedActivities = 0

    override fun onCreate() {
        super.onCreate()
        registerClockReceiver()
        registerActivityLifecycleCallbacks(backgroundLock)
        vault.refreshReminders()
    }

    private val backgroundLock =
        object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(
                activity: Activity,
                savedInstanceState: Bundle?,
            ) = Unit

            override fun onActivityStarted(activity: Activity) {
                startedActivities += 1
            }

            override fun onActivityResumed(activity: Activity) = Unit

            override fun onActivityPaused(activity: Activity) = Unit

            override fun onActivityStopped(activity: Activity) {
                startedActivities -= 1
                if (startedActivities <= 0) {
                    startedActivities = 0
                    vault.lockSensitive()
                }
            }

            override fun onActivitySaveInstanceState(
                activity: Activity,
                outState: Bundle,
            ) = Unit

            override fun onActivityDestroyed(activity: Activity) = Unit
        }

    override fun onReminderAlarm(itemId: String) {
        vault.deliverReminder(itemId)
    }

    override fun onReminderReschedule() {
        vault.refreshReminders()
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
        val presence = SharedInstallPresence(this)
        val appLock = SharedAppLockSettings(this)
        val acceptance = SharedOcrAcceptance(this)
        deleteLegacyOcrStatusPrefs(this)
        lateinit var session: RoomVaultSession
        session =
            RoomVaultSession(
                SwitchingVaultStore(this),
                keys,
                inspectShare = intake::resolve,
                alarms = AndroidReminderAlarms(this),
                reminderSettings = SharedReminderSettings(this),
                notifier = ReminderNotifier(this) { item -> reminderTapIntent(this, item) },
                appLockEnabled = appLock.enabled(),
                notificationsAllowed = { notificationsAllowed(this) },
                thisInstallPosts = {
                    val ready = keys.phase() == VaultPhase.READY
                    val self = presence.presence(ready)
                    thisInstallPosts(listOf(self), self.installId)
                },
                writeCheckIn = { now ->
                    presence.writeCheckIn(now, keys.phase() == VaultPhase.READY)
                },
                previewFetcher = SafePreviewFetch(),
                previewChoices = SharedPreviewChoices(this),
                attachments =
                    EncryptedAttachmentStore(
                        File(filesDir, "attachments"),
                        keys,
                        InstallIdFile(File(filesDir, "install-id")),
                    ),
                ocrAcceptance = acceptance,
                ocrStatuses = DatabaseOcrStatusStore { session.items() },
                ocrScheduler = WorkManagerOcrScheduler(this),
                recognizer = MlKitTextRecognizer(MlKitGate(this, acceptance)),
                pdfPages = IsolatedPdfPages(this),
                readShareBytes = { input ->
                    intake.readBytes(input.streamUri, input.mimeType, input.ownFileProviderAuthorities)
                },
            )
        return session
    }

    override fun runOcr(itemId: String): OcrStatus {
        val session = vault as? RoomVaultSession ?: return OcrStatus.NONE
        return session.runOcr(itemId)
    }

    private fun registerClockReceiver() {
        val filter = IntentFilter(Intent.ACTION_TIME_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(clockReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(clockReceiver, filter)
        }
    }
}
