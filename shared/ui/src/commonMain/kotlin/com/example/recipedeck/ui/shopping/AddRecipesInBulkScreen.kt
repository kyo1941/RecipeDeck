package com.example.recipedeck.ui.shopping

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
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
import com.example.recipedeck.ui.amount.text
import com.example.recipedeck.ui.navigation.ModalBackHandler
import com.example.recipedeck.ui.navigation.ModalCloseButton
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_decrease
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_decrease_multiplier
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_discard
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_discard_title
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_do_nothing
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_increase
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_increase_multiplier
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_no_recipes
import com.example.recipedeck.ui.resources.add_recipes_in_bulk_title
import com.example.recipedeck.ui.resources.recipe_cart_place
import com.example.recipedeck.ui.resources.recipe_list_load_failed
import com.example.recipedeck.ui.resources.session_recipe_editor_times_multiplier
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

@Composable
fun AddRecipesInBulkScreenHolder(viewModel: AddRecipesInBulkViewModel, onClosed: () -> Unit, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState) {
        if (uiState == AddRecipesInBulkUiState.Closed) onClosed()
    }
    AddRecipesInBulkScreen(uiState, actions = viewModel, modifier = modifier)
}

@Composable
fun AddRecipesInBulkScreen(
    uiState: AddRecipesInBulkUiState,
    actions: AddRecipesInBulkActions,
    modifier: Modifier = Modifier,
) {
    ModalBackHandler(onCloseRequest = actions::requestClose)
    ChoosingPage(uiState, (uiState as? AddRecipesInBulkUiState.Open)?.state?.page as? AddRecipesInBulkPage.Choosing, actions, modifier)
}

@Composable
private fun ChoosingPage(
    uiState: AddRecipesInBulkUiState,
    choosing: AddRecipesInBulkPage.Choosing?,
    actions: AddRecipesInBulkActions,
    modifier: Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.add_recipes_in_bulk_title)) },
                navigationIcon = { ModalCloseButton(onCloseRequest = actions::requestClose, enabled = true) },
            )
        },
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)
        when (uiState) {
            AddRecipesInBulkUiState.Loading, AddRecipesInBulkUiState.Closed -> CenteredContent(contentModifier) { CircularProgressIndicator() }
            AddRecipesInBulkUiState.LoadFailed -> LoadFailedContent(stringResource(Res.string.recipe_list_load_failed), actions::retry, contentModifier)
            is AddRecipesInBulkUiState.Open -> if (uiState.choosableRecipes.isEmpty()) {
                CenteredContent(contentModifier) { Text(stringResource(Res.string.add_recipes_in_bulk_no_recipes)) }
            } else {
                LazyColumn(contentModifier.fillMaxSize()) {
                    items(uiState.choosableRecipes, key = { it.id.value }) { choice -> ChoosableRecipeContent(choice, actions) }
                }
            }
        }
    }

    if (choosing?.isConfirmingDiscard == true) {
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

private fun previewRecipeFound(): ObserveRecipeResult.Found {
    fun notBlank(raw: String) = checkNotNull(NotBlankString.of(raw)) { "空白でない名前を渡している" }
    val tofu = Item(ItemId("item-tofu"), notBlank("豆腐"))
    val pork = Item(ItemId("item-pork"), notBlank("豚ひき肉"))
    val onePiece = Amount(checkNotNull(Quantity.of(1)) { "1 は数量になる" }, QuantityNotation.DECIMAL, AmountUnit.PIECE)
    val porkGrams = Amount(checkNotNull(Quantity.of(200)) { "200 は数量になる" }, QuantityNotation.DECIMAL, AmountUnit.GRAM)
    return ObserveRecipeResult.Found(
        recipe = Recipe(
            id = RecipeId("recipe-1"),
            name = notBlank("麻婆豆腐"),
            status = RecipeStatus.READY,
            photoRef = null,
            memo = null,
            ingredients = persistentListOf(RecipeIngredient(tofu.id, onePiece), RecipeIngredient(pork.id, porkGrams)),
        ),
        ingredients = persistentListOf(
            ObserveRecipeResult.Found.Ingredient(tofu, onePiece),
            ObserveRecipeResult.Found.Ingredient(pork, porkGrams),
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
        return AddRecipesInBulkState().withMultiplierIncreased(recipeId).placementFinished(recipeId, previewRecipeFound())
    }

@Preview
@Composable
private fun AddRecipesInBulkScreenChoosingPreview() {
    ScreenPreview {
        AddRecipesInBulkScreen(AddRecipesInBulkUiState.Open(previewChoosableRecipes, previewState, RecipeCartPreview.Empty), PreviewAddRecipesInBulkActions)
    }
}

@Preview
@Composable
private fun AddRecipesInBulkScreenConfirmingDiscardPreview() {
    ScreenPreview {
        AddRecipesInBulkScreen(
            AddRecipesInBulkUiState.Open(previewChoosableRecipes, previewState.copy(page = AddRecipesInBulkPage.Choosing(isConfirmingDiscard = true)), RecipeCartPreview.Empty),
            PreviewAddRecipesInBulkActions,
        )
    }
}

@Preview
@Composable
private fun AddRecipesInBulkScreenLoadFailedPreview() {
    ScreenPreview { AddRecipesInBulkScreen(AddRecipesInBulkUiState.LoadFailed, PreviewAddRecipesInBulkActions) }
}

private object PreviewAddRecipesInBulkActions : AddRecipesInBulkActions {
    override fun retry() = Unit
    override fun increaseMultiplier(recipeId: RecipeId) = Unit
    override fun decreaseMultiplier(recipeId: RecipeId) = Unit
    override fun place(recipeId: RecipeId) = Unit
    override fun editChoosableRecipe(recipeId: RecipeId) = Unit
    override fun editCartEntry(recipeId: RecipeId) = Unit
    override fun retryEditor() = Unit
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
