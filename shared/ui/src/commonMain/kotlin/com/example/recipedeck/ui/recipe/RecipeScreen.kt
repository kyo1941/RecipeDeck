package com.example.recipedeck.ui.recipe

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.added_to_shopping_list
import com.example.recipedeck.ui.resources.added_to_shopping_list_undo
import com.example.recipedeck.ui.resources.navigation_back
import com.example.recipedeck.ui.resources.recipe_add_to_shopping_list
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
    addedToShoppingList: SessionRecipeId?,
    onAddedToShoppingListTaken: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(addedToShoppingList) {
        if (addedToShoppingList != null) {
            viewModel.showAddedToShoppingList(addedToShoppingList)
            onAddedToShoppingListTaken()
        }
    }
    RecipeScreen(
        uiState,
        onBack = onBack,
        onEditClick = onEditClick,
        onAddToShoppingListClick = onAddToShoppingListClick,
        onRetry = viewModel::retry,
        onUndoAddingToShoppingList = viewModel::undoAddingToShoppingList,
        onAddedToShoppingListDismiss = viewModel::dismissAddedToShoppingList,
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
    onUndoAddingToShoppingList: () -> Unit,
    onAddedToShoppingListDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val addedToShoppingList = (uiState as? RecipeUiState.Shown)?.addedToShoppingList
    val addedMessage = stringResource(Res.string.added_to_shopping_list)
    val undoLabel = stringResource(Res.string.added_to_shopping_list_undo)
    LaunchedEffect(addedToShoppingList) {
        if (addedToShoppingList == null) return@LaunchedEffect
        when (snackbarHostState.showSnackbar(addedMessage, actionLabel = undoLabel, duration = SnackbarDuration.Short)) {
            SnackbarResult.ActionPerformed -> onUndoAddingToShoppingList()
            SnackbarResult.Dismissed -> onAddedToShoppingListDismiss()
        }
    }
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text((uiState as? RecipeUiState.Shown)?.name.orEmpty()) },
                navigationIcon = { TextButton(onClick = onBack) { Text(stringResource(Res.string.navigation_back)) } },
                actions = {
                    if (uiState is RecipeUiState.Shown) {
                        if (!uiState.isDraft) {
                            TextButton(onClick = onAddToShoppingListClick) { Text(stringResource(Res.string.recipe_add_to_shopping_list)) }
                        }
                        TextButton(onClick = onEditClick) { Text(stringResource(Res.string.recipe_edit)) }
                    }
                },
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)
        when (val state = uiState) {
            RecipeUiState.Loading -> CenteredContent(contentModifier) { CircularProgressIndicator() }
            is RecipeUiState.Shown -> RecipeContent(state, contentModifier)
            RecipeUiState.NoLongerExists -> CenteredContent(contentModifier) { Text(stringResource(Res.string.recipe_no_longer_exists)) }
            RecipeUiState.LoadFailed -> LoadFailedContent(stringResource(Res.string.recipe_load_failed), onRetry, contentModifier)
        }
    }
}

@Composable
private fun RecipeContent(state: RecipeUiState.Shown, modifier: Modifier) {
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

@Composable
private fun RecipeScreenShownPreview(isDraft: Boolean) {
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
            ),
            onBack = {},
            onEditClick = {},
            onAddToShoppingListClick = {},
            onRetry = {},
            onUndoAddingToShoppingList = {},
            onAddedToShoppingListDismiss = {},
        )
    }
}

@Preview
@Composable
private fun RecipeScreenNoLongerExistsPreview() {
    ScreenPreview {
        RecipeScreen(RecipeUiState.NoLongerExists, onBack = {}, onEditClick = {}, onAddToShoppingListClick = {}, onRetry = {}, onUndoAddingToShoppingList = {}, onAddedToShoppingListDismiss = {})
    }
}

@Preview
@Composable
private fun RecipeScreenLoadFailedPreview() {
    ScreenPreview {
        RecipeScreen(RecipeUiState.LoadFailed, onBack = {}, onEditClick = {}, onAddToShoppingListClick = {}, onRetry = {}, onUndoAddingToShoppingList = {}, onAddedToShoppingListDismiss = {})
    }
}
