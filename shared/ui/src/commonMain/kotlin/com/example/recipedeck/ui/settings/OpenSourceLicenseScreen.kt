package com.example.recipedeck.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.AndroidUiModes
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recipedeck.ui.CenteredContent
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.open_source_license_library_not_used
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

@Composable
fun OpenSourceLicenseScreenHolder(viewModel: OpenSourceLicenseViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    OpenSourceLicenseScreen(uiState, onBack = onBack, modifier = modifier)
}

@Composable
fun OpenSourceLicenseScreen(uiState: OpenSourceLicenseUiState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    when (uiState) {
        OpenSourceLicenseUiState.Loading -> SettingsFrame(title = "", onBack, modifier) { contentModifier ->
            CenteredContent(contentModifier) { CircularProgressIndicator() }
        }
        OpenSourceLicenseUiState.LibraryNotUsed -> SettingsFrame(title = "", onBack, modifier) { contentModifier ->
            CenteredContent(contentModifier) { Text(stringResource(Res.string.open_source_license_library_not_used)) }
        }
        is OpenSourceLicenseUiState.Shown -> SettingsFrame(uiState.libraryName, onBack, modifier) { contentModifier ->
            LicenseTexts(uiState.licenses, contentModifier)
        }
    }
}

@Composable
private fun LicenseTexts(licenses: ImmutableList<OpenSourceLicense>, modifier: Modifier) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        licenses.forEach { license ->
            Text(license.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(license.text, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun OpenSourceLicenseScreenShownPreview() {
    val text = "Licensed under the Apache License, Version 2.0 (the \"License\");\nyou may not use this file except in compliance with the License."
    ScreenPreview {
        OpenSourceLicenseScreen(
            OpenSourceLicenseUiState.Shown("Compose UI", persistentListOf(OpenSourceLicense("Apache License 2.0", text))),
            onBack = {},
        )
    }
}

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun OpenSourceLicenseScreenLibraryNotUsedPreview() {
    ScreenPreview { OpenSourceLicenseScreen(OpenSourceLicenseUiState.LibraryNotUsed, onBack = {}) }
}
