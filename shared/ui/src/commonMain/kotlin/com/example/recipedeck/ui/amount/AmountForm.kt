package com.example.recipedeck.ui.amount

import androidx.compose.ui.text.input.TextFieldValue
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.QuantityNotation

@ConsistentCopyVisibility
data class AmountForm private constructor(
    val quantity: TextFieldValue,
    val unit: AmountUnit?,
    val filledAmount: Amount?,
) {
    private val initialQuantityText: String get() = filledAmount.editableQuantityText()

    private val untouchedAmount: Amount? get() = filledAmount?.takeIf { quantity.text == initialQuantityText }

    val notation: QuantityNotation get() = untouchedAmount?.notation ?: notationOf(quantity.text)

    fun withQuantity(quantity: TextFieldValue): AmountForm =
        copy(quantity = this.quantity.withQuantityInput(quantity, initialQuantityText))

    fun withFractionSlash(): AmountForm = copy(quantity = quantity.withFractionSlashInserted(initialQuantityText))

    fun withUnit(unit: AmountUnit?): AmountForm = copy(unit = unit)

    /**
     * 欄の文字だけでは、掛けたり足したりした数量や、整数になった分数の入力形式を表せないことがあるので、
     * 欄の文字が埋めたときのままなら埋めた分量を使い、書き換えたときは開いたときの文字の桁数を上限として丸めずに読む。
     */
    fun confirmedAmount(): Amount? = Amount.ofOrNull(
        quantity = untouchedAmount?.quantity ?: quantityOrNull(quantity.text, initialQuantityText),
        notation = notation,
        unit = unit,
    )

    fun hasSameContentAs(other: AmountForm): Boolean =
        quantity.text == other.quantity.text && notation == other.notation && unit == other.unit

    companion object {
        fun of(amount: Amount?) = AmountForm(
            quantity = TextFieldValue(amount.editableQuantityText()),
            unit = amount?.unit,
            filledAmount = amount,
        )

        fun ofLeftover(quantityText: String, unit: AmountUnit?, filledAmount: Amount?) =
            AmountForm(TextFieldValue(quantityText), unit, filledAmount)
    }
}
