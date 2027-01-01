package com.example.recipedeck.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

@Composable
internal fun iconSizeFollowingText(standard: Dp): Dp = with(LocalDensity.current) { standard.value.sp.toDp() }.coerceIn(standard, standard * MAX_SCALE)

private const val MAX_SCALE = 1.5f
