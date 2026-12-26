package com.mjbvilhena.lagoon.domain.share

sealed class ShareOutcome {
    data class Told(
        val message: String,
    ) : ShareOutcome()

    data class Updated(
        val itemId: String,
    ) : ShareOutcome()

    data class ChooseItem(
        val rows: List<PickerRow>,
        val trashed: Boolean,
    ) : ShareOutcome()

    data class OfferRestore(
        val offer: RestoreOffer,
    ) : ShareOutcome()
}
