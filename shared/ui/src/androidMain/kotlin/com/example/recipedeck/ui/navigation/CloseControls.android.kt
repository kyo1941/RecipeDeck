package com.example.recipedeck.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.close
import org.jetbrains.compose.resources.StringResource

internal actual val closeButtonLabel: StringResource = Res.string.close

@Composable
internal actual fun CloseBackHandler(onCloseRequest: () -> Unit) {
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        onBackCompleted = onCloseRequest,
    )
}
