package com.example.recipedeck.ui.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 画面の下端が、ナビゲーションバーの後ろに隠れている高さ。スクロールする中身は後ろまで広げ、押すものはこの分だけ上に置く。 */
val LocalNavigationBarOverlap = compositionLocalOf { 0.dp }

internal expect val isContentShownBehindNavigationBar: Boolean

@Composable
internal expect fun TopLevelNavigationBar(currentDestination: TopLevelDestination, onSelect: (TopLevelDestination) -> Unit)

@Composable
internal fun NavigationBarAwareContent(innerPadding: PaddingValues, content: @Composable (Modifier) -> Unit) {
    val barHeight = innerPadding.calculateBottomPadding()
    val overlap: Dp = if (isContentShownBehindNavigationBar) barHeight else 0.dp
    val layoutDirection = LocalLayoutDirection.current
    val contentPadding = PaddingValues(
        start = innerPadding.calculateStartPadding(layoutDirection),
        top = innerPadding.calculateTopPadding(),
        end = innerPadding.calculateEndPadding(layoutDirection),
        bottom = barHeight - overlap,
    )

    CompositionLocalProvider(LocalNavigationBarOverlap provides overlap) {
        content(Modifier.padding(contentPadding).consumeWindowInsets(contentPadding))
    }
}
