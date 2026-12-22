package com.example.recipedeck.ui.shopping

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeIngredient
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.ui.CenteredContent
import com.example.recipedeck.ui.LoadFailedContent
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.amount.amountText
import com.example.recipedeck.ui.amount.text
import com.example.recipedeck.ui.navigation.CloseBackHandler
import com.example.recipedeck.ui.navigation.CloseButton
import com.example.recipedeck.ui.recipe.SaveFailedMessage
import com.example.recipedeck.ui.recipe.SaveStatus
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_adjust
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_decrease
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_decrease_multiplier
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_discard
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_discard_title
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_do_nothing
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_editor_title
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_increase
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_increase_multiplier
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_no_recipes
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_title
import com.example.recipedeck.ui.resources.navigation_back
import com.example.recipedeck.ui.resources.recipe_cart_add
import com.example.recipedeck.ui.resources.recipe_cart_add_confirm
import com.example.recipedeck.ui.resources.recipe_cart_add_failed
import com.example.recipedeck.ui.resources.recipe_cart_add_title
import com.example.recipedeck.ui.resources.recipe_cart_edit
import com.example.recipedeck.ui.resources.recipe_cart_empty
import com.example.recipedeck.ui.resources.recipe_cart_includes_current_list
import com.example.recipedeck.ui.resources.recipe_cart_ingredient
import com.example.recipedeck.ui.resources.recipe_cart_place
import com.example.recipedeck.ui.resources.recipe_cart_preview_failed
import com.example.recipedeck.ui.resources.recipe_cart_remove
import com.example.recipedeck.ui.resources.recipe_cart_removed
import com.example.recipedeck.ui.resources.recipe_cart_removed_undo
import com.example.recipedeck.ui.resources.recipe_cart_review
import com.example.recipedeck.ui.resources.recipe_cart_title
import com.example.recipedeck.ui.resources.recipe_cart_update
import com.example.recipedeck.ui.resources.recipe_cart_view_items
import com.example.recipedeck.ui.resources.recipe_cart_view_recipes
import com.example.recipedeck.ui.resources.recipe_list_load_failed
import com.example.recipedeck.ui.resources.recipe_load_failed
import com.example.recipedeck.ui.resources.recipe_no_longer_exists
import com.example.recipedeck.ui.resources.session_recipe_editor_times_multiplier
import com.example.recipedeck.ui.resources.shopping_list_unspecified_amount
import com.example.recipedeck.usecase.recipe.GetRecipeResult
import com.example.recipedeck.usecase.recipe.RecipeIngredientWithItem
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

@Composable
fun AddRecipesInBulkScreenHolder(viewModel: AddRecipesInBulkViewModel, onClosed: () -> Unit, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState) {
        if (uiState == AddRecipesInBulkUiState.Closed) onClosed()
    }
    AddRecipesInBulkScreen(uiState, actions = viewModel, editorActions = viewModel.editorActions, modifier = modifier)
}

@Composable
fun AddRecipesInBulkScreen(
    uiState: AddRecipesInBulkUiState,
    actions: AddRecipesInBulkActions,
    editorActions: SessionRecipeEditorActions,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        AddRecipesInBulkUiState.Loading, AddRecipesInBulkUiState.Closed -> ChoosingFrame(actions, modifier) { contentModifier ->
            CenteredContent(contentModifier) { CircularProgressIndicator() }
        }
        AddRecipesInBulkUiState.LoadFailed -> ChoosingFrame(actions, modifier) { contentModifier ->
            LoadFailedContent(stringResource(Res.string.recipe_list_load_failed), actions::retry, contentModifier)
        }
        is AddRecipesInBulkUiState.Open -> when (val page = uiState.state.page) {
            is AddRecipesInBulkPage.Choosing -> ChoosingPage(uiState, page, actions, modifier)
            is AddRecipesInBulkPage.Cart -> CartPage(uiState, page, actions, modifier)
            is AddRecipesInBulkPage.Editing -> EditingPage(page, actions, editorActions, modifier)
        }
    }
}

