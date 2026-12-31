package com.example.recipedeck.ui.item

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.AndroidUiModes
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.ui.CenteredContent
import com.example.recipedeck.ui.ConfirmationDialog
import com.example.recipedeck.ui.ConfirmationMeaning
import com.example.recipedeck.ui.LoadFailedContent
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.ShownUiState
import com.example.recipedeck.ui.navigation.CloseBackHandler
import com.example.recipedeck.ui.navigation.CloseButton
import com.example.recipedeck.ui.recipe.SaveFailedMessage
import com.example.recipedeck.ui.recipe.UnframedTextField
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.item_create_title
import com.example.recipedeck.ui.resources.item_editor_already_registered
import com.example.recipedeck.ui.resources.item_load_failed
import com.example.recipedeck.ui.resources.item_merge
import com.example.recipedeck.ui.resources.item_merge_before_label
import com.example.recipedeck.ui.resources.item_merge_cancel
import com.example.recipedeck.ui.resources.item_merge_description
import com.example.recipedeck.ui.resources.item_merge_target_label
import com.example.recipedeck.ui.resources.item_merge_title
import com.example.recipedeck.ui.resources.item_no_longer_exists
import com.example.recipedeck.ui.resources.item_rename_affects_all_recipes
import com.example.recipedeck.ui.resources.item_rename_already_registered
import com.example.recipedeck.ui.resources.item_rename_title
import com.example.recipedeck.ui.resources.recipe_editor_discard
import com.example.recipedeck.ui.resources.recipe_editor_discard_title
import com.example.recipedeck.ui.resources.recipe_editor_keep_editing
import com.example.recipedeck.ui.resources.recipe_editor_name
import com.example.recipedeck.ui.resources.recipe_editor_name_required
import com.example.recipedeck.ui.resources.recipe_editor_save
import org.jetbrains.compose.resources.stringResource

@Composable
fun CreateItemScreenHolder(viewModel: CreateItemViewModel, onClosed: () -> Unit, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState) {
        if (uiState == CreateItemUiState.Closed) onClosed()
    }
    ShownUiState(uiState, closed = CreateItemUiState.Closed) { shownUiState ->
        CreateItemScreen(shownUiState, actions = viewModel, modifier = modifier)
    }
}

@Composable
fun CreateItemScreen(uiState: CreateItemUiState, actions: ItemEditorActions, modifier: Modifier = Modifier) {
    val title = stringResource(Res.string.item_create_title)

    when (uiState) {
        is CreateItemUiState.Editing -> ItemEditorContent(
            title = title,
            editor = uiState.editor,
            alreadyRegisteredFeedback = uiState.editor.registeredItem?.let {
                DisplayNameFeedback.Error(stringResource(Res.string.item_editor_already_registered))
            },
            actions = actions,
            modifier = modifier,
        )
        CreateItemUiState.Closed -> Unit
    }
}

@Composable
fun RenameItemScreenHolder(viewModel: RenameItemViewModel, onClosed: () -> Unit, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState) {
        if (uiState == RenameItemUiState.Closed) onClosed()
    }
    ShownUiState(uiState, closed = RenameItemUiState.Closed) { shownUiState ->
        RenameItemScreen(
            uiState = shownUiState,
            actions = viewModel,
            onRetry = viewModel::retry,
            onMerge = viewModel::merge,
            onMergeCancel = viewModel::cancelMerge,
            modifier = modifier,
        )
    }
}

