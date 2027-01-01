package com.example.recipedeck.ui.shopping

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalTextStyle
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
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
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
import com.example.recipedeck.domain.shopping.ShoppingListItemSource
import com.example.recipedeck.domain.shopping.ShoppingListItemSourceId
import com.example.recipedeck.ui.CenteredContent
import com.example.recipedeck.ui.ConfirmationDialog
import com.example.recipedeck.ui.ConfirmationMeaning
import com.example.recipedeck.ui.LoadFailedContent
import com.example.recipedeck.ui.LoadFailedMessage
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.ShownUiState
import com.example.recipedeck.ui.TopBarSurface
import com.example.recipedeck.ui.amount.amountText
import com.example.recipedeck.ui.amount.text
import com.example.recipedeck.ui.navigation.CloseBackHandler
import com.example.recipedeck.ui.navigation.CloseButton
import com.example.recipedeck.ui.recipe.SaveFailedMessage
import com.example.recipedeck.ui.recipe.SaveStatus
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_adjust
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_adjust_spoken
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
import com.example.recipedeck.ui.resources.recipe_cart_item_added_from_cart
import com.example.recipedeck.ui.resources.recipe_cart_item_purchased
import com.example.recipedeck.ui.resources.recipe_cart_place
import com.example.recipedeck.ui.resources.recipe_cart_preview_failed
import com.example.recipedeck.ui.resources.recipe_cart_remove
import com.example.recipedeck.ui.resources.recipe_cart_removed
import com.example.recipedeck.ui.resources.recipe_cart_removed_undo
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
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

@Composable
fun AddRecipesInBulkScreenHolder(viewModel: AddRecipesInBulkViewModel, onClosed: () -> Unit, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState) {
        if (uiState == AddRecipesInBulkUiState.Closed) onClosed()
    }
    ShownUiState(uiState, closed = AddRecipesInBulkUiState.Closed) { shownUiState -> ShownPage(shownUiState, viewModel, modifier) }
}

