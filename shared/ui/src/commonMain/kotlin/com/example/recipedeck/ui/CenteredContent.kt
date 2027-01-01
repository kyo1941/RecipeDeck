package com.example.recipedeck.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.load_retry
import com.example.recipedeck.ui.resources.recipe_load_failed
import com.example.recipedeck.ui.resources.storage_shortage_hint
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun CenteredContent(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
internal fun LoadFailedContent(message: String, onRetry: () -> Unit, modifier: Modifier) {
    CenteredContent(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        LoadFailedMessage(message, onRetry, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun LoadFailedMessage(message: String, onRetry: () -> Unit, modifier: Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(message, style = MaterialTheme.typography.titleMedium.copy(lineBreak = LineBreak.Heading), textAlign = TextAlign.Center)
        Text(
            stringResource(Res.string.storage_shortage_hint),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        Button(onClick = onRetry, modifier = Modifier.padding(top = 24.dp)) {
            Text(stringResource(Res.string.load_retry), textAlign = TextAlign.Center)
        }
    }
}

@Preview
@Composable
private fun LoadFailedContentPreview() {
    ScreenPreview {
        LoadFailedContent(stringResource(Res.string.recipe_load_failed), onRetry = {}, modifier = Modifier)
    }
}

@Preview
@Composable
private fun LoadFailedContentShortScreenLargeTextPreview() {
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
        ScreenPreview {
            LoadFailedContent(stringResource(Res.string.recipe_load_failed), onRetry = {}, modifier = Modifier.size(360.dp, 320.dp))
        }
    }
}