@Composable
fun RenameItemScreen(
    uiState: RenameItemUiState,
    actions: ItemEditorActions,
    onRetry: () -> Unit,
    onMerge: () -> Unit,
    onMergeCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(Res.string.item_rename_title)

    when (uiState) {
        RenameItemUiState.Closed -> Unit
        RenameItemUiState.Loading -> ItemEditorFrame(title, actions, modifier) { contentModifier ->
            CenteredContent(contentModifier) { CircularProgressIndicator() }
        }
        RenameItemUiState.LoadFailed -> ItemEditorFrame(title, actions, modifier) { contentModifier ->
            LoadFailedContent(stringResource(Res.string.item_load_failed), onRetry, contentModifier)
        }
        RenameItemUiState.NoLongerExists -> ItemEditorFrame(title, actions, modifier) { contentModifier ->
            CenteredContent(contentModifier) { Text(stringResource(Res.string.item_no_longer_exists)) }
        }
        is RenameItemUiState.Editing -> RenameItemContent(title, uiState.editor, actions, modifier)
        is RenameItemUiState.ConfirmingMerge -> {
            RenameItemContent(title, uiState.editor, actions, modifier)
            MergeConfirmation(
                beforeDisplayName = uiState.editor.initialDisplayName,
                targetDisplayName = uiState.itemToKeep.displayName.value,
                onMerge = onMerge,
                onCancel = onMergeCancel,
            )
        }
    }
}

@Composable
private fun RenameItemContent(title: String, editor: ItemEditorUiState, actions: ItemEditorActions, modifier: Modifier) {
    ItemEditorContent(
        title = title,
        editor = editor,
        alreadyRegisteredFeedback = editor.registeredItem?.let {
            DisplayNameFeedback.Notice(stringResource(Res.string.item_rename_already_registered))
        },
        actions = actions,
        modifier = modifier,
        note = stringResource(Res.string.item_rename_affects_all_recipes),
    )
}

@Composable
private fun MergeConfirmation(beforeDisplayName: String, targetDisplayName: String, onMerge: () -> Unit, onCancel: () -> Unit) {
    ConfirmationDialog(
        title = stringResource(Res.string.item_merge_title),
        confirmLabel = stringResource(Res.string.item_merge),
        cancelLabel = stringResource(Res.string.item_merge_cancel),
        confirmMeaning = ConfirmationMeaning.NEGATIVE,
        onConfirm = onMerge,
        onCancel = onCancel,
        message = stringResource(Res.string.item_merge_description),
        content = { MergeComparison(beforeDisplayName = beforeDisplayName, targetDisplayName = targetDisplayName) },
    )
}

