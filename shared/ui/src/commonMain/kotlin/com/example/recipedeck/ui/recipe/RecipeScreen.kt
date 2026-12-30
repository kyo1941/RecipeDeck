package com.example.recipedeck.ui.recipe

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.ui.CenteredContent
import com.example.recipedeck.ui.LoadFailedContent
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.amount.amountText
import com.example.recipedeck.ui.rememberShownUiState
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.added_to_shopping_list
import com.example.recipedeck.ui.resources.added_to_shopping_list_undo
import com.example.recipedeck.ui.resources.navigation_back
import com.example.recipedeck.ui.resources.recipe_add_to_shopping_list
import com.example.recipedeck.ui.resources.recipe_delete
import com.example.recipedeck.ui.resources.recipe_delete_cancel
import com.example.recipedeck.ui.resources.recipe_delete_confirm
import com.example.recipedeck.ui.resources.recipe_delete_failed
import com.example.recipedeck.ui.resources.recipe_delete_message
import com.example.recipedeck.ui.resources.recipe_delete_title
import com.example.recipedeck.ui.resources.recipe_draft
import com.example.recipedeck.ui.resources.recipe_edit
import com.example.recipedeck.ui.resources.recipe_ingredients
import com.example.recipedeck.ui.resources.recipe_load_failed
import com.example.recipedeck.ui.resources.recipe_memo
import com.example.recipedeck.ui.resources.recipe_no_ingredients
import com.example.recipedeck.ui.resources.recipe_no_longer_exists
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

@Composable
fun RecipeScreenHolder(
    viewModel: RecipeViewModel,
    onBack: () -> Unit,
    onEditClick: () -> Unit,
    onAddToShoppingListClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    DisposableEffect(viewModel) {
        onDispose {
            viewModel.discardUndoTarget()
            viewModel.discardDeletionFailure()
        }
    }
    LaunchedEffect(uiState) {
        if (uiState == RecipeUiState.Closed) onBack()
    }
    RecipeScreen(
        rememberShownUiState(uiState, closed = RecipeUiState.Closed),
        onBack = { if (uiState != RecipeUiState.Closed) onBack() },
        onEditClick = onEditClick,
        onAddToShoppingListClick = onAddToShoppingListClick,
        onRetry = viewModel::retry,
        onUndoAddition = viewModel::undoAddition,
        onUndoTargetDiscardIfStill = viewModel::discardUndoTargetIfStill,
        onDeletionRequest = viewModel::requestDeletion,
        onDeletionCancel = viewModel::cancelDeletion,
        onDeletionConfirm = viewModel::confirmDeletion,
        onDeletionFailureNoticeFinished = viewModel::discardDeletionFailure,
        modifier = modifier,
    )
}

@Composable
fun RecipeScreen(
    uiState: RecipeUiState,
    onBack: () -> Unit,
    onEditClick: () -> Unit,
    onAddToShoppingListClick: () -> Unit,
    onRetry: () -> Unit,
    onUndoAddition: () -> Unit,
    onUndoTargetDiscardIfStill: (SessionRecipeId) -> Unit,
    onDeletionRequest: () -> Unit,
    onDeletionCancel: () -> Unit,
    onDeletionConfirm: () -> Unit,
    onDeletionFailureNoticeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        RecipeUiState.Closed -> Unit
        RecipeUiState.Loading -> RecipeFrame(onBack, modifier) { contentModifier ->
            CenteredContent(contentModifier) { CircularProgressIndicator() }
        }
        RecipeUiState.NoLongerExists -> RecipeFrame(onBack, modifier) { contentModifier ->
            CenteredContent(contentModifier) { Text(stringResource(Res.string.recipe_no_longer_exists)) }
        }
        RecipeUiState.LoadFailed -> RecipeFrame(onBack, modifier) { contentModifier ->
            LoadFailedContent(stringResource(Res.string.recipe_load_failed), onRetry, contentModifier)
        }
        is RecipeUiState.Shown -> ShownRecipe(
            uiState,
            onBack = onBack,
            onEditClick = onEditClick,
            onAddToShoppingListClick = onAddToShoppingListClick,
            onUndoAddition = onUndoAddition,
            onUndoTargetDiscardIfStill = onUndoTargetDiscardIfStill,
            onDeletionRequest = onDeletionRequest,
            onDeletionCancel = onDeletionCancel,
            onDeletionConfirm = onDeletionConfirm,
            onDeletionFailureNoticeFinished = onDeletionFailureNoticeFinished,
            modifier = modifier,
        )
    }
}