@Composable
private fun ShownPage(uiState: AddRecipesInBulkUiState, viewModel: AddRecipesInBulkViewModel, modifier: Modifier) {
    when (uiState) {
        AddRecipesInBulkUiState.Closed -> Unit
        AddRecipesInBulkUiState.Loading -> LoadingPage(onCloseRequest = viewModel::requestClose, modifier = modifier)
        AddRecipesInBulkUiState.LoadFailed -> LoadFailedPage(
            onRetry = viewModel::retry,
            onCloseRequest = viewModel::requestClose,
            modifier = modifier,
        )
        is AddRecipesInBulkUiState.Open -> when (val page = uiState.state.page) {
            is AddRecipesInBulkPage.Choosing -> ChoosingPage(
                open = uiState,
                choosingPage = page,
                onMultiplierIncrease = viewModel::increaseMultiplier,
                onMultiplierDecrease = viewModel::decreaseMultiplier,
                onRecipePlace = viewModel::place,
                onChoosableRecipeEdit = viewModel::editChoosableRecipe,
                onCartOpen = viewModel::openCart,
                onCloseRequest = viewModel::requestClose,
                onDiscard = viewModel::discard,
                onDiscardCancel = viewModel::keepCart,
                modifier = modifier,
            )
            is AddRecipesInBulkPage.Cart -> CartPage(
                open = uiState,
                cartPage = page,
                onBackToChoosing = viewModel::backToChoosing,
                onCartViewSelect = viewModel::selectView,
                onPreviewRetry = viewModel::retryPreview,
                onCartEntryEdit = viewModel::editCartEntry,
                onCartEntryRemove = viewModel::remove,
                onRemovalUndo = viewModel::undoRemoval,
                onRemovalUndoDiscardIfStill = viewModel::discardRemovalUndoIfStill,
                onCloseRequest = viewModel::requestClose,
                onShoppingListAdditionRequest = viewModel::requestShoppingListAddition,
                onShoppingListAdditionCancel = viewModel::cancelShoppingListAddition,
                onShoppingListAdditionConfirm = viewModel::confirmShoppingListAddition,
                modifier = modifier,
            )
            is AddRecipesInBulkPage.Editing -> EditingPage(
                editingPage = page,
                editorActions = viewModel.editorActions,
                onEditorRetry = viewModel::retryEditor,
                onEditorMultiplierSelect = viewModel::selectEditorMultiplier,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun LoadingPage(onCloseRequest: () -> Unit, modifier: Modifier) {
    ChoosingFrame(onCloseRequest, modifier) { contentModifier ->
        CenteredContent(contentModifier) { CircularProgressIndicator() }
    }
}

@Composable
private fun LoadFailedPage(onRetry: () -> Unit, onCloseRequest: () -> Unit, modifier: Modifier) {
    ChoosingFrame(onCloseRequest, modifier) { contentModifier ->
        LoadFailedContent(stringResource(Res.string.recipe_list_load_failed), onRetry, contentModifier)
    }
}

@Composable
internal fun EditingPage(
    editingPage: AddRecipesInBulkPage.Editing,
    editorActions: SessionRecipeEditorActions,
    onEditorRetry: () -> Unit,
    onEditorMultiplierSelect: (Multiplier) -> Unit,
    modifier: Modifier,
) {
    when (editingPage) {
        is AddRecipesInBulkPage.Editing.ChoosableRecipe -> when (val load = editingPage.load) {
            AddRecipesInBulkEditorLoad.Loading -> EditingFrame(editorActions, modifier) { contentModifier ->
                CenteredContent(contentModifier) { CircularProgressIndicator() }
            }
            AddRecipesInBulkEditorLoad.LoadFailed -> EditingFrame(editorActions, modifier) { contentModifier ->
                LoadFailedContent(stringResource(Res.string.recipe_load_failed), onEditorRetry, contentModifier)
            }
            AddRecipesInBulkEditorLoad.RecipeNoLongerExists -> EditingFrame(editorActions, modifier) { contentModifier ->
                CenteredContent(contentModifier) { Text(stringResource(Res.string.recipe_no_longer_exists)) }
            }
            is AddRecipesInBulkEditorLoad.Loaded -> EditorContent(
                editor = load.editor,
                multiplierSelection = MultiplierSelection(load.multiplier.multiplierToApply, load.multipliedRecipeAmounts, onEditorMultiplierSelect),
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
        topBar = { EditingTopBar(onCloseRequest = actions::requestClose, actions = topBarActions) },
    ) { innerPadding -> content(Modifier.padding(innerPadding)) }
}

@Composable
private fun EditingTopBar(onCloseRequest: () -> Unit, actions: @Composable RowScope.() -> Unit) {
    TopBarSurface {
        Layout(
            content = {
                CloseButton(onCloseRequest = onCloseRequest, enabled = true)
                Text(
                    stringResource(Res.string.add_recipes_in_bulk_editor_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Row(content = actions)
            },
        ) { measurables, constraints ->
            val (closeMeasurable, titleMeasurable, actionMeasurable) = measurables
            val titleInset = 12.dp.roundToPx()
            val available = constraints.copy(minWidth = 0, minHeight = 0)
            val close = closeMeasurable.measure(available)
            val title = titleMeasurable.measure(available.offset(horizontal = -titleInset))
            val action = actionMeasurable.measure(available)
            val width = constraints.maxWidth
            val buttonsHeight = maxOf(close.height, action.height)
            val fitsInOneLine = close.width + title.width + action.width <= width
            val height = if (fitsInOneLine) maxOf(buttonsHeight, title.height) else buttonsHeight + title.height
            val buttonsCenter = if (fitsInOneLine) height / 2 else buttonsHeight / 2

            layout(width, height) {
                close.placeRelative(0, buttonsCenter - close.height / 2)
                action.placeRelative(width - action.width, buttonsCenter - action.height / 2)
                if (fitsInOneLine) {
                    title.placeRelative(close.width, (height - title.height) / 2)
                } else {
                    title.placeRelative(titleInset, buttonsHeight)
                }
            }
        }
    }
}

@Composable
private fun ChoosingFrame(
    onCloseRequest: () -> Unit,
    modifier: Modifier,
    topBarActions: @Composable RowScope.() -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    CloseBackHandler(onCloseRequest = onCloseRequest)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.add_recipes_in_bulk_title)) },
                navigationIcon = { CloseButton(onCloseRequest = onCloseRequest, enabled = true) },
                actions = topBarActions,
            )
        },
    ) { innerPadding -> content(Modifier.padding(innerPadding)) }
}

@Composable
internal fun ChoosingPage(
    open: AddRecipesInBulkUiState.Open,
    choosingPage: AddRecipesInBulkPage.Choosing,
    onMultiplierIncrease: (RecipeId) -> Unit,
    onMultiplierDecrease: (RecipeId) -> Unit,
    onRecipePlace: (RecipeId) -> Unit,
    onChoosableRecipeEdit: (RecipeId) -> Unit,
    onCartOpen: () -> Unit,
    onCloseRequest: () -> Unit,
    onDiscard: () -> Unit,
    onDiscardCancel: () -> Unit,
    modifier: Modifier,
) {
    val state = open.state

    ChoosingFrame(
        onCloseRequest = onCloseRequest,
        modifier = modifier,
        topBarActions = {
            RecipeCartButton(recipeCount = state.contents.entries.size, enabled = state.canOpenCart, onClick = onCartOpen)
        },
    ) { contentModifier ->
        if (open.choosableRecipes.isEmpty()) {
            CenteredContent(contentModifier) { Text(stringResource(Res.string.add_recipes_in_bulk_no_recipes)) }
        } else {
            LazyColumn(contentModifier.fillMaxSize()) {
                items(open.choosableRecipes, key = { it.id.value }) { choice ->
                    ChoosableRecipeContent(
                        choice = choice,
                        onMultiplierIncrease = { onMultiplierIncrease(choice.id) },
                        onMultiplierDecrease = { onMultiplierDecrease(choice.id) },
                        onPlace = { onRecipePlace(choice.id) },
                        onEdit = { onChoosableRecipeEdit(choice.id) },
                    )
                }
            }
        }
    }

    if (choosingPage.isConfirmingDiscard) {
        ConfirmationDialog(
            title = stringResource(Res.string.add_recipes_in_bulk_discard_title),
            confirmLabel = stringResource(Res.string.add_recipes_in_bulk_discard),
            cancelLabel = stringResource(Res.string.add_recipes_in_bulk_do_nothing),
            confirmMeaning = ConfirmationMeaning.NEGATIVE,
            onConfirm = onDiscard,
            onCancel = onDiscardCancel,
        )
    }
}

@Composable
private fun ChoosableRecipeContent(
    choice: ChoosableRecipe,
    onMultiplierIncrease: () -> Unit,
    onMultiplierDecrease: () -> Unit,
    onPlace: () -> Unit,
    onEdit: () -> Unit,
) {
    val adjust = stringResource(Res.string.add_recipes_in_bulk_adjust_spoken)

    Column(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = ROW_EDGE - ACTION_TEXT_INSET, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(choice.name, Modifier.weight(1f).padding(start = ACTION_TEXT_INSET), style = MaterialTheme.typography.bodyLarge)
            RowAction(onClick = onEdit) {
                Text(
                    stringResource(Res.string.add_recipes_in_bulk_adjust),
                    Modifier.clearAndSetSemantics { contentDescription = adjust },
                )
            }
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            MultiplierStepper(choice, onMultiplierIncrease, onMultiplierDecrease)
            RowAction(onClick = onPlace, enabled = !choice.isPlacing) { Text(stringResource(Res.string.recipe_cart_place)) }
        }
    }
}

@Composable
private fun MultiplierStepper(choice: ChoosableRecipe, onIncrease: () -> Unit, onDecrease: () -> Unit) {
    val decrease = stringResource(Res.string.add_recipes_in_bulk_decrease_multiplier)
    val increase = stringResource(Res.string.add_recipes_in_bulk_increase_multiplier)
    val symbolModifier = Modifier.widthIn(min = MIN_ACTION_WIDTH - ACTION_TEXT_INSET * 2)

    Row(verticalAlignment = Alignment.CenterVertically) {
        RowAction(onClick = onDecrease, enabled = choice.canDecreaseMultiplier) {
            Text(
                stringResource(Res.string.add_recipes_in_bulk_decrease),
                symbolModifier.clearAndSetSemantics { contentDescription = decrease },
            )
        }
        ChosenMultiplier(choice.multiplierToApply)
        RowAction(onClick = onIncrease, enabled = choice.canIncreaseMultiplier) {
            Text(
                stringResource(Res.string.add_recipes_in_bulk_increase),
                symbolModifier.clearAndSetSemantics { contentDescription = increase },
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun RowAction(
    onClick: () -> Unit,
    enabled: Boolean = true,
    label: @Composable RowScope.() -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.widthIn(min = MIN_ACTION_WIDTH),
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = ACTION_TEXT_INSET),
        content = label,
    )
}

private val ROW_EDGE = 16.dp
private val ACTION_TEXT_INSET = 12.dp
private val MIN_ACTION_WIDTH = 48.dp

@Composable
private fun ChosenMultiplier(multiplier: Multiplier) {
    val style = MaterialTheme.typography.labelSmall
    val textMeasurer = rememberTextMeasurer()
    val choiceTexts = MultiplierChoices.ALL.map { stringResource(Res.string.session_recipe_editor_times_multiplier, it.text()) }
    val widestChoice = with(LocalDensity.current) { choiceTexts.maxOf { textMeasurer.measure(it, style).size.width }.toDp() }

    Text(
        stringResource(Res.string.session_recipe_editor_times_multiplier, multiplier.text()),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = style,
        textAlign = TextAlign.Center,
        modifier = Modifier.widthIn(min = widestChoice),
    )
}

@Composable
internal fun CartPage(
    open: AddRecipesInBulkUiState.Open,
    cartPage: AddRecipesInBulkPage.Cart,
    onBackToChoosing: () -> Unit,
    onCartViewSelect: (RecipeCartView) -> Unit,
    onPreviewRetry: () -> Unit,
    onCartEntryEdit: (RecipeId) -> Unit,
    onCartEntryRemove: (RecipeId) -> Unit,
    onRemovalUndo: () -> Unit,
    onRemovalUndoDiscardIfStill: (RemovedRecipeCartEntry) -> Unit,
    onCloseRequest: () -> Unit,
    onShoppingListAdditionRequest: () -> Unit,
    onShoppingListAdditionCancel: () -> Unit,
    onShoppingListAdditionConfirm: () -> Unit,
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
            SnackbarResult.ActionPerformed -> onRemovalUndo()
            SnackbarResult.Dismissed -> onRemovalUndoDiscardIfStill(lastRemoved)
        }
    }
    val isSaving = cartPage.saveStatus == SaveStatus.Saving

    CloseBackHandler(onCloseRequest = onCloseRequest)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.recipe_cart_title)) },
                navigationIcon = {
                    TextButton(onClick = onBackToChoosing, enabled = !isSaving) { Text(stringResource(Res.string.navigation_back)) }
                },
                actions = {
                    TextButton(onClick = onShoppingListAdditionRequest, enabled = state.canAddToShoppingList) { Text(stringResource(Res.string.recipe_cart_add)) }
                },
            )
        },
    ) { innerPadding ->
        val listing = open.recipeCartListing
        LazyColumn(
            modifier = Modifier.padding(innerPadding).fillMaxSize(),
            verticalArrangement = if (listing == RecipeCartListing.PreviewFailed) PreviewFailureCentered else Arrangement.spacedBy(CART_ITEM_SPACING),
        ) {
            if (cartPage.saveStatus == SaveStatus.Failed) {
                item { SaveFailedMessage(stringResource(Res.string.recipe_cart_add_failed)) }
            }
            item { RecipeCartViewSelector(state.view, onCartViewSelect) }
            when (listing) {
                RecipeCartListing.NoRecipes -> item {
                    Text(stringResource(Res.string.recipe_cart_empty), modifier = Modifier.padding(horizontal = 16.dp))
                }
                RecipeCartListing.NoPreview -> Unit
                RecipeCartListing.PreviewFailed -> item {
                    LoadFailedMessage(stringResource(Res.string.recipe_cart_preview_failed), onPreviewRetry, Modifier.fillParentMaxWidth())
                }
                is RecipeCartListing.ItemsInCart -> items(listing.items) { ItemInCartContent(it) }
                is RecipeCartListing.ItemsAfterShoppingListAddition -> items(listing.items) { ItemAfterShoppingListAdditionContent(it) }
                is RecipeCartListing.Recipes -> items(listing.recipes, key = { it.entry.recipeId.value }) { recipe ->
                    RecipeCartEntryContent(
                        recipe = recipe,
                        canRemove = !isSaving,
                        onEdit = { onCartEntryEdit(recipe.entry.recipeId) },
                        onRemove = { onCartEntryRemove(recipe.entry.recipeId) },
                    )
                }
            }
        }
    }

    if (cartPage.isConfirmingShoppingListAddition) {
        ConfirmationDialog(
            title = stringResource(Res.string.recipe_cart_add_title),
            confirmLabel = stringResource(Res.string.recipe_cart_add_confirm),
            cancelLabel = stringResource(Res.string.add_recipes_in_bulk_do_nothing),
            confirmMeaning = ConfirmationMeaning.POSITIVE,
            onConfirm = onShoppingListAdditionConfirm,
            onCancel = onShoppingListAdditionCancel,
        )
    }
}

