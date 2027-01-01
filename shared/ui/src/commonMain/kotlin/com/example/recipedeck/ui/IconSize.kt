package com.example.recipedeck.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun iconSizeFollowingText(): Dp = with(LocalDensity.current) { STANDARD_ICON_SIZE_AS_TEXT.toDp() }.coerceIn(STANDARD_ICON_SIZE, MAX_ICON_SIZE)

private val STANDARD_ICON_SIZE_AS_TEXT = 24.sp
private val STANDARD_ICON_SIZE = 24.dp
private val MAX_ICON_SIZE = STANDARD_ICON_SIZE * 1.5f
