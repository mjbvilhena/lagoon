package com.mjbvilhena.lagoon.ui

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.TextView
import com.mjbvilhena.lagoon.domain.share.ShareInput
import java.time.Instant
import java.time.ZoneId

/** Share target. One tap stores a link or plain text, or says that nothing was saved. */
class ShareTargetActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = SHARE_TARGET_NAME
        setTitle(SHARE_TARGET_NAME)
        val message =
            (application as VaultHost).vault.acceptShare(
                shareInput(),
                Instant.now().toEpochMilli(),
                Instant
                    .now()
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate()
                    .toString(),
            )
        if (message == PASSPHRASE_REQUIRED) {
            startActivity(Intent(this, PassphraseActivity::class.java))
            finish()
            return
        }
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
}

internal const val SHARE_TARGET_NAME = "Lagoon"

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
