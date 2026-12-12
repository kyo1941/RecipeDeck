package com.example.recipedeck.ui.shopping

import com.example.recipedeck.domain.amount.Multiplier

object MultiplierChoices {
    val ALL: List<Multiplier> = listOf(1L to 4L, 1L to 2L, 1L to 1L, 2L to 1L, 3L to 1L, 4L to 1L)
        .mapNotNull { (numerator, denominator) -> Multiplier.of(numerator, denominator) }

    val DEFAULT: Multiplier = checkNotNull(Multiplier.of(1)) { "倍率 1 は正の有理数なので作れるはず" }
}