private sealed interface RecipeCartListing {
    data object NoRecipes : RecipeCartListing
    data object NoPreview : RecipeCartListing
    data object PreviewFailed : RecipeCartListing
    data class ItemsInCart(val items: ImmutableList<RecipeCartPreview.ItemInCart>) : RecipeCartListing
    data class ItemsAfterShoppingListAddition(val items: ImmutableList<RecipeCartPreview.ItemAfterShoppingListAddition>) : RecipeCartListing
    data class Recipes(val recipes: ImmutableList<RecipeInCart>) : RecipeCartListing
}

private val AddRecipesInBulkUiState.Open.recipeCartListing: RecipeCartListing
    get() = when {
        state.contents.isEmpty -> RecipeCartListing.NoRecipes
        state.view == RecipeCartView.RECIPES -> RecipeCartListing.Recipes(recipesInCart)
        else -> when (preview) {
            RecipeCartPreview.Empty -> RecipeCartListing.NoPreview
            RecipeCartPreview.Failed -> RecipeCartListing.PreviewFailed
            is RecipeCartPreview.Shown -> if (state.view == RecipeCartView.ITEMS_IN_CART) {
                RecipeCartListing.ItemsInCart(preview.itemsInCart)
            } else {
                RecipeCartListing.ItemsAfterShoppingListAddition(preview.itemsAfterShoppingListAddition)
            }
        }
    }