@Composable
private fun EditingPage(
    editingPage: AddRecipesInBulkPage.Editing,
    actions: AddRecipesInBulkActions,
    editorActions: SessionRecipeEditorActions,
    modifier: Modifier,
) {
    when (editingPage) {
        is AddRecipesInBulkPage.Editing.ChoosableRecipe -> when (val load = editingPage.load) {
            AddRecipesInBulkEditorLoad.Loading -> EditingFrame(editorActions, modifier) { contentModifier ->
                CenteredContent(contentModifier) { CircularProgressIndicator() }
            }
            AddRecipesInBulkEditorLoad.LoadFailed -> EditingFrame(editorActions, modifier) { contentModifier ->
                LoadFailedContent(stringResource(Res.string.recipe_load_failed), actions::retryEditor, contentModifier)
            }
            AddRecipesInBulkEditorLoad.RecipeNoLongerExists -> EditingFrame(editorActions, modifier) { contentModifier ->
                CenteredContent(contentModifier) { Text(stringResource(Res.string.recipe_no_longer_exists)) }
            }
            is AddRecipesInBulkEditorLoad.Loaded -> EditorContent(
                editor = load.editor,
                multiplierSelection = MultiplierSelection(load.multiplier.multiplierToApply, actions::selectEditorMultiplier),
                confirmLabel = stringResource(Res.string.recipe_cart_place),
                actions = editorActions,
                modifier = modifier,
            )
        }
        is AddRecipesInBulkPage.Editing.CartEntry -> EditorContent(
            editor = editingPage.editor,
            multiplierSelection = null,
            confirmLabel = stringResource(Res.string.recipe_cart_update),
            actions = editorActions,
            modifier = modifier,
        )
    }
}

@Composable
private fun EditorContent(
    editor: SessionRecipeEditorUiState,
    multiplierSelection: MultiplierSelection?,
    confirmLabel: String,
    actions: SessionRecipeEditorActions,
    modifier: Modifier,
) {
    EditingFrame(
        actions = actions,
        modifier = modifier,
        topBarActions = { TextButton(onClick = actions::save) { Text(confirmLabel) } },
    ) { contentModifier -> SessionRecipeEditorForm(editor, multiplierSelection, actions, contentModifier) }

    if (editor.isConfirmingDiscard) SessionRecipeDiscardDialog(actions)
}

@Composable
private fun EditingFrame(
    actions: SessionRecipeEditorActions,
    modifier: Modifier,
    topBarActions: @Composable RowScope.() -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    CloseBackHandler(onCloseRequest = actions::requestClose)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.add_recipes_in_bulk_editor_title)) },
                navigationIcon = { CloseButton(onCloseRequest = actions::requestClose, enabled = true) },
                actions = topBarActions,
            )
        },
    ) { innerPadding -> content(Modifier.padding(innerPadding)) }
}

@Composable
private fun ChoosingFrame(
    actions: AddRecipesInBulkActions,
    modifier: Modifier,
    topBarActions: @Composable RowScope.() -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    CloseBackHandler(onCloseRequest = actions::requestClose)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.add_recipes_in_bulk_title)) },
                navigationIcon = { CloseButton(onCloseRequest = actions::requestClose, enabled = true) },
                actions = topBarActions,
            )
        },
    ) { innerPadding -> content(Modifier.padding(innerPadding)) }
}

@Composable
private fun ChoosingPage(
    open: AddRecipesInBulkUiState.Open,
    choosingPage: AddRecipesInBulkPage.Choosing,
    actions: AddRecipesInBulkActions,
    modifier: Modifier,
) {
    val state = open.state

    ChoosingFrame(
        actions = actions,
        modifier = modifier,
        topBarActions = {
            TextButton(onClick = actions::openCart, enabled = state.canOpenCart) {
                Text(stringResource(Res.string.recipe_cart_review, state.contents.entries.size))
            }
        },
    ) { contentModifier ->
        if (open.choosableRecipes.isEmpty()) {
            CenteredContent(contentModifier) { Text(stringResource(Res.string.add_recipes_in_bulk_no_recipes)) }
        } else {
            LazyColumn(contentModifier.fillMaxSize()) {
                items(open.choosableRecipes, key = { it.id.value }) { choice -> ChoosableRecipeContent(choice, actions) }
            }
        }
    }

    if (choosingPage.isConfirmingDiscard) {
        AlertDialog(
            onDismissRequest = actions::keepCart,
            title = { Text(stringResource(Res.string.add_recipes_in_bulk_discard_title)) },
            confirmButton = { TextButton(onClick = actions::discard) { Text(stringResource(Res.string.add_recipes_in_bulk_discard)) } },
            dismissButton = { TextButton(onClick = actions::keepCart) { Text(stringResource(Res.string.add_recipes_in_bulk_do_nothing)) } },
        )
    }
}

