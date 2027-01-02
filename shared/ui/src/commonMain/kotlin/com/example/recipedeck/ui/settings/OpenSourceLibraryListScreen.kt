package com.example.recipedeck.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recipedeck.ui.CenteredContent
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.settings_open_source_licenses
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

@Composable
fun OpenSourceLibraryListScreenHolder(
    viewModel: OpenSourceLibraryListViewModel,
    onBack: () -> Unit,
    onLibraryClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    OpenSourceLibraryListScreen(uiState, onBack = onBack, onLibraryClick = onLibraryClick, modifier = modifier)
}

@Composable
fun OpenSourceLibraryListScreen(
    uiState: OpenSourceLibraryListUiState,
    onBack: () -> Unit,
    onLibraryClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsFrame(stringResource(Res.string.settings_open_source_licenses), onBack, modifier) { contentModifier ->
        when (uiState) {
            OpenSourceLibraryListUiState.Loading -> CenteredContent(contentModifier) { CircularProgressIndicator() }
            is OpenSourceLibraryListUiState.Shown -> LazyColumn(contentModifier.fillMaxSize()) {
                items(uiState.libraries, key = { it.id }) { library ->
                    OpenSourceLibraryContent(library, onClick = { onLibraryClick(library.id) })
                }
            }
        }
    }
}

@Composable
private fun OpenSourceLibraryContent(library: OpenSourceLibraryListItem, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(library.name, style = MaterialTheme.typography.titleMedium)
            listOf(library.idWithVersion, library.licenseNames).forEach { supplement ->
                Text(supplement, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
        HorizontalDivider(Modifier.padding(start = 16.dp))
    }
}

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun OpenSourceLibraryListScreenShownPreview() {
    ScreenPreview {
        OpenSourceLibraryListScreen(
            OpenSourceLibraryListUiState.Shown(
                persistentListOf(
                    OpenSourceLibraryListItem("a:a", "Compose UI", "org.jetbrains.compose.ui:ui 1.12.2", "Apache License 2.0"),
                    OpenSourceLibraryListItem("b:b", "Kermit", "co.touchlab:kermit 2.2.0", "Apache License 2.0"),
                    OpenSourceLibraryListItem(
                        "c:c",
                        "Androidx Lifecycle Navigation3 ViewModel",
                        "org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-navigation3 2.11.0",
                        "Apache License 2.0",
                    ),
                ),
            ),
            onBack = {},
            onLibraryClick = {},
        )
    }
}
