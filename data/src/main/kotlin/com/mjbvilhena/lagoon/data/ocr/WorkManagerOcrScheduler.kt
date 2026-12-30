package com.mjbvilhena.lagoon.data.ocr

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.mjbvilhena.lagoon.domain.ocr.OcrScheduler

/** WorkManager input carries the item id only. Image bytes and OCR text stay out. */
class WorkManagerOcrScheduler(
    private val context: Context,
) : OcrScheduler {
    override fun enqueue(itemId: String) {
        val request =
            OneTimeWorkRequestBuilder<OcrWorker>()
                .setInputData(Data.Builder().putString(OcrWorker.ITEM_ID, itemId).build())
                .addTag(OcrWorker.TAG)
                .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            OcrWorker.UNIQUE_PREFIX + itemId,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    override fun cancelAll() {
        WorkManager.getInstance(context).cancelAllWorkByTag(OcrWorker.TAG)
    }
}