@Composable
private fun ChoosableRecipeContent(choice: ChoosableRecipe, actions: AddRecipesInBulkActions) {
    ListItem(
        headlineContent = { Text(choice.name) },
        supportingContent = {
            TextButton(onClick = { actions.editChoosableRecipe(choice.id) }) {
                Text(stringResource(Res.string.add_recipes_in_bulk_adjust))
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val decrease = stringResource(Res.string.add_recipes_in_bulk_decrease_multiplier)
                val increase = stringResource(Res.string.add_recipes_in_bulk_increase_multiplier)
                TextButton(
                    onClick = { actions.decreaseMultiplier(choice.id) },
                    enabled = choice.canDecreaseMultiplier,
                    modifier = Modifier.semantics { contentDescription = decrease },
                ) { Text(stringResource(Res.string.add_recipes_in_bulk_decrease)) }
                Text(stringResource(Res.string.session_recipe_editor_times_multiplier, choice.multiplierToApply.text()))
                TextButton(
                    onClick = { actions.increaseMultiplier(choice.id) },
                    enabled = choice.canIncreaseMultiplier,
                    modifier = Modifier.semantics { contentDescription = increase },
                ) { Text(stringResource(Res.string.add_recipes_in_bulk_increase)) }
                TextButton(onClick = { actions.place(choice.id) }, enabled = !choice.isPlacing) {
                    Text(stringResource(Res.string.recipe_cart_place))
                }
            }
        },
    )
}

@Composable
private fun CartPage(
    open: AddRecipesInBulkUiState.Open,
    cartPage: AddRecipesInBulkPage.Cart,
    actions: AddRecipesInBulkActions,
    modifier: Modifier,
) {
    val state = open.state
    val snackbarHostState = remember { SnackbarHostState() }
    val removedMessage = stringResource(Res.string.recipe_cart_removed)
    val undoLabel = stringResource(Res.string.recipe_cart_removed_undo)
    val lastRemoved = cartPage.lastRemoved
    LaunchedEffect(lastRemoved) {
        if (lastRemoved == null) return@LaunchedEffect
        when (snackbarHostState.showSnackbar(removedMessage, actionLabel = undoLabel, duration = SnackbarDuration.Short)) {
            SnackbarResult.ActionPerformed -> actions.undoRemoval()
            SnackbarResult.Dismissed -> actions.discardRemovalUndoIfStill(lastRemoved)
        }
    }
    val isSaving = cartPage.saveStatus == SaveStatus.Saving

    CloseBackHandler(onCloseRequest = actions::requestClose)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.recipe_cart_title)) },
                navigationIcon = {
                    TextButton(onClick = actions::backToChoosing, enabled = !isSaving) { Text(stringResource(Res.string.navigation_back)) }
                },
                actions = {
                    TextButton(onClick = actions::requestShoppingListAddition, enabled = state.canAddToShoppingList) { Text(stringResource(Res.string.recipe_cart_add)) }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(Modifier.padding(innerPadding).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (cartPage.saveStatus == SaveStatus.Failed) {
                item { SaveFailedMessage(stringResource(Res.string.recipe_cart_add_failed)) }
            }
            item { RecipeCartViewSelector(state.view, actions::selectView) }
            if (state.contents.isEmpty) {
                item { Text(stringResource(Res.string.recipe_cart_empty), modifier = Modifier.padding(horizontal = 16.dp)) }
                return@LazyColumn
            }
            when (state.view) {
                RecipeCartView.ITEMS_IN_CART -> previewItems(open.preview, actions::retryPreview) { shown ->
                    items(shown.itemsInCart) { ItemInCartContent(it) }
                }
                RecipeCartView.ITEMS_AFTER_SHOPPING_LIST_ADDITION -> previewItems(open.preview, actions::retryPreview) { shown ->
                    items(shown.itemsAfterShoppingListAddition) { ItemAfterShoppingListAdditionContent(it) }
                }
                RecipeCartView.RECIPES -> items(open.recipesInCart, key = { it.entry.recipeId.value }) { recipe ->
                    RecipeCartEntryContent(recipe, enabled = !isSaving, actions)
                }
            }
        }
    }

    if (cartPage.isConfirmingShoppingListAddition) {
        AlertDialog(
            onDismissRequest = actions::cancelShoppingListAddition,
            title = { Text(stringResource(Res.string.recipe_cart_add_title)) },
            confirmButton = { TextButton(onClick = actions::confirmShoppingListAddition) { Text(stringResource(Res.string.recipe_cart_add_confirm)) } },
            dismissButton = { TextButton(onClick = actions::cancelShoppingListAddition) { Text(stringResource(Res.string.add_recipes_in_bulk_do_nothing)) } },
        )
    }
}

