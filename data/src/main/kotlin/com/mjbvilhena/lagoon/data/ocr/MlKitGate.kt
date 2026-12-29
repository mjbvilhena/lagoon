package com.mjbvilhena.lagoon.data.ocr

import android.content.Context
import com.google.mlkit.common.MlKit
import com.mjbvilhena.lagoon.domain.ocr.OcrAcceptance

/**
 * `MlKit.initialize` runs only after US-07 acceptance, and only once per process.
 * Decline or no answer leaves ML Kit unstarted.
 */
class MlKitGate(
    private val context: Context,
    private val acceptance: OcrAcceptance,
) {
    @Volatile
    private var initialized = false

    fun initializeCalls(): Int = if (initialized) 1 else 0

    fun ensureInitialized(): Boolean {
        if (!acceptance.accepted()) {
            return false
        }
        if (initialized) {
            return true
        }
        synchronized(this) {
            if (!acceptance.accepted()) {
                return false
            }
            if (!initialized) {
                MlKit.initialize(context.applicationContext)
                initialized = true
            }
        }
        return initialized
    }
}
