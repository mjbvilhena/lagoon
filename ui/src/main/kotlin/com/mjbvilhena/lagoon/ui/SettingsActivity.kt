package com.mjbvilhena.lagoon.ui

import android.app.Activity
import android.app.NotificationManager
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.mjbvilhena.lagoon.domain.reminder.parseReminderTime
import com.mjbvilhena.lagoon.domain.vault.HARDWARE_WARNING
import com.mjbvilhena.lagoon.domain.vault.SETTINGS

/** The hardware warning stays here. It is not a second accept gate. */
class SettingsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        show()
    }

    override fun onResume() {
        super.onResume()
        show()
    }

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
