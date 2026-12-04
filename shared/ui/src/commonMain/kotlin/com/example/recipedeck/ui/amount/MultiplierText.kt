package com.example.recipedeck.ui.amount

import com.example.recipedeck.domain.amount.Multiplier

internal fun Multiplier.text(): String = if (denominator == 1L) "$numerator" else "$numerator/$denominator"
