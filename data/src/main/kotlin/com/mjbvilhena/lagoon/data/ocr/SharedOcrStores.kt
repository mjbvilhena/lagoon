package com.mjbvilhena.lagoon.data.ocr

import android.content.Context
import com.mjbvilhena.lagoon.domain.ocr.OcrAcceptance
import com.mjbvilhena.lagoon.domain.ocr.OcrStatus
import com.mjbvilhena.lagoon.domain.ocr.OcrStatusStore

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

/** Phone-local OCR job state. Room schema stays version 3. */
class SharedOcrStatusStore(
    context: Context,
) : OcrStatusStore {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    override fun status(itemId: String): OcrStatus {
        val stored = prefs.getString(itemId, null) ?: return OcrStatus.NONE
        return runCatching { OcrStatus.valueOf(stored) }.getOrDefault(OcrStatus.NONE)
    }

    override fun setStatus(
        itemId: String,
        status: OcrStatus,
    ) {
        prefs.edit().putString(itemId, status.name).apply()
    }

    private companion object {
        const val PREFS = "ocr_status"
    }
}
