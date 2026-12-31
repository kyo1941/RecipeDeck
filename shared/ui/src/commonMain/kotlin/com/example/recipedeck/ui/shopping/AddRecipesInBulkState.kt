package com.example.recipedeck.ui.shopping

import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.ui.recipe.SaveStatus
import com.example.recipedeck.usecase.recipe.GetRecipeResult
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap

data class AddRecipesInBulkState(
    val contents: RecipeCartContents = RecipeCartContents(),
    val page: AddRecipesInBulkPage = AddRecipesInBulkPage.Choosing(),
    val view: RecipeCartView = RecipeCartView.ITEMS_IN_CART,
    private val multipliersToApply: ImmutableMap<RecipeId, Multiplier> = persistentMapOf(),
    private val multipliersOfPlacingRecipes: ImmutableMap<RecipeId, Multiplier> = persistentMapOf(),
) {
    val canOpenCart: Boolean get() = page is AddRecipesInBulkPage.Choosing && !contents.isEmpty

    val canAddToShoppingList: Boolean get() = page is AddRecipesInBulkPage.Cart && !contents.isEmpty && !isPlacingAnyRecipe && !isSaving

    fun multiplierToApplyOf(recipeId: RecipeId): Multiplier = multipliersToApply[recipeId] ?: MultiplierChoices.DEFAULT

    fun isPlacing(recipeId: RecipeId): Boolean = recipeId in multipliersOfPlacingRecipes

    fun canIncreaseMultiplier(recipeId: RecipeId): Boolean = multiplierNextTo(recipeId, offset = 1) != null

    fun canDecreaseMultiplier(recipeId: RecipeId): Boolean = multiplierNextTo(recipeId, offset = -1) != null

    fun canEditCartEntry(recipeId: RecipeId): Boolean = page is AddRecipesInBulkPage.Cart && !isSaving && !isPlacing(recipeId)

    fun withMultiplierIncreased(recipeId: RecipeId): AddRecipesInBulkState = withMultiplierChosen(recipeId, multiplierNextTo(recipeId, offset = 1))

    fun withMultiplierDecreased(recipeId: RecipeId): AddRecipesInBulkState = withMultiplierChosen(recipeId, multiplierNextTo(recipeId, offset = -1))

    fun placementStarted(recipeId: RecipeId): AddRecipesInBulkState? =
        if (page !is AddRecipesInBulkPage.Choosing || isPlacing(recipeId)) {
            null
        } else {
            copy(multipliersOfPlacingRecipes = (multipliersOfPlacingRecipes + (recipeId to multiplierToApplyOf(recipeId))).toImmutableMap())
        }

    fun placementFinished(recipeId: RecipeId, result: GetRecipeResult): AddRecipesInBulkState {
        val multiplier = multipliersOfPlacingRecipes[recipeId] ?: return this
        val placed = (result as? GetRecipeResult.Found)?.let { found ->
            RecipeCartEntry.of(found, multiplier)?.let(contents::placed)
        }
        return copy(contents = placed ?: contents, multipliersOfPlacingRecipes = (multipliersOfPlacingRecipes - recipeId).toImmutableMap())
    }

    fun cartOpened(): AddRecipesInBulkState = if (canOpenCart) copy(page = AddRecipesInBulkPage.Cart()) else this

    fun backToChoosingRequested(): AddRecipesInBulkState =
        if (page is AddRecipesInBulkPage.Cart && !isSaving) copy(page = AddRecipesInBulkPage.Choosing()) else this

    fun removed(recipeId: RecipeId): AddRecipesInBulkState {
        val cartPage = page as? AddRecipesInBulkPage.Cart ?: return this
        if (isSaving) return this
        val removal = contents.removalOf(recipeId) ?: return this
        return copy(contents = contents.removed(removal), page = cartPage.copy(lastRemoved = removal))
    }

    fun removalUndone(): AddRecipesInBulkState {
        val cartPage = page as? AddRecipesInBulkPage.Cart ?: return this
        val removed = cartPage.lastRemoved ?: return this
        if (isSaving) return this
        return copy(contents = contents.restored(removed), page = cartPage.copy(lastRemoved = null))
    }

    fun removalUndoDiscardedIfStill(removed: RemovedRecipeCartEntry): AddRecipesInBulkState {
        val cartPage = page as? AddRecipesInBulkPage.Cart ?: return this
        return if (cartPage.lastRemoved == removed) copy(page = cartPage.copy(lastRemoved = null)) else this
    }

    fun choosableRecipeEditingStarted(recipeId: RecipeId): AddRecipesInBulkState? =
        if (page is AddRecipesInBulkPage.Choosing) {
            copy(page = AddRecipesInBulkPage.Editing.ChoosableRecipe(recipeId, AddRecipesInBulkEditorLoad.Loading))
        } else {
            null
        }

    fun cartEntryEditingStarted(recipeId: RecipeId): AddRecipesInBulkState {
        if (!canEditCartEntry(recipeId)) return this
        val entry = contents.entries.find { it.recipeId == recipeId } ?: return this
        val editor = SessionRecipeEditorUiState.startingWith(SessionRecipeForm.of(entry))
        return copy(page = AddRecipesInBulkPage.Editing.CartEntry(recipeId, editor))
    }

    fun editorLoadFinished(recipeId: RecipeId, result: GetRecipeResult): AddRecipesInBulkState {
        val editingPage = page as? AddRecipesInBulkPage.Editing.ChoosableRecipe ?: return this
        if (editingPage.recipeId != recipeId || editingPage.load != AddRecipesInBulkEditorLoad.Loading) return this
        val load = when (result) {
            is GetRecipeResult.Found -> AddRecipesInBulkEditorLoad.Loaded(
                editor = SessionRecipeEditorUiState.startingWith(SessionRecipeForm.of(result)),
                multiplier = MultiplierSelectionState.startingWith(multiplierToApplyOf(recipeId)),
            )
            GetRecipeResult.RecipeNoLongerExists -> AddRecipesInBulkEditorLoad.RecipeNoLongerExists
            is GetRecipeResult.Unexpected -> AddRecipesInBulkEditorLoad.LoadFailed
        }
        return copy(page = editingPage.copy(load = load))
    }

    fun editorLoadRetried(): AddRecipesInBulkState? {
        val editingPage = page as? AddRecipesInBulkPage.Editing.ChoosableRecipe ?: return null
        if (editingPage.load != AddRecipesInBulkEditorLoad.LoadFailed) return null
        return copy(page = editingPage.copy(load = AddRecipesInBulkEditorLoad.Loading))
    }

    fun withEditorMultiplierSelected(multiplier: Multiplier): AddRecipesInBulkState {
        val editingPage = page as? AddRecipesInBulkPage.Editing.ChoosableRecipe ?: return this
        val load = editingPage.load as? AddRecipesInBulkEditorLoad.Loaded ?: return this
        return copy(page = editingPage.copy(load = load.copy(multiplier = load.multiplier.withSelected(multiplier))))
    }

    fun withEditorChanged(transform: (SessionRecipeEditorUiState) -> SessionRecipeEditorUiState): AddRecipesInBulkState =
        when (val editingPage = page) {
            is AddRecipesInBulkPage.Editing.ChoosableRecipe -> {
                val load = editingPage.load
                if (load is AddRecipesInBulkEditorLoad.Loaded) copy(page = editingPage.copy(load = load.copy(editor = transform(load.editor)))) else this
            }
            is AddRecipesInBulkPage.Editing.CartEntry -> copy(page = editingPage.copy(editor = transform(editingPage.editor)))
            is AddRecipesInBulkPage.Choosing, is AddRecipesInBulkPage.Cart -> this
        }

    fun editingFinished(): AddRecipesInBulkState? = when (val editingPage = page) {
        is AddRecipesInBulkPage.Editing.ChoosableRecipe -> {
            val loaded = editingPage.load as? AddRecipesInBulkEditorLoad.Loaded ?: return this
            when (val status = loaded.editor.completed()) {
                is SessionRecipeEditorStatus.InProgress -> copy(page = editingPage.copy(load = loaded.copy(editor = status.editor)))
                SessionRecipeEditorStatus.Finished -> {
                    val entry = loaded.editor.form.toMultipliedCartEntry(editingPage.recipeId, loaded.multiplier.multiplierToApply) ?: return null
                    val placed = contents.placed(entry) ?: return null
                    copy(contents = placed, page = AddRecipesInBulkPage.Choosing())
                }
            }
        }
        is AddRecipesInBulkPage.Editing.CartEntry -> when (val status = editingPage.editor.completed()) {
            is SessionRecipeEditorStatus.InProgress -> copy(page = editingPage.copy(editor = status.editor))
            SessionRecipeEditorStatus.Finished -> {
                val entry = contents.entries.find { it.recipeId == editingPage.recipeId } ?: return editingCancelled()
                val updated = editingPage.editor.form.toCartEntry(entry.recipeId, entry.appliedMultiplier)
                copy(contents = contents.replaced(updated), page = AddRecipesInBulkPage.Cart())
            }
        }
        is AddRecipesInBulkPage.Choosing, is AddRecipesInBulkPage.Cart -> this
    }

    fun editingCloseRequested(): AddRecipesInBulkState = when (val editingPage = page) {
        is AddRecipesInBulkPage.Editing.ChoosableRecipe -> when (val load = editingPage.load) {
            is AddRecipesInBulkEditorLoad.Loaded ->
                if (load.editor.hasUnsavedChanges || load.multiplier.hasUnsavedChanges) {
                    copy(page = editingPage.copy(load = load.copy(editor = load.editor.discardConfirmationRequested())))
                } else {
                    copy(page = AddRecipesInBulkPage.Choosing())
                }
            AddRecipesInBulkEditorLoad.Loading,
            AddRecipesInBulkEditorLoad.LoadFailed,
            AddRecipesInBulkEditorLoad.RecipeNoLongerExists,
            -> copy(page = AddRecipesInBulkPage.Choosing())
        }
        is AddRecipesInBulkPage.Editing.CartEntry ->
            if (editingPage.editor.hasUnsavedChanges) {
                copy(page = editingPage.copy(editor = editingPage.editor.discardConfirmationRequested()))
            } else {
                copy(page = AddRecipesInBulkPage.Cart())
            }
        is AddRecipesInBulkPage.Choosing, is AddRecipesInBulkPage.Cart -> this
    }

    fun editingCancelled(): AddRecipesInBulkState = when (page) {
        is AddRecipesInBulkPage.Editing.ChoosableRecipe -> copy(page = AddRecipesInBulkPage.Choosing())
        is AddRecipesInBulkPage.Editing.CartEntry -> copy(page = AddRecipesInBulkPage.Cart())
        is AddRecipesInBulkPage.Choosing, is AddRecipesInBulkPage.Cart -> this
    }

    fun closeRequested(): AddRecipesInBulkStatus = when (page) {
        is AddRecipesInBulkPage.Choosing ->
            if (contents.isEmpty) AddRecipesInBulkStatus.Finished else AddRecipesInBulkStatus.InProgress(copy(page = page.copy(isConfirmingDiscard = true)))
        is AddRecipesInBulkPage.Cart -> AddRecipesInBulkStatus.InProgress(backToChoosingRequested())
        is AddRecipesInBulkPage.Editing -> AddRecipesInBulkStatus.InProgress(this)
    }

    fun discardConfirmed(): AddRecipesInBulkStatus =
        if ((page as? AddRecipesInBulkPage.Choosing)?.isConfirmingDiscard == true) AddRecipesInBulkStatus.Finished else AddRecipesInBulkStatus.InProgress(this)

    fun discardCancelled(): AddRecipesInBulkState {
        val choosing = page as? AddRecipesInBulkPage.Choosing ?: return this
        return copy(page = choosing.copy(isConfirmingDiscard = false))
    }

    fun shoppingListAdditionRequested(): AddRecipesInBulkState {
        val cartPage = page as? AddRecipesInBulkPage.Cart ?: return this
        return if (canAddToShoppingList) copy(page = cartPage.copy(isConfirmingShoppingListAddition = true)) else this
    }

    fun shoppingListAdditionCancelled(): AddRecipesInBulkState {
        val cartPage = page as? AddRecipesInBulkPage.Cart ?: return this
        return copy(page = cartPage.copy(isConfirmingShoppingListAddition = false))
    }

    fun shoppingListAdditionConfirmed(): AddRecipesInBulkState? {
        val cartPage = page as? AddRecipesInBulkPage.Cart ?: return null
        if (!cartPage.isConfirmingShoppingListAddition || !canAddToShoppingList) return null
        return copy(page = cartPage.copy(isConfirmingShoppingListAddition = false, saveStatus = SaveStatus.Saving, lastRemoved = null))
    }

    fun addedToShoppingList(): AddRecipesInBulkStatus = if (isSaving) AddRecipesInBulkStatus.Finished else AddRecipesInBulkStatus.InProgress(this)

    fun shoppingListAdditionFailed(): AddRecipesInBulkState {
        val cartPage = page as? AddRecipesInBulkPage.Cart ?: return this
        return if (isSaving) copy(page = cartPage.copy(saveStatus = SaveStatus.Failed)) else this
    }

    private val isSaving: Boolean get() = (page as? AddRecipesInBulkPage.Cart)?.saveStatus == SaveStatus.Saving

    private val isPlacingAnyRecipe: Boolean get() = multipliersOfPlacingRecipes.isNotEmpty()

    private fun withMultiplierChosen(recipeId: RecipeId, multiplier: Multiplier?): AddRecipesInBulkState {
        if (multiplier == null) return this
        return copy(multipliersToApply = (multipliersToApply + (recipeId to multiplier)).toImmutableMap())
    }

    private fun multiplierNextTo(recipeId: RecipeId, offset: Int): Multiplier? {
        val choices = MultiplierChoices.ALL
        return choices.getOrNull(choices.indexOf(multiplierToApplyOf(recipeId)) + offset)
    }
}

