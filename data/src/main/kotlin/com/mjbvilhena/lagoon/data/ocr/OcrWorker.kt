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
        return when (host.runOcr(itemId)) {
            com.mjbvilhena.lagoon.domain.ocr.OcrStatus.FAILED -> Result.retry()
            else -> Result.success()
        }
    }

    companion object {
        const val ITEM_ID = "itemId"
        const val UNIQUE_PREFIX = "ocr-"
    }
}

interface OcrHost {
    fun runOcr(itemId: String): com.mjbvilhena.lagoon.domain.ocr.OcrStatus
}
