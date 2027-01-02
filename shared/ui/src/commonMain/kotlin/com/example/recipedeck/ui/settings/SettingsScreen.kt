package com.example.recipedeck.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.AndroidUiModes
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.iconSizeFollowingText
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.check
import com.example.recipedeck.ui.resources.settings_app_version
import com.example.recipedeck.ui.resources.settings_appearance
import com.example.recipedeck.ui.resources.settings_appearance_dark
import com.example.recipedeck.ui.resources.settings_appearance_follow_device
import com.example.recipedeck.ui.resources.settings_appearance_light
import com.example.recipedeck.ui.resources.settings_appearance_save_failed
import com.example.recipedeck.ui.resources.settings_appearance_selector
import com.example.recipedeck.ui.resources.settings_open_source_licenses
import com.example.recipedeck.ui.resources.settings_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun SettingsScreenHolder(
    appearanceViewModel: AppearanceViewModel,
    appVersion: AppVersion,
    onBack: () -> Unit,
    onOpenSourceLicensesClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appearanceState by appearanceViewModel.uiState.collectAsStateWithLifecycle()
    val showsAppearanceSaveFailure by appearanceViewModel.showsSaveFailure.collectAsStateWithLifecycle()

    DisposableEffect(appearanceViewModel) { onDispose { appearanceViewModel.discardSaveFailure() } }
    SettingsScreen(
        appearanceState = appearanceState,
        showsAppearanceSaveFailure = showsAppearanceSaveFailure,
        appVersion = appVersion,
        onBack = onBack,
        onAppearanceSelect = appearanceViewModel::select,
        onAppearanceSaveFailureNoticeFinished = appearanceViewModel::discardSaveFailure,
        onOpenSourceLicensesClick = onOpenSourceLicensesClick,
        modifier = modifier,
    )
}

@Composable
fun SettingsScreen(
    appearanceState: AppearanceUiState,
    showsAppearanceSaveFailure: Boolean,
    appVersion: AppVersion,
    onBack: () -> Unit,
    onAppearanceSelect: (Appearance) -> Unit,
    onAppearanceSaveFailureNoticeFinished: () -> Unit,
    onOpenSourceLicensesClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val saveFailedMessage = stringResource(Res.string.settings_appearance_save_failed)

    LaunchedEffect(showsAppearanceSaveFailure) {
        if (!showsAppearanceSaveFailure) return@LaunchedEffect
        snackbarHostState.showSnackbar(saveFailedMessage, duration = SnackbarDuration.Long)
        onAppearanceSaveFailureNoticeFinished()
    }
    SettingsFrame(
        title = stringResource(Res.string.settings_title),
        onBack = onBack,
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { contentModifier ->
        Column(contentModifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            when (appearanceState) {
                AppearanceUiState.Loading -> Unit
                is AppearanceUiState.Shown -> AppearanceContent(appearanceState.appearance, onAppearanceSelect)
            }
            HorizontalDivider(Modifier.padding(start = 16.dp))
            Column(Modifier.clickable(onClick = onOpenSourceLicensesClick)) {
                Text(
                    stringResource(Res.string.settings_open_source_licenses),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
            HorizontalDivider(Modifier.padding(start = 16.dp))
            AppVersionContent(appVersion)
            HorizontalDivider(Modifier.padding(start = 16.dp))
        }
    }
}

@Composable
private fun AppearanceContent(selected: Appearance, onSelect: (Appearance) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.settings_appearance),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).clearAndSetSemantics {},
        )
        AppearanceSelector(selected, onSelect)
    }
}

@Composable
private fun AppearanceSelector(selected: Appearance, onSelect: (Appearance) -> Unit) {
    var isExpanded by remember { mutableStateOf(false) }
    val title = stringResource(Res.string.settings_appearance)
    val selectedLabel = stringResource(selected.label)

    Box {
        TextButton(
            onClick = { isExpanded = true },
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.semantics {
                contentDescription = title
                stateDescription = selectedLabel
            },
        ) {
            Text(
                stringResource(Res.string.settings_appearance_selector, selectedLabel),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        DropdownMenu(expanded = isExpanded, onDismissRequest = { isExpanded = false }) {
            AppearanceOptions(
                selected = selected,
                onSelect = { appearance ->
                    isExpanded = false
                    onSelect(appearance)
                },
            )
        }
    }
}

@Composable
private fun AppearanceOptions(selected: Appearance, onSelect: (Appearance) -> Unit) {
    Appearance.entries.forEach { appearance ->
        val isSelected = appearance == selected

        DropdownMenuItem(
            text = { Text(stringResource(appearance.label)) },
            onClick = { onSelect(appearance) },
            modifier = Modifier.semantics { this.selected = isSelected },
            trailingIcon = {
                if (isSelected) {
                    Icon(
                        painterResource(Res.drawable.check),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(iconSizeFollowingText(24.dp)),
                    )
                }
            },
        )
    }
}

private val Appearance.label: StringResource
    get() = when (this) {
        Appearance.FOLLOW_DEVICE -> Res.string.settings_appearance_follow_device
        Appearance.LIGHT -> Res.string.settings_appearance_light
        Appearance.DARK -> Res.string.settings_appearance_dark
    }

@Composable
private fun AppVersionContent(appVersion: AppVersion) {
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(Res.string.settings_app_version),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).alignByBaseline(),
        )
        Text(
            appVersion.value,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsScreenPreview() {
    SettingsScreenPreview(Appearance.FOLLOW_DEVICE)
}

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun SettingsScreenAppearanceSaveFailedPreview() {
    SettingsScreenPreview(Appearance.FOLLOW_DEVICE, showsAppearanceSaveFailure = true)
}

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun AppearanceOptionsPreview() {
    ScreenPreview {
        Column(Modifier.width(200.dp)) { AppearanceOptions(Appearance.FOLLOW_DEVICE, onSelect = {}) }
    }
}

@Composable
private fun SettingsScreenPreview(appearance: Appearance, showsAppearanceSaveFailure: Boolean = false) {
    ScreenPreview {
        SettingsScreen(
            appearanceState = AppearanceUiState.Shown(appearance),
            showsAppearanceSaveFailure = showsAppearanceSaveFailure,
            appVersion = AppVersion("0.1.0"),
            onBack = {},
            onAppearanceSelect = {},
            onAppearanceSaveFailureNoticeFinished = {},
            onOpenSourceLicensesClick = {},
        )
    }
}