@Composable
private fun ShownRecipe(
    state: RecipeUiState.Shown,
    onBack: () -> Unit,
    onEditClick: () -> Unit,
    onAddToShoppingListClick: () -> Unit,
    onUndoAddition: () -> Unit,
    onUndoTargetDiscardIfStill: (SessionRecipeId) -> Unit,
    onDeletionRequest: () -> Unit,
    onDeletionCancel: () -> Unit,
    onDeletionConfirm: () -> Unit,
    onDeletionFailureNoticeFinished: () -> Unit,
    modifier: Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val undoTarget = state.undoTarget
    val isOperable = state.deletionStatus != RecipeDeletionStatus.DELETING
    val addedMessage = stringResource(Res.string.added_to_shopping_list)
    val undoLabel = stringResource(Res.string.added_to_shopping_list_undo)
    val deletionFailedMessage = stringResource(Res.string.recipe_delete_failed)
    val showsDeletionFailure = state.deletionStatus == RecipeDeletionStatus.FAILED
    LaunchedEffect(undoTarget) {
        if (undoTarget == null) return@LaunchedEffect
        when (snackbarHostState.showSnackbar(addedMessage, actionLabel = undoLabel, duration = SnackbarDuration.Short)) {
            SnackbarResult.ActionPerformed -> onUndoAddition()
            SnackbarResult.Dismissed -> onUndoTargetDiscardIfStill(undoTarget)
        }
    }
    LaunchedEffect(showsDeletionFailure) {
        if (!showsDeletionFailure) return@LaunchedEffect
        snackbarHostState.showSnackbar(deletionFailedMessage, duration = SnackbarDuration.Long)
        onDeletionFailureNoticeFinished()
    }
    RecipeFrame(
        onBack = onBack,
        modifier = modifier,
        title = { Text(state.name) },
        topBarActions = {
            if (!state.isDraft) {
                TextButton(onClick = onAddToShoppingListClick, enabled = isOperable) { Text(stringResource(Res.string.recipe_add_to_shopping_list)) }
            }
            TextButton(onClick = onEditClick, enabled = isOperable) { Text(stringResource(Res.string.recipe_edit)) }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { contentModifier -> RecipeContent(state, isOperable, onDeletionRequest, contentModifier) }

    if (state.deletionStatus == RecipeDeletionStatus.CONFIRMING) {
        RecipeDeletionConfirmationDialog(onCancel = onDeletionCancel, onConfirm = onDeletionConfirm)
    }
}

@Composable
private fun RecipeDeletionConfirmationDialog(onCancel: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(Res.string.recipe_delete_title)) },
        text = { Text(stringResource(Res.string.recipe_delete_message)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(Res.string.recipe_delete_confirm)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(Res.string.recipe_delete_cancel)) } },
    )
}

@Composable
private fun RecipeFrame(
    onBack: () -> Unit,
    modifier: Modifier,
    title: @Composable () -> Unit = {},
    topBarActions: @Composable RowScope.() -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    Scaffold(
        modifier = modifier,
        snackbarHost = snackbarHost,
        topBar = {
            TopAppBar(
                title = title,
                navigationIcon = { TextButton(onClick = onBack) { Text(stringResource(Res.string.navigation_back)) } },
                actions = topBarActions,
            )
        },
    ) { innerPadding -> content(Modifier.padding(innerPadding)) }
}

