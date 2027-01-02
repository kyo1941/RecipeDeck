package com.example.recipedeck.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun BottomActionArea(action: @Composable () -> Unit) {
    val surface = MaterialTheme.colorScheme.surface
    val areaModifier = if (isContentShownBehindNavigationBar) {
        Modifier.padding(bottom = LocalNavigationBarOverlap.current)
    } else {
        Modifier.background(surface)
    }

    Column(areaModifier) {
        if (!isContentShownBehindNavigationBar) HorizontalDivider()
        // 枠線だけのボタンや押せないボタンは地が透けるので、後ろを流れる文字と重ならないように地を敷く。
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).background(surface, MaterialTheme.shapes.medium)) {
            action()
        }
    }
}