@Composable
private fun MergeComparison(beforeDisplayName: String, targetDisplayName: String) {
    val colorScheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(Res.string.item_merge_before_label), color = colorScheme.onSurfaceVariant, style = typography.labelSmall)
            Text(beforeDisplayName, color = colorScheme.onSurfaceVariant, style = typography.bodyMedium)
        }
        HorizontalDivider(Modifier.padding(vertical = 10.dp), color = colorScheme.outlineVariant)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(Res.string.item_merge_target_label), color = colorScheme.onSurfaceVariant, style = typography.labelSmall)
            Text(
                targetDisplayName,
                color = colorScheme.onSurface,
                style = typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

private sealed interface DisplayNameFeedback {
    val text: String

    data class Error(override val text: String) : DisplayNameFeedback
    data class Notice(override val text: String) : DisplayNameFeedback
}

@Composable
private fun ItemEditorContent(
    title: String,
    editor: ItemEditorUiState,
    alreadyRegisteredFeedback: DisplayNameFeedback?,
    actions: ItemEditorActions,
    modifier: Modifier,
    note: String? = null,
) {
    val isSaving = editor.phase == ItemEditorPhase.Saving
    val feedback = if (editor.phase == ItemEditorPhase.DisplayNameRequired) {
        DisplayNameFeedback.Error(stringResource(Res.string.recipe_editor_name_required))
    } else {
        alreadyRegisteredFeedback
    }

    ItemEditorFrame(
        title = title,
        actions = actions,
        modifier = modifier,
        isCloseEnabled = !isSaving,
        topBarActions = {
            TextButton(onClick = actions::save, enabled = !isSaving) { Text(stringResource(Res.string.recipe_editor_save)) }
        },
    ) { contentModifier ->
        Column(contentModifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (editor.phase == ItemEditorPhase.SaveFailed) SaveFailedMessage()
            DisplayNameField(editor.displayName, feedback, isEditable = !isSaving, onDisplayNameChange = actions::changeDisplayName)
            if (note != null) {
                Text(
                    note,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
            }
        }
    }

    if (editor.phase == ItemEditorPhase.ConfirmingDiscard) {
        ConfirmationDialog(
            title = stringResource(Res.string.recipe_editor_discard_title),
            confirmLabel = stringResource(Res.string.recipe_editor_discard),
            cancelLabel = stringResource(Res.string.recipe_editor_keep_editing),
            confirmMeaning = ConfirmationMeaning.NEGATIVE,
            onConfirm = actions::discard,
            onCancel = actions::keepEditing,
        )
    }
}

@Composable
private fun DisplayNameField(displayName: String, feedback: DisplayNameFeedback?, isEditable: Boolean, onDisplayNameChange: (String) -> Unit) {
    val label = stringResource(Res.string.recipe_editor_name)
    val errorMessage = (feedback as? DisplayNameFeedback.Error)?.text
    val labelColor = if (errorMessage != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    val feedbackColor = when (feedback) {
        is DisplayNameFeedback.Error -> MaterialTheme.colorScheme.error
        is DisplayNameFeedback.Notice, null -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column {
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 4.dp)) {
            Text(label, color = labelColor, style = MaterialTheme.typography.bodySmall, modifier = Modifier.clearAndSetSemantics {})
            UnframedTextField(
                value = displayName,
                onValueChange = onDisplayNameChange,
                label = label,
                enabled = isEditable,
                textStyle = MaterialTheme.typography.headlineSmall,
                errorMessage = errorMessage,
                placeholder = "",
                modifier = Modifier.fillMaxWidth(),
            )
            if (feedback != null) {
                Text(feedback.text, color = feedbackColor, style = MaterialTheme.typography.bodySmall)
            }
        }
        HorizontalDivider(Modifier.padding(start = 20.dp))
    }
}

@Composable
private fun ItemEditorFrame(
    title: String,
    actions: ItemEditorActions,
    modifier: Modifier,
    isCloseEnabled: Boolean = true,
    topBarActions: @Composable RowScope.() -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    CloseBackHandler(onCloseRequest = actions::requestClose)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = { CloseButton(onCloseRequest = actions::requestClose, enabled = isCloseEnabled) },
                    actions = topBarActions,
                )
                HorizontalDivider()
            }
        },
    ) { innerPadding -> content(Modifier.padding(innerPadding)) }
}

private object PreviewItemEditorActions : ItemEditorActions {
    override fun changeDisplayName(displayName: String) = Unit
    override fun save() = Unit
    override fun requestClose() = Unit
    override fun discard() = Unit
    override fun keepEditing() = Unit
}

private val previewItem = NotBlankString.of("玉ねぎ")?.let { Item(ItemId("item-1"), it) }

private val previewEditor = ItemEditorUiState.startingWith("玉ねき")

private const val PREVIEW_LONG_DISPLAY_NAME = "国産小麦を使った、もちもち食感の冷凍讃岐うどん（5食入り）"

private fun ItemEditorUiState.typedRegisteredName(): ItemEditorUiState {
    val typed = withDisplayNameChanged("玉ねぎ")
    return previewItem?.let(typed::alreadyRegistered) ?: typed
}

@Preview
@Composable
private fun CreateItemScreenPreview() {
    ScreenPreview { CreateItemScreen(CreateItemUiState.Editing(ItemEditorUiState.startingWith("")), PreviewItemEditorActions) }
}

@Preview
@Composable
private fun CreateItemScreenAlreadyRegisteredPreview() {
    ScreenPreview {
        CreateItemScreen(CreateItemUiState.Editing(ItemEditorUiState.startingWith("").typedRegisteredName()), PreviewItemEditorActions)
    }
}

@Preview
@Composable
private fun CreateItemScreenDisplayNameRequiredPreview() {
    ScreenPreview {
        CreateItemScreen(CreateItemUiState.Editing(ItemEditorUiState.startingWith("").displayNameRequired()), PreviewItemEditorActions)
    }
}