sealed interface AddRecipesInBulkEditorLoad {
    data object Loading : AddRecipesInBulkEditorLoad
    data object LoadFailed : AddRecipesInBulkEditorLoad
    data object RecipeNoLongerExists : AddRecipesInBulkEditorLoad
    data class Loaded(
        val editor: SessionRecipeEditorUiState,
        val multiplier: MultiplierSelectionState,
    ) : AddRecipesInBulkEditorLoad {
        val multipliedRecipeAmounts: ImmutableMap<Long, Amount?> get() = editor.form.recipeAmountsChangedBy(multiplier.multiplierToApply)
    }
}

sealed interface AddRecipesInBulkPage {
    data class Choosing(val isConfirmingDiscard: Boolean = false) : AddRecipesInBulkPage

    data class Cart(
        val isConfirmingShoppingListAddition: Boolean = false,
        val saveStatus: SaveStatus = SaveStatus.Idle,
        val lastRemoved: RemovedRecipeCartEntry? = null,
    ) : AddRecipesInBulkPage

    sealed interface Editing : AddRecipesInBulkPage {
        val recipeId: RecipeId

        data class ChoosableRecipe(override val recipeId: RecipeId, val load: AddRecipesInBulkEditorLoad) : Editing

        data class CartEntry(override val recipeId: RecipeId, val editor: SessionRecipeEditorUiState) : Editing
    }
}

sealed interface AddRecipesInBulkStatus {
    data class InProgress(val state: AddRecipesInBulkState) : AddRecipesInBulkStatus

    data object Finished : AddRecipesInBulkStatus
}

enum class RecipeCartView { ITEMS_IN_CART, ITEMS_AFTER_SHOPPING_LIST_ADDITION, RECIPES }
