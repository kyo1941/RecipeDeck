package com.example.recipedeck.ui.navigation

import androidx.compose.runtime.Composable

@Composable
internal expect fun CloseButton(onCloseRequest: () -> Unit, enabled: Boolean)

@Composable
internal expect fun CloseBackHandler(onCloseRequest: () -> Unit)
