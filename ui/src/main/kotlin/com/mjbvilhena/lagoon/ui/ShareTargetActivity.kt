package com.mjbvilhena.lagoon.ui

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.mjbvilhena.lagoon.domain.item.RESTORE
import com.mjbvilhena.lagoon.domain.item.SENSITIVE
import com.mjbvilhena.lagoon.domain.share.DECLINE_RESTORE
import com.mjbvilhena.lagoon.domain.share.PickerRow
import com.mjbvilhena.lagoon.domain.share.ShareInput
import com.mjbvilhena.lagoon.domain.share.ShareOutcome
import com.mjbvilhena.lagoon.domain.share.WHICH_ITEM
import java.time.Instant
import java.time.ZoneId

/** Share target. One tap stores a link, plain text, an image, or a PDF, or says that nothing was saved. */
class ShareTargetActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = SHARE_TARGET_NAME
        setTitle(SHARE_TARGET_NAME)
        applyScreenshotPolicy(protectContent = false, appLockEnabled = vault().appLockEnabled())
        showOutcome(
            (application as VaultHost).vault.receiveShare(
                shareInput(),
                now(),
                today(),
            ),
        )
    }

    private fun showOutcome(outcome: ShareOutcome) {
        when (outcome) {
            is ShareOutcome.Told -> {
                if (outcome.message == PASSPHRASE_REQUIRED) {
                    startActivity(Intent(this, PassphraseActivity::class.java))
                    finish()
                    return
                }
                showMessage(outcome.message)
            }
            is ShareOutcome.Updated -> {
                startActivity(
                    Intent(this, LauncherActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                )
                finish()
            }
            is ShareOutcome.ChooseItem -> showPicker(outcome.rows)
            is ShareOutcome.OfferRestore ->
                showRestoreOffer(
                    outcome.offer.itemId,
                    outcome.offer.title,
                    outcome.offer.sensitiveNeutral,
                )
        }
    }

    private fun showPicker(rows: List<PickerRow>) {
        val column = column()
        column.addView(label(WHICH_ITEM))
        val titlesShown =
            vault().sensitiveUnlocked() &&
                rows.any { row -> vault().item(row.itemId)?.sensitive == true }
        applyScreenshotPolicy(protectContent = titlesShown, appLockEnabled = vault().appLockEnabled())
        rows.forEach { row ->
            val visible =
                if (row.sensitiveNeutral) {
                    SENSITIVE
                } else {
                    row.title + " · " + row.typeLabel
                }
            column.addView(
                action(visible) {
                    showOutcome(vault().chooseRepeatItem(row.itemId, now(), today()))
                }.apply {
                    contentDescription = if (row.sensitiveNeutral) SENSITIVE else row.title
                },
            )
        }
        column.addView(
            action(DISMISS_PICKER) {
                showOutcome(vault().dismissRepeatPicker(now(), today()))
            },
        )
        setContentView(ScrollView(this).apply { addView(column) })
    }

    private fun showRestoreOffer(
        itemId: String,
        title: String,
        sensitiveNeutral: Boolean,
    ) {
        val titlesShown = !sensitiveNeutral && vault().item(itemId)?.sensitive == true
        applyScreenshotPolicy(protectContent = titlesShown, appLockEnabled = vault().appLockEnabled())
        val column = column()
        val visible = if (sensitiveNeutral) SENSITIVE else title
        column.addView(label(visible, if (sensitiveNeutral) SENSITIVE else title))
        column.addView(
            action(RESTORE) {
                showOutcome(vault().acceptRestoreOffer(now(), today()))
            },
        )
        column.addView(
            action(DECLINE_RESTORE) {
                showOutcome(vault().declineRestoreOffer(now(), today()))
            },
        )
        setContentView(ScrollView(this).apply { addView(column) })
    }

    private fun showMessage(message: String) {
        val text =
            TextView(this).apply {
                this.text = message
                contentDescription = message
                textSize = 20f
                setPadding(48, 48, 48, 48)
            }
        setContentView(text)
    }

    private fun shareInput(): ShareInput {
        val stream = streamUri()
        val text = sharedText()
        return ShareInput(
            mimeType = intent.type,
            text = text,
            subject = intent.getStringExtra(Intent.EXTRA_SUBJECT),
            streamScheme = stream?.scheme ?: uriScheme(text),
            streamAuthority = stream?.authority ?: uriAuthority(text),
            streamSizeBytes = null,
            sendingApp = callingPackage ?: referrer?.host,
            ownFileProviderAuthorities = ownFileProviderAuthorities(),
            streamUri = stream?.toString(),
        )
    }

    @Suppress("DEPRECATION")
    private fun streamUri(): Uri? {
        intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let { return it }
        val clip = intent.clipData ?: return null
        for (index in 0 until clip.itemCount) {
            clip.getItemAt(index).uri?.let { return it }
        }
        return null
    }

    private fun sharedText(): String? {
        intent.getStringExtra(Intent.EXTRA_TEXT)?.let { return it }
        val clip: ClipData = intent.clipData ?: return null
        for (index in 0 until clip.itemCount) {
            val value =
                clip
                    .getItemAt(index)
                    .coerceToText(this)
                    ?.toString()
            if (!value.isNullOrBlank()) {
                return value
            }
        }
        return null
    }

    private fun ownFileProviderAuthorities(): Set<String> {
        val appId = packageName
        val base = appId.removeSuffix(".debug")
        return setOf("$appId.fileprovider", "$base.fileprovider")
    }

    private fun vault(): VaultSession = (application as VaultHost).vault

    private fun column(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun label(
        text: String,
        name: String = text,
    ): TextView =
        TextView(this).apply {
            this.text = text
            contentDescription = name
        }

    private fun action(
        name: String,
        onClick: () -> Unit,
    ): Button =
        Button(this).apply {
            text = name
            contentDescription = name
            setOnClickListener { onClick() }
        }

    private fun now(): Long = Instant.now().toEpochMilli()

    private fun today(): String =
        Instant
            .now()
            .atZone(ZoneId.systemDefault())
            .toLocalDate()
            .toString()
}

internal const val SHARE_TARGET_NAME = "Lagoon"

internal const val DISMISS_PICKER = "dismiss"

private fun uriScheme(text: String?): String? {
    val trimmed = text?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) {
        return null
    }
    return runCatching { Uri.parse(trimmed).scheme }.getOrNull()
}

private fun uriAuthority(text: String?): String? {
    val trimmed = text?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) {
        return null
    }
    return runCatching { Uri.parse(trimmed).authority }.getOrNull()
}
