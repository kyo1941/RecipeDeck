package com.example.recipedeck.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.navigation_back
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SettingsFrame(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier,
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    Scaffold(
        modifier = modifier,
        snackbarHost = snackbarHost,
        topBar = {
            TopAppBar(
                title = { Text(title, modifier = Modifier.semantics { heading() }) },
                navigationIcon = { TextButton(onClick = onBack) { Text(stringResource(Res.string.navigation_back)) } },
            )
        },
    ) { innerPadding -> content(Modifier.padding(innerPadding)) }
}