@Composable
private fun RecipeCartViewSelector(view: RecipeCartView, onSelect: (RecipeCartView) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = view != RecipeCartView.RECIPES,
                onClick = { if (view == RecipeCartView.RECIPES) onSelect(RecipeCartView.ITEMS_IN_CART) },
                label = { Text(stringResource(Res.string.recipe_cart_view_items)) },
            )
            FilterChip(
                selected = view == RecipeCartView.RECIPES,
                onClick = { onSelect(RecipeCartView.RECIPES) },
                label = { Text(stringResource(Res.string.recipe_cart_view_recipes)) },
            )
        }
        if (view != RecipeCartView.RECIPES) {
            val includesCurrentList = view == RecipeCartView.ITEMS_AFTER_SHOPPING_LIST_ADDITION
            Row(
                modifier = Modifier.toggleable(
                    value = includesCurrentList,
                    role = Role.Checkbox,
                    onValueChange = { onSelect(if (it) RecipeCartView.ITEMS_AFTER_SHOPPING_LIST_ADDITION else RecipeCartView.ITEMS_IN_CART) },
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = includesCurrentList, onCheckedChange = null)
                Text(stringResource(Res.string.recipe_cart_includes_current_list))
            }
        }
    }
}

private fun LazyListScope.previewItems(
    preview: RecipeCartPreview,
    onRetry: () -> Unit,
    shownItems: LazyListScope.(RecipeCartPreview.Shown) -> Unit,
) {
    when (preview) {
        RecipeCartPreview.Empty -> Unit
        RecipeCartPreview.Failed -> item {
            LoadFailedContent(stringResource(Res.string.recipe_cart_preview_failed), onRetry, Modifier.fillParentMaxWidth())
        }
        is RecipeCartPreview.Shown -> shownItems(preview)
    }
}

@Composable
private fun ItemInCartContent(item: RecipeCartPreview.ItemInCart) {
    ListItem(
        headlineContent = { Text(item.displayName) },
        trailingContent = { Text(combinedAmountText(item.combinedAmount)) },
    )
}

@Composable
private fun ItemAfterShoppingListAdditionContent(item: RecipeCartPreview.ItemAfterShoppingListAddition) {
    ListItem(
        leadingContent = { Checkbox(checked = item.isPurchased, onCheckedChange = null, enabled = false) },
        headlineContent = { Text(item.displayName) },
        trailingContent = { Text(combinedAmountText(item.combinedAmount)) },
    )
}

