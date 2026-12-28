package com.mjbvilhena.lagoon.data.preview

import android.content.Context
import com.mjbvilhena.lagoon.domain.preview.PreviewChoice
import com.mjbvilhena.lagoon.domain.preview.PreviewChoices

/** Phone-local confirm or decline. Room schema stays version 3. */
class SharedPreviewChoices(
    context: Context,
) : PreviewChoices {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    override fun choice(itemId: String): PreviewChoice {
        val stored = prefs.getString(itemId, null) ?: return PreviewChoice.UNANSWERED
        return runCatching { PreviewChoice.valueOf(stored) }.getOrDefault(PreviewChoice.UNANSWERED)
    }

    override fun setChoice(
        itemId: String,
        choice: PreviewChoice,
    ) {
        prefs.edit().putString(itemId, choice.name).apply()
    }

    private companion object {
        const val PREFS = "preview_choices"
    }
}
