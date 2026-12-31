package com.example.recipedeck.ui.item

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.item_create_title
import com.example.recipedeck.ui.resources.item_editor_already_registered
import com.example.recipedeck.ui.resources.item_load_failed
import com.example.recipedeck.ui.resources.item_merge
import com.example.recipedeck.ui.resources.item_merge_cancel
import com.example.recipedeck.ui.resources.item_merge_description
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
            alreadyRegisteredMessage = uiState.editor.registeredItem?.let {
                stringResource(Res.string.item_editor_already_registered, it.displayName.value)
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
            MergeConfirmation(onMerge = onMerge, onCancel = onMergeCancel)
        }
    }
}

@Composable
private fun RenameItemContent(title: String, editor: ItemEditorUiState, actions: ItemEditorActions, modifier: Modifier) {
    ItemEditorContent(
        title = title,
        editor = editor,
        alreadyRegisteredMessage = editor.registeredItem?.let {
            stringResource(Res.string.item_rename_already_registered, it.displayName.value)
        },
        actions = actions,
        modifier = modifier,
        note = stringResource(Res.string.item_rename_affects_all_recipes),
    )
}

@Composable
private fun MergeConfirmation(onMerge: () -> Unit, onCancel: () -> Unit) {
    ConfirmationDialog(
        title = stringResource(Res.string.item_merge_title),
        confirmLabel = stringResource(Res.string.item_merge),
        cancelLabel = stringResource(Res.string.item_merge_cancel),
        confirmMeaning = ConfirmationMeaning.NEGATIVE,
        onConfirm = onMerge,
        onCancel = onCancel,
        message = stringResource(Res.string.item_merge_description),
    )
}

@Composable
private fun ItemEditorContent(
    title: String,
    editor: ItemEditorUiState,
    alreadyRegisteredMessage: String?,
    actions: ItemEditorActions,
    modifier: Modifier,
    note: String? = null,
) {
    val isSaving = editor.phase == ItemEditorPhase.Saving
    val errorMessage = if (editor.phase == ItemEditorPhase.DisplayNameRequired) {
        stringResource(Res.string.recipe_editor_name_required)
    } else {
        alreadyRegisteredMessage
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
        Column(contentModifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (editor.phase == ItemEditorPhase.SaveFailed) SaveFailedMessage()
            OutlinedTextField(
                value = editor.displayName,
                onValueChange = actions::changeDisplayName,
                enabled = !isSaving,
                label = { Text(stringResource(Res.string.recipe_editor_name)) },
                isError = errorMessage != null,
                supportingText = errorMessage?.let { { Text(it) } },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            if (note != null) Text(note, modifier = Modifier.padding(horizontal = 16.dp))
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
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { CloseButton(onCloseRequest = actions::requestClose, enabled = isCloseEnabled) },
                actions = topBarActions,
            )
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
private fun CreateItemScreenConfirmingDiscardPreview() {
    val editor = ItemEditorUiState.startingWith("").withDisplayNameChanged("玉ねぎ")
    val confirming = checkNotNull((editor.closeRequested() as? ItemEditorStatus.InProgress)?.editor) { "変更があるときは、閉じる前に確認するはず" }
    ScreenPreview { CreateItemScreen(CreateItemUiState.Editing(confirming), PreviewItemEditorActions) }
}

@Preview
@Composable
private fun RenameItemScreenEditingPreview() {
    RenameItemScreenPreview(RenameItemUiState.Editing(previewEditor))
}

@Preview
@Composable
private fun RenameItemScreenAlreadyRegisteredPreview() {
    RenameItemScreenPreview(RenameItemUiState.Editing(previewEditor.typedRegisteredName()))
}

@Preview
@Composable
private fun RenameItemScreenConfirmingMergePreview() {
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
