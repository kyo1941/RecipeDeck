package com.example.recipedeck.ui.item

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.navigation.ModalBackHandler
import com.example.recipedeck.ui.navigation.ModalCloseButton
import com.example.recipedeck.ui.recipe.SaveFailedMessage
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.item_create_title
import com.example.recipedeck.ui.resources.item_editor_already_registered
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
    CreateItemScreen(uiState, actions = viewModel, modifier = modifier)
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
        CreateItemUiState.Closed -> ItemEditorFrame(title, actions, modifier) {}
    }
}

@Composable
private fun ItemEditorContent(
    title: String,
    editor: ItemEditorUiState,
    alreadyRegisteredMessage: String?,
    actions: ItemEditorActions,
    modifier: Modifier,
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
        Column(contentModifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
        }
    }

    if (editor.phase == ItemEditorPhase.ConfirmingDiscard) {
        AlertDialog(
            onDismissRequest = actions::keepEditing,
            title = { Text(stringResource(Res.string.recipe_editor_discard_title)) },
            confirmButton = { TextButton(onClick = actions::discard) { Text(stringResource(Res.string.recipe_editor_discard)) } },
            dismissButton = { TextButton(onClick = actions::keepEditing) { Text(stringResource(Res.string.recipe_editor_keep_editing)) } },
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
    ModalBackHandler(onCloseRequest = actions::requestClose)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { ModalCloseButton(onCloseRequest = actions::requestClose, enabled = isCloseEnabled) },
                actions = topBarActions,
            )
        },
    ) { innerPadding -> content(Modifier.padding(innerPadding)) }
}

private object NoItemEditorActions : ItemEditorActions {
    override fun changeDisplayName(displayName: String) = Unit
    override fun save() = Unit
    override fun requestClose() = Unit
    override fun discard() = Unit
    override fun keepEditing() = Unit
}

private val previewItem = NotBlankString.of("玉ねぎ")?.let { Item(ItemId("item-1"), it) }

private fun ItemEditorUiState.typedRegisteredName(): ItemEditorUiState {
    val typed = withDisplayNameChanged("玉ねぎ")
    return previewItem?.let(typed::alreadyRegistered) ?: typed
}

@Preview
@Composable
private fun CreateItemScreenPreview() {
    ScreenPreview { CreateItemScreen(CreateItemUiState.Editing(ItemEditorUiState.startingWith("")), NoItemEditorActions) }
}

@Preview
@Composable
private fun CreateItemScreenAlreadyRegisteredPreview() {
    ScreenPreview {
        CreateItemScreen(CreateItemUiState.Editing(ItemEditorUiState.startingWith("").typedRegisteredName()), NoItemEditorActions)
    }
}

@Preview
@Composable
private fun CreateItemScreenDisplayNameRequiredPreview() {
    ScreenPreview {
        CreateItemScreen(CreateItemUiState.Editing(ItemEditorUiState.startingWith("").displayNameRequired()), NoItemEditorActions)
    }
}
