package com.example.recipedeck.domain.amount

@ConsistentCopyVisibility
data class Multiplier private constructor(
    val numerator: Long,
    val denominator: Long,
) {
    fun plus(other: Multiplier): Multiplier? {
        val left = numerator.timesOrNull(other.denominator) ?: return null
        val right = other.numerator.timesOrNull(denominator) ?: return null
        val sumNumerator = left.plusOrNull(right) ?: return null
        val sumDenominator = denominator.timesOrNull(other.denominator) ?: return null
        return of(sumNumerator, sumDenominator)
    }

    companion object {
        fun of(numerator: Long, denominator: Long = 1): Multiplier? {
            if (numerator <= 0 || denominator <= 0) return null
            val divisor = gcd(numerator, denominator)
            return Multiplier(numerator / divisor, denominator / divisor)
        }
    }
}
