package com.example.recipedeck.ui.navigation

import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.recipedeck.ui.iconSizeFollowingText
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.x
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun CloseButton(onCloseRequest: () -> Unit, enabled: Boolean) {
    val textButtonColors = ButtonDefaults.textButtonColors()
    val iconSize = iconSizeFollowingText()

    IconButton(
        onClick = onCloseRequest,
        modifier = Modifier.size(iconSize + ICON_PADDING * 2),
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = textButtonColors.contentColor,
            disabledContentColor = textButtonColors.disabledContentColor,
        ),
    ) { Icon(painterResource(Res.drawable.x), contentDescription = stringResource(closeButtonLabel), modifier = Modifier.size(iconSize)) }
}

private val ICON_PADDING = 8.dp

internal expect val closeButtonLabel: StringResource

@Composable
internal expect fun CloseBackHandler(onCloseRequest: () -> Unit)
