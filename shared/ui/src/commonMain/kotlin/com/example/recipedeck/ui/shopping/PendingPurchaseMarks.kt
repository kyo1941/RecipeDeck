package com.example.recipedeck.ui.shopping

import com.example.recipedeck.domain.shopping.SessionItemId

/**
 * 押した購入済み／未購入の値のうち、まだ買い物リストの記録に反映が届いていないもの。
 * 記録が書けた後も、書いた値が買い物リストに届くまでは残す。書けた時点で消すと、届く前の古い記録が一瞬表示されるため。
 */
internal data class PendingPurchaseMarks(
    private val marks: Map<SessionItemId, PendingPurchaseMark> = emptyMap(),
) {
    fun isPurchased(sessionItemId: SessionItemId, recorded: Boolean): Boolean = marks[sessionItemId]?.isPurchased ?: recorded

    fun marked(sessionItemId: SessionItemId, isPurchased: Boolean, markId: Long): PendingPurchaseMarks =
        copy(marks = marks + (sessionItemId to PendingPurchaseMark(isPurchased, markId, isRecorded = false)))

    fun recorded(sessionItemId: SessionItemId, markId: Long, recordedPurchases: Map<SessionItemId, Boolean>?): PendingPurchaseMarks {
        val mark = marks[sessionItemId]?.takeIf { it.markId == markId } ?: return this
        val updated = copy(marks = marks + (sessionItemId to mark.copy(isRecorded = true)))
        return recordedPurchases?.let { updated.reconciledWith(it) } ?: updated
    }

    fun notRecorded(sessionItemId: SessionItemId, markId: Long): PendingPurchaseMarks =
        if (marks[sessionItemId]?.markId == markId) copy(marks = marks - sessionItemId) else this

    fun reconciledWith(recordedPurchases: Map<SessionItemId, Boolean>): PendingPurchaseMarks = copy(
        marks = marks.filter { (sessionItemId, mark) ->
            val recorded = recordedPurchases[sessionItemId] ?: return@filter false
            !(mark.isRecorded && mark.isPurchased == recorded)
        },
    )
}

internal data class PendingPurchaseMark(val isPurchased: Boolean, val markId: Long, val isRecorded: Boolean)