private val CART_ITEM_SPACING = 8.dp

private object PreviewFailureCentered : Arrangement.Vertical {
    override val spacing = CART_ITEM_SPACING

    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        var top = 0
        sizes.forEachIndexed { index, size ->
            outPositions[index] = if (index == sizes.lastIndex) top + (totalSize - top - size) / 2 else top
            top += size + spacing.roundToPx()
        }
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

@Composable
private fun ItemInCartContent(item: RecipeCartPreview.ItemInCart) {
    ListItem(
        headlineContent = { Text(item.displayName) },
        trailingContent = { Text(combinedAmountText(item.combinedAmount)) },
    )
}

@Composable
private fun ItemAfterShoppingListAdditionContent(item: RecipeCartPreview.ItemAfterShoppingListAddition) {
    val addedFromCartStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
    val purchasedNameStyle = TextStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, textDecoration = TextDecoration.LineThrough)
    val (nameStyle, amountStyle) = when (item.status) {
        RecipeCartPreview.ItemStatus.ADDED_FROM_CART -> addedFromCartStyle to addedFromCartStyle
        RecipeCartPreview.ItemStatus.UNPURCHASED -> TextStyle.Default to TextStyle.Default
        RecipeCartPreview.ItemStatus.PURCHASED -> purchasedNameStyle to TextStyle.Default
    }
    val spokenStatus = when (item.status) {
        RecipeCartPreview.ItemStatus.ADDED_FROM_CART -> stringResource(Res.string.recipe_cart_item_added_from_cart)
        RecipeCartPreview.ItemStatus.UNPURCHASED -> null
        RecipeCartPreview.ItemStatus.PURCHASED -> stringResource(Res.string.recipe_cart_item_purchased)
    }

