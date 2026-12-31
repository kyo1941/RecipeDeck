package com.example.recipedeck.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.DialogProperties

internal expect val FullScreenModalProperties: DialogProperties

@Composable
internal expect fun FullScreenModalSystemBars()
