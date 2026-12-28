package com.mjbvilhena.lagoon.ui

import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.mjbvilhena.lagoon.domain.item.TRASH
import com.mjbvilhena.lagoon.domain.reminder.parseReminderTime
import com.mjbvilhena.lagoon.domain.vault.HARDWARE_WARNING
import com.mjbvilhena.lagoon.domain.vault.SETTINGS

/** The hardware warning stays here. It is not a second accept gate. */
class SettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyScreenshotPolicy(protectContent = false, appLockEnabled = vault().appLockEnabled())
        show()
    }

    override fun onResume() {
        super.onResume()
        applyScreenshotPolicy(protectContent = false, appLockEnabled = vault().appLockEnabled())
        show()
    }

    private fun vault(): VaultSession = (application as VaultHost).vault

    private fun show() {
        val vault = (application as VaultHost).vault
        val column =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
            }
        column.addView(label(SETTINGS))
        if (vault.settingsHardwareWarning()) {
            column.addView(label(HARDWARE_WARNING))
        }
        val defaultTime = vault.reminderDefault().label()
        column.addView(label("Reminder default time"))
        val timeField =
            EditText(this).apply {
                setText(defaultTime)
                contentDescription = "Reminder default time"
            }
        column.addView(timeField)
        column.addView(
            Button(this).apply {
                text = "Save reminder default"
                contentDescription = "Save reminder default"
                setOnClickListener {
                    parseReminderTime(timeField.text.toString())?.let { vault.setReminderDefault(it) }
                    show()
                }
            },
        )
        val notifications = if (notificationsOn()) "On" else "Off"
        column.addView(label("Notifications"))
        column.addView(label(notifications))
        column.addView(
            Button(this).apply {
                text = TRASH
                contentDescription = TRASH
                setOnClickListener { startActivity(Intent(this@SettingsActivity, TrashActivity::class.java)) }
            },
        )
        setContentView(ScrollView(this).apply { addView(column) })
    }

    private fun notificationsOn(): Boolean {
        val manager = getSystemService(NotificationManager::class.java)
        return manager.areNotificationsEnabled()
    }

    private fun label(value: String): TextView =
        TextView(this).apply {
            text = value
            contentDescription = value
        }
}