    ListItem(
        modifier = Modifier.semantics { if (spokenStatus != null) stateDescription = spokenStatus },
        headlineContent = { Text(item.displayName, style = LocalTextStyle.current.merge(nameStyle)) },
        trailingContent = { Text(combinedAmountText(item.combinedAmount), style = LocalTextStyle.current.merge(amountStyle)) },
    )
}

@Composable
private fun RecipeCartEntryContent(recipe: RecipeInCart, canRemove: Boolean, onEdit: () -> Unit, onRemove: () -> Unit) {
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
                TextButton(onClick = onEdit, enabled = recipe.canEdit) {
                    Text(stringResource(Res.string.recipe_cart_edit))
                }
                TextButton(onClick = onRemove, enabled = canRemove) { Text(stringResource(Res.string.recipe_cart_remove)) }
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

private val previewReadyRecipes: ImmutableList<Recipe>
    get() {
        val mapoTofu = previewRecipeFound().recipe
        val misoSoup = mapoTofu.copy(id = RecipeId("recipe-2"), name = checkNotNull(NotBlankString.of("味噌汁")) { "空白でない名前を渡している" })
        val chickenStirFry = mapoTofu.copy(
            id = RecipeId("recipe-3"),
            name = checkNotNull(NotBlankString.of("鶏むね肉とブロッコリーの塩麹レモン炒め（作り置き用）")) { "空白でない名前を渡している" },
        )
        return persistentListOf(mapoTofu, misoSoup, chickenStirFry)
    }

private val previewState: AddRecipesInBulkState
    get() {
        val recipeId = RecipeId("recipe-1")
        val placing = checkNotNull(AddRecipesInBulkState().withMultiplierIncreased(recipeId).placementStarted(recipeId)) { "選ぶ一覧では入れ始められる" }
        return placing.placementFinished(recipeId, previewRecipeFound())
    }

@Preview
@Composable
private fun ChoosingPageOpenedPreview() {
    ChoosingPagePreview(AddRecipesInBulkPage.Choosing())
}

@Preview(widthDp = 360, heightDp = 800, fontScale = 2f)
@Composable
private fun ChoosingPageLargeTextPreview() {
    ChoosingPagePreview(AddRecipesInBulkPage.Choosing())
}

@Preview
@Composable
private fun ChoosingPageConfirmingDiscardPreview() {
    ChoosingPagePreview(AddRecipesInBulkPage.Choosing(isConfirmingDiscard = true))
}

@Preview
@Composable
private fun CartPageItemsPreview() {
    val combined = CombinedAmount.of(emptyList())
    CartPagePreview(
        state = previewState.cartOpened(),
        preview = RecipeCartPreview.Shown(
            itemsInCart = persistentListOf(RecipeCartPreview.ItemInCart("豆腐", combined), RecipeCartPreview.ItemInCart("豚ひき肉", combined)),
            itemsAfterShoppingListAddition = persistentListOf(),
        ),
    )
}

@Preview
@Composable
private fun CartPageItemsAfterShoppingListAdditionPreview() {
    val (onePiece, grams) = previewRecipeFound().ingredients.map { it.amount }
    fun combined(vararg amounts: Amount?) =
        CombinedAmount.of(amounts.map { ShoppingListItemSource.Manual(ShoppingListItemSourceId("preview"), it, isPurchased = false) })
    CartPagePreview(
        state = previewState.cartOpened().copy(view = RecipeCartView.ITEMS_AFTER_SHOPPING_LIST_ADDITION),
        preview = RecipeCartPreview.Shown(
            itemsInCart = persistentListOf(),
            itemsAfterShoppingListAddition = persistentListOf(
                RecipeCartPreview.ItemAfterShoppingListAddition("長ネギ", combined(onePiece), RecipeCartPreview.ItemStatus.UNPURCHASED),
                RecipeCartPreview.ItemAfterShoppingListAddition("豚ひき肉", combined(grams), RecipeCartPreview.ItemStatus.ADDED_FROM_CART),
                RecipeCartPreview.ItemAfterShoppingListAddition("豆腐", combined(onePiece, onePiece), RecipeCartPreview.ItemStatus.ADDED_FROM_CART),
                RecipeCartPreview.ItemAfterShoppingListAddition("豚バラ肉（薄切り・しゃぶしゃぶ用・国産）", combined(grams), RecipeCartPreview.ItemStatus.ADDED_FROM_CART),
                RecipeCartPreview.ItemAfterShoppingListAddition("しょうゆ", combined(null), RecipeCartPreview.ItemStatus.PURCHASED),
                RecipeCartPreview.ItemAfterShoppingListAddition("有機栽培のカットトマト缶（食塩不使用・4個パック）", combined(grams), RecipeCartPreview.ItemStatus.PURCHASED),
            ),
        ),
    )
}

@Preview
@Composable
private fun CartPagePreviewFailedPreview() {
    CartPagePreview(previewState.cartOpened(), RecipeCartPreview.Failed)
}

@Preview
@Composable
private fun CartPageRecipesPreview() {
    CartPagePreview(previewState.cartOpened().copy(view = RecipeCartView.RECIPES), RecipeCartPreview.Empty)
}

@Preview
@Composable
private fun CartPageConfirmingAdditionPreview() {
    CartPagePreview(previewState.cartOpened().shoppingListAdditionRequested(), RecipeCartPreview.Empty)
}

@Preview
@Composable
private fun EditingPageChoosableRecipePreview() {
    val recipeId = RecipeId("recipe-1")
    val editing = checkNotNull(AddRecipesInBulkState().withMultiplierIncreased(recipeId).choosableRecipeEditingStarted(recipeId)) {
        "選ぶ一覧からは調整を始められるはず"
    }.editorLoadFinished(recipeId, previewRecipeFound())
    EditingPagePreview(editing)
}

@Preview(widthDp = 360, heightDp = 800, fontScale = 2f)
@Composable
private fun EditingPageLargeTextPreview() {
    EditingPageChoosableRecipePreview()
}

@Preview
@Composable
private fun EditingPageCartEntryPreview() {
    val recipeId = previewState.contents.entries.single().recipeId
    EditingPagePreview(previewState.cartOpened().cartEntryEditingStarted(recipeId))
}

@Preview
@Composable
private fun EditingPageLoadFailedPreview() {
    val recipeId = RecipeId("recipe-1")
    val editing = checkNotNull(AddRecipesInBulkState().choosableRecipeEditingStarted(recipeId)) {
        "選ぶ一覧からは調整を始められるはず"
    }.editorLoadFinished(recipeId, GetRecipeResult.Unexpected(IllegalStateException()))
    EditingPagePreview(editing)
}

@Preview
@Composable
private fun LoadFailedPagePreview() {
    ScreenPreview { LoadFailedPage(onRetry = {}, onCloseRequest = {}, modifier = Modifier) }
}

@Composable
private fun ChoosingPagePreview(page: AddRecipesInBulkPage.Choosing) {
    ScreenPreview {
        ChoosingPage(
            open = AddRecipesInBulkUiState.Open(previewReadyRecipes, previewState.copy(page = page), RecipeCartPreview.Empty),
            choosingPage = page,
            onMultiplierIncrease = {},
            onMultiplierDecrease = {},
            onRecipePlace = {},
            onChoosableRecipeEdit = {},
            onCartOpen = {},
            onCloseRequest = {},
            onDiscard = {},
            onDiscardCancel = {},
            modifier = Modifier,
        )
    }
}

@Composable
private fun CartPagePreview(state: AddRecipesInBulkState, preview: RecipeCartPreview) {
    ScreenPreview {
        CartPage(
            open = AddRecipesInBulkUiState.Open(previewReadyRecipes, state, preview),
            cartPage = checkNotNull(state.page as? AddRecipesInBulkPage.Cart) { "カートを開いた状態を渡している" },
            onBackToChoosing = {},
            onCartViewSelect = {},
            onPreviewRetry = {},
            onCartEntryEdit = {},
            onCartEntryRemove = {},
            onRemovalUndo = {},
            onRemovalUndoDiscardIfStill = {},
            onCloseRequest = {},
            onShoppingListAdditionRequest = {},
            onShoppingListAdditionCancel = {},
            onShoppingListAdditionConfirm = {},
            modifier = Modifier,
        )
    }
}

@Composable
private fun EditingPagePreview(state: AddRecipesInBulkState) {
    ScreenPreview {
        EditingPage(
            editingPage = checkNotNull(state.page as? AddRecipesInBulkPage.Editing) { "材料の調整を開いた状態を渡している" },
            editorActions = PreviewEditorActions,
            onEditorRetry = {},
            onEditorMultiplierSelect = {},
            modifier = Modifier,
        )
    }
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
