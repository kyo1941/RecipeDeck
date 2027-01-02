package com.example.recipedeck.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.AndroidUiModes
import androidx.compose.ui.tooling.preview.Preview
import com.example.recipedeck.ui.ScreenPreview
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

internal actual val isContentShownBehindNavigationBar = false

@Composable
internal actual fun TopLevelNavigationBar(currentDestination: TopLevelDestination, onSelect: (TopLevelDestination) -> Unit) {
    Column {
        HorizontalDivider()
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            TopLevelDestination.entries.forEach { destination ->
                val selected = destination == currentDestination
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(destination) },
                    icon = {
                        Icon(
                            painter = painterResource(if (selected) destination.selectedIcon else destination.icon),
                            contentDescription = null,
                        )
                    },
                    label = { Text(stringResource(destination.label)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = Color.Transparent,
                    ),
                )
            }
        }
    }
}

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun TopLevelNavigationBarPreview() {
    ScreenPreview {
        Column {
            TopLevelDestination.entries.forEach { destination ->
                TopLevelNavigationBar(currentDestination = destination, onSelect = {})
            }
        }
    }
}
