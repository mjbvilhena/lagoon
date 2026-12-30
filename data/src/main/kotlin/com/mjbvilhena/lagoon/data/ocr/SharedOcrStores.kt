package com.mjbvilhena.lagoon.data.ocr

import android.content.Context
import com.mjbvilhena.lagoon.domain.ocr.OcrAcceptance

/**
 * US-07 acceptance is stored on the device. Production stays unaccepted until
 * that story provides the disclosure. This store does not invent that copy.
 */
class SharedOcrAcceptance(
    context: Context,
) : OcrAcceptance {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    override fun accepted(): Boolean = prefs.getBoolean(ACCEPTED, false)

    fun setAccepted(value: Boolean) {
        prefs.edit().putBoolean(ACCEPTED, value).apply()
    }

    private companion object {
        const val PREFS = "ocr_acceptance"
        const val ACCEPTED = "accepted"
    }
}

fun deleteLegacyOcrStatusPrefs(context: Context) {
    context.deleteSharedPreferences("ocr_status")
}