@Composable
private fun RecipeCartEntryContent(recipe: RecipeInCart, enabled: Boolean, actions: AddRecipesInBulkActions) {
    val entry = recipe.entry
    ListItem(
        headlineContent = { Text(entry.recipeName.value) },
        supportingContent = {
            Column {
                entry.ingredientsToBuy.forEach { ingredient ->
                    val amount = ingredient.amount?.let { amountText(it) } ?: stringResource(Res.string.shopping_list_unspecified_amount)
                    Text(
                        stringResource(Res.string.recipe_cart_ingredient, ingredient.name, amount),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        trailingContent = {
            Row {
                TextButton(onClick = { actions.editCartEntry(entry.recipeId) }, enabled = recipe.canEdit) {
                    Text(stringResource(Res.string.recipe_cart_edit))
                }
                TextButton(onClick = { actions.remove(entry.recipeId) }, enabled = enabled) { Text(stringResource(Res.string.recipe_cart_remove)) }
            }
        },
    )
}

private fun previewRecipeFound(): GetRecipeResult.Found {
    fun notBlank(raw: String) = checkNotNull(NotBlankString.of(raw)) { "空白でない名前を渡している" }
    val tofu = Item(ItemId("item-tofu"), notBlank("豆腐"))
    val pork = Item(ItemId("item-pork"), notBlank("豚ひき肉"))
    val onePiece = Amount(checkNotNull(Quantity.of(1)) { "1 は数量になる" }, QuantityNotation.DECIMAL, AmountUnit.PIECE)
    val porkGrams = Amount(checkNotNull(Quantity.of(200)) { "200 は数量になる" }, QuantityNotation.DECIMAL, AmountUnit.GRAM)
    return GetRecipeResult.Found(
        recipe = Recipe(
            id = RecipeId("recipe-1"),
            createdAt = Instant.parse("2026-10-04T10:00:00Z"),
            name = notBlank("麻婆豆腐"),
            status = RecipeStatus.READY,
            photoRef = null,
            memo = null,
            ingredients = persistentListOf(RecipeIngredient(tofu.id, onePiece), RecipeIngredient(pork.id, porkGrams)),
        ),
        ingredients = persistentListOf(
            RecipeIngredientWithItem(tofu, onePiece),
            RecipeIngredientWithItem(pork, porkGrams),
        ),
    )
}

private val previewChoosableRecipes = persistentListOf(
    ChoosableRecipe(RecipeId("recipe-1"), "麻婆豆腐", checkNotNull(Multiplier.of(2)) { "2 は倍率になる" }, true, true, isPlacing = false),
    ChoosableRecipe(RecipeId("recipe-2"), "味噌汁", MultiplierChoices.DEFAULT, true, true, isPlacing = false),
)

private val previewState: AddRecipesInBulkState
    get() {
        val recipeId = RecipeId("recipe-1")
        val placing = checkNotNull(AddRecipesInBulkState().withMultiplierIncreased(recipeId).placementStarted(recipeId)) { "選ぶ一覧では入れ始められる" }
        return placing.placementFinished(recipeId, previewRecipeFound())
    }

@Preview
@Composable
private fun AddRecipesInBulkScreenChoosingPreview() {
    ScreenPreview {
        AddRecipesInBulkScreen(AddRecipesInBulkUiState.Open(previewChoosableRecipes, previewState, RecipeCartPreview.Empty), PreviewAddRecipesInBulkActions, PreviewEditorActions)
    }
}

@Preview
@Composable
private fun AddRecipesInBulkScreenConfirmingDiscardPreview() {
    ScreenPreview {
        AddRecipesInBulkScreen(
            AddRecipesInBulkUiState.Open(previewChoosableRecipes, previewState.copy(page = AddRecipesInBulkPage.Choosing(isConfirmingDiscard = true)), RecipeCartPreview.Empty),
            PreviewAddRecipesInBulkActions,
            PreviewEditorActions,
        )
    }
}

@Preview
@Composable
private fun AddRecipesInBulkScreenCartItemsPreview() {
    val combined = CombinedAmount.of(emptyList())
    ScreenPreview {
        AddRecipesInBulkScreen(
            AddRecipesInBulkUiState.Open(
                previewChoosableRecipes,
                previewState.cartOpened(),
                RecipeCartPreview.Shown(
                    itemsInCart = persistentListOf(RecipeCartPreview.ItemInCart("豆腐", combined), RecipeCartPreview.ItemInCart("豚ひき肉", combined)),
                    itemsAfterShoppingListAddition = persistentListOf(),
                ),
            ),
            PreviewAddRecipesInBulkActions,
            PreviewEditorActions,
        )
    }
}

@Preview
@Composable
private fun AddRecipesInBulkScreenCartItemsAfterShoppingListAdditionPreview() {
    val combined = CombinedAmount.of(emptyList())
    ScreenPreview {
        AddRecipesInBulkScreen(
            AddRecipesInBulkUiState.Open(
                previewChoosableRecipes,
                previewState.cartOpened().copy(view = RecipeCartView.ITEMS_AFTER_SHOPPING_LIST_ADDITION),
                RecipeCartPreview.Shown(
                    itemsInCart = persistentListOf(),
                    itemsAfterShoppingListAddition = persistentListOf(
                        RecipeCartPreview.ItemAfterShoppingListAddition("豆腐", combined, isPurchased = false),
                        RecipeCartPreview.ItemAfterShoppingListAddition("長ネギ", combined, isPurchased = true),
                    ),
                ),
            ),
            PreviewAddRecipesInBulkActions,
            PreviewEditorActions,
        )
    }
}

@Preview
@Composable
private fun AddRecipesInBulkScreenCartPreviewFailedPreview() {
    ScreenPreview {
        AddRecipesInBulkScreen(
            AddRecipesInBulkUiState.Open(previewChoosableRecipes, previewState.cartOpened(), RecipeCartPreview.Failed),
            PreviewAddRecipesInBulkActions,
            PreviewEditorActions,
        )
    }
}

@Preview
@Composable
private fun AddRecipesInBulkScreenCartRecipesPreview() {
    ScreenPreview {
        AddRecipesInBulkScreen(
            AddRecipesInBulkUiState.Open(previewChoosableRecipes, previewState.cartOpened().copy(view = RecipeCartView.RECIPES), RecipeCartPreview.Empty),
            PreviewAddRecipesInBulkActions,
            PreviewEditorActions,
        )
    }
}

@Preview
@Composable
private fun AddRecipesInBulkScreenConfirmingAdditionPreview() {
    ScreenPreview {
        AddRecipesInBulkScreen(
            AddRecipesInBulkUiState.Open(previewChoosableRecipes, previewState.cartOpened().shoppingListAdditionRequested(), RecipeCartPreview.Empty),
            PreviewAddRecipesInBulkActions,
            PreviewEditorActions,
        )
    }
}

@Preview
@Composable
private fun AddRecipesInBulkScreenEditingChoosableRecipePreview() {
    val recipeId = RecipeId("recipe-1")
    val editing = checkNotNull(AddRecipesInBulkState().withMultiplierIncreased(recipeId).choosableRecipeEditingStarted(recipeId)) {
        "選ぶ一覧からは調整を始められるはず"
    }.editorLoadFinished(recipeId, previewRecipeFound())
    ScreenPreview {
        AddRecipesInBulkScreen(
            AddRecipesInBulkUiState.Open(previewChoosableRecipes, editing, RecipeCartPreview.Empty),
            PreviewAddRecipesInBulkActions,
            PreviewEditorActions,
        )
    }
}

@Preview
@Composable
private fun AddRecipesInBulkScreenEditingEntryPreview() {
    val recipeId = previewState.contents.entries.single().recipeId
    ScreenPreview {
        AddRecipesInBulkScreen(
            AddRecipesInBulkUiState.Open(
                previewChoosableRecipes,
                previewState.cartOpened().cartEntryEditingStarted(recipeId),
                RecipeCartPreview.Empty,
            ),
            PreviewAddRecipesInBulkActions,
            PreviewEditorActions,
        )
    }
}

@Preview
@Composable
private fun AddRecipesInBulkScreenLoadFailedPreview() {
    ScreenPreview { AddRecipesInBulkScreen(AddRecipesInBulkUiState.LoadFailed, PreviewAddRecipesInBulkActions, PreviewEditorActions) }
}

private object PreviewAddRecipesInBulkActions : AddRecipesInBulkActions {
    override fun retry() = Unit
    override fun increaseMultiplier(recipeId: RecipeId) = Unit
    override fun decreaseMultiplier(recipeId: RecipeId) = Unit
    override fun place(recipeId: RecipeId) = Unit
    override fun editChoosableRecipe(recipeId: RecipeId) = Unit
    override fun editCartEntry(recipeId: RecipeId) = Unit
    override fun retryEditor() = Unit
    override fun selectEditorMultiplier(multiplier: Multiplier) = Unit
    override fun openCart() = Unit
    override fun backToChoosing() = Unit
    override fun selectView(view: RecipeCartView) = Unit
    override fun retryPreview() = Unit
    override fun remove(recipeId: RecipeId) = Unit
    override fun undoRemoval() = Unit
    override fun discardRemovalUndoIfStill(removed: RemovedRecipeCartEntry) = Unit
    override fun requestClose() = Unit
    override fun discard() = Unit
    override fun keepCart() = Unit
    override fun requestShoppingListAddition() = Unit
    override fun cancelShoppingListAddition() = Unit
    override fun confirmShoppingListAddition() = Unit
}

private object PreviewEditorActions : SessionRecipeEditorActions {
    override fun changeRecipeIngredientQuantity(key: Long, quantity: TextFieldValue) = Unit
    override fun insertRecipeIngredientFractionSlash(key: Long) = Unit
    override fun changeRecipeIngredientUnit(key: Long, unit: AmountUnit?) = Unit
    override fun changeExcluded(key: Long, isExcluded: Boolean) = Unit
    override fun changeExtraIngredientName(key: Long, name: String) = Unit
    override fun selectExtraItem(key: Long, item: Item) = Unit
    override fun changeExtraIngredientQuantity(key: Long, quantity: TextFieldValue) = Unit
    override fun insertExtraIngredientFractionSlash(key: Long) = Unit
    override fun changeExtraIngredientUnit(key: Long, unit: AmountUnit?) = Unit
    override fun addExtraIngredient() = Unit
    override fun removeExtraIngredient(key: Long) = Unit
    override fun save() = Unit
    override fun requestClose() = Unit
    override fun discard() = Unit
    override fun keepEditing() = Unit
}
