package com.example.recipedeck.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.AndroidUiModes
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.settings_app_version
import com.example.recipedeck.ui.resources.settings_open_source_licenses
import com.example.recipedeck.ui.resources.settings_title
import org.jetbrains.compose.resources.stringResource

@Composable
fun SettingsScreen(appVersion: AppVersion, onBack: () -> Unit, onOpenSourceLicensesClick: () -> Unit, modifier: Modifier = Modifier) {
    SettingsFrame(stringResource(Res.string.settings_title), onBack, modifier) { contentModifier ->
        Column(contentModifier.fillMaxSize().verticalScroll(rememberScrollState())) {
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
    ScreenPreview { SettingsScreen(AppVersion("0.1.0"), onBack = {}, onOpenSourceLicensesClick = {}) }
}