@Composable
private fun RecipeContent(state: RecipeUiState.Shown, isDeletable: Boolean, onDeletionRequest: () -> Unit, modifier: Modifier) {
    LazyColumn(modifier.fillMaxSize()) {
        if (state.isDraft) {
            item { ListItem(headlineContent = { Text(stringResource(Res.string.recipe_draft)) }) }
        }
        item { SectionTitle(stringResource(Res.string.recipe_ingredients)) }
        if (state.ingredients.isEmpty()) {
            item { ListItem(headlineContent = { Text(stringResource(Res.string.recipe_no_ingredients)) }) }
        }
        items(state.ingredients) { ingredient ->
            ListItem(
                headlineContent = { Text(ingredient.name) },
                trailingContent = ingredient.amount?.let { amount -> { Text(amountText(amount)) } },
            )
        }
        state.memo?.let { memo ->
            item { SectionTitle(stringResource(Res.string.recipe_memo)) }
            item { ListItem(headlineContent = { Text(memo) }) }
        }
        item {
            TextButton(onClick = onDeletionRequest, enabled = isDeletable) { Text(stringResource(Res.string.recipe_delete)) }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    ListItem(headlineContent = { Text(text, style = MaterialTheme.typography.titleSmall) })
}

@Preview
@Composable
private fun RecipeScreenShownPreview() {
    RecipeScreenShownPreview(isDraft = false)
}

@Preview
@Composable
private fun RecipeScreenDraftPreview() {
    RecipeScreenShownPreview(isDraft = true)
}

@Preview
@Composable
private fun RecipeScreenConfirmingDeletionPreview() {
    RecipeScreenShownPreview(isDraft = false, deletionStatus = RecipeDeletionStatus.CONFIRMING)
}

@Composable
private fun RecipeScreenShownPreview(isDraft: Boolean, deletionStatus: RecipeDeletionStatus = RecipeDeletionStatus.NOT_REQUESTED) {
    ScreenPreview {
        val halfPiece = Quantity.of(1, 2)?.let { Amount(it, QuantityNotation.FRACTION, AmountUnit.PIECE) }
        val gram = Quantity.of(200)?.let { Amount(it, QuantityNotation.DECIMAL, AmountUnit.GRAM) }
        RecipeScreen(
            uiState = RecipeUiState.Shown(
                name = "生姜焼き",
                isDraft = isDraft,
                ingredients = persistentListOf(
                    RecipeIngredientItem("豚こま肉", gram),
                    RecipeIngredientItem("玉ねぎ", halfPiece),
                    RecipeIngredientItem("生姜", null),
                ),
                memo = "強火で焼く",
                deletionStatus = deletionStatus,
            ),
            onBack = {},
            onEditClick = {},
            onAddToShoppingListClick = {},
            onRetry = {},
            onUndoAddition = {},
            onUndoTargetDiscardIfStill = {},
            onDeletionRequest = {},
            onDeletionCancel = {},
            onDeletionConfirm = {},
            onDeletionFailureNoticeFinished = {},
        )
    }
}

@Preview
@Composable
private fun RecipeScreenNoLongerExistsPreview() {
    ScreenPreview {
        RecipeScreen(RecipeUiState.NoLongerExists, onBack = {}, onEditClick = {}, onAddToShoppingListClick = {}, onRetry = {}, onUndoAddition = {}, onUndoTargetDiscardIfStill = {}, onDeletionRequest = {}, onDeletionCancel = {}, onDeletionConfirm = {}, onDeletionFailureNoticeFinished = {})
    }
}

@Preview
@Composable
private fun RecipeScreenLoadFailedPreview() {
    ScreenPreview {
        RecipeScreen(RecipeUiState.LoadFailed, onBack = {}, onEditClick = {}, onAddToShoppingListClick = {}, onRetry = {}, onUndoAddition = {}, onUndoTargetDiscardIfStill = {}, onDeletionRequest = {}, onDeletionCancel = {}, onDeletionConfirm = {}, onDeletionFailureNoticeFinished = {})
    }
}
