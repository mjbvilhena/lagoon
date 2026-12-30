package com.mjbvilhena.lagoon.data.ocr

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class OcrWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val itemId = inputData.getString(ITEM_ID) ?: return Result.failure()
        val host = applicationContext as? OcrHost ?: return Result.failure()
        return try {
            when (host.runOcr(itemId)) {
                com.mjbvilhena.lagoon.domain.ocr.OcrStatus.FAILED ->
                    if (runAttemptCount + 1 >= MAX_ATTEMPTS) Result.failure() else Result.retry()
                else -> Result.success()
            }
        } catch (_: PermanentOcrFailure) {
            Result.failure()
        }
    }

    companion object {
        const val ITEM_ID = "itemId"
        const val UNIQUE_PREFIX = "ocr-"
        const val TAG = "ocr"
        const val MAX_ATTEMPTS = 3
    }
}

interface OcrHost {
    fun runOcr(itemId: String): com.mjbvilhena.lagoon.domain.ocr.OcrStatus
}
