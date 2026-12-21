package com.example.recipedeck.ui.amount

import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.amount.QuantityNotation

internal fun Multiplier.text(): String = formatDisplayRational(numerator, denominator, QuantityNotation.FRACTION)