@Preview
@Composable
private fun CreateItemScreenSaveFailedPreview() {
    ScreenPreview {
        CreateItemScreen(CreateItemUiState.Editing(previewEditor.saveFailed()), PreviewItemEditorActions)
    }
}

@Preview
@Composable
private fun CreateItemScreenConfirmingDiscardPreview() {
    val editor = ItemEditorUiState.startingWith("").withDisplayNameChanged("玉ねぎ")
    val confirming = checkNotNull((editor.closeRequested() as? ItemEditorStatus.InProgress)?.editor) { "変更があるときは、閉じる前に確認するはず" }
    ScreenPreview { CreateItemScreen(CreateItemUiState.Editing(confirming), PreviewItemEditorActions) }
}

@Preview
@Composable
private fun RenameItemScreenLoadingPreview() {
    RenameItemScreenPreview(RenameItemUiState.Loading)
}

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun RenameItemScreenEditingPreview() {
    RenameItemScreenPreview(RenameItemUiState.Editing(previewEditor))
}

@Preview
@Composable
private fun RenameItemScreenLongDisplayNamePreview() {
    val item = NotBlankString.of(PREVIEW_LONG_DISPLAY_NAME)?.let { Item(ItemId("item-2"), it) }
    item?.let {
        RenameItemScreenPreview(RenameItemUiState.Editing(ItemEditorUiState.startingWith(PREVIEW_LONG_DISPLAY_NAME).alreadyRegistered(it)))
    }
}

@Preview
@Composable
private fun RenameItemScreenSavingPreview() {
    previewEditor.saveRequested()?.let { RenameItemScreenPreview(RenameItemUiState.Editing(it)) }
}

@Preview
@Composable
private fun RenameItemScreenConfirmingDiscardPreview() {
    val confirming = previewEditor.withDisplayNameChanged("玉ねぎ").closeRequested()
    if (confirming is ItemEditorStatus.InProgress) RenameItemScreenPreview(RenameItemUiState.Editing(confirming.editor))
}

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun RenameItemScreenAlreadyRegisteredPreview() {
    RenameItemScreenPreview(RenameItemUiState.Editing(previewEditor.typedRegisteredName()))
}

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun RenameItemScreenConfirmingMergePreview() {
    previewItem?.let { RenameItemScreenPreview(RenameItemUiState.ConfirmingMerge(previewEditor.typedRegisteredName(), it)) }
}

@Preview
@Composable
private fun RenameItemScreenConfirmingMergeLongNamePreview() {
    val target = NotBlankString.of("冷凍讃岐うどん")?.let { Item(ItemId("item-3"), it) }
    target?.let {
        val editor = ItemEditorUiState.startingWith(PREVIEW_LONG_DISPLAY_NAME)
            .withDisplayNameChanged(it.displayName.value)
            .alreadyRegistered(it)
        RenameItemScreenPreview(RenameItemUiState.ConfirmingMerge(editor, it))
    }
}

@Preview(widthDp = 360, heightDp = 640, fontScale = 2f)
@Composable
private fun RenameItemScreenConfirmingMergeLargeTextPreview() {
    previewItem?.let { RenameItemScreenPreview(RenameItemUiState.ConfirmingMerge(previewEditor.typedRegisteredName(), it)) }
}

@Preview
@Composable
private fun RenameItemScreenSaveFailedPreview() {
    RenameItemScreenPreview(RenameItemUiState.Editing(previewEditor.saveFailed()))
}

@Preview
@Composable
private fun RenameItemScreenLoadFailedPreview() {
    RenameItemScreenPreview(RenameItemUiState.LoadFailed)
}

@Preview
@Composable
private fun RenameItemScreenNoLongerExistsPreview() {
    RenameItemScreenPreview(RenameItemUiState.NoLongerExists)
}

@Composable
private fun RenameItemScreenPreview(uiState: RenameItemUiState) {
    ScreenPreview { RenameItemScreen(uiState, PreviewItemEditorActions, onRetry = {}, onMerge = {}, onMergeCancel = {}) }
}
