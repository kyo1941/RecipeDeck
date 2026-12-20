package com.example.recipedeck.ui.shopping

import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.ui.recipe.SaveStatus
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toImmutableSet

data class AddRecipesInBulkState(
    val contents: RecipeCartContents = RecipeCartContents(),
    val page: AddRecipesInBulkPage = AddRecipesInBulkPage.Choosing(),
    val view: RecipeCartView = RecipeCartView.ITEMS_IN_CART,
    private val multipliersToApply: ImmutableMap<RecipeId, Multiplier> = persistentMapOf(),
    private val placingRecipeIds: ImmutableSet<RecipeId> = persistentSetOf(),
) {
    val canOpenCart: Boolean get() = page is AddRecipesInBulkPage.Choosing && !contents.isEmpty

    val canAddToShoppingList: Boolean get() = page is AddRecipesInBulkPage.Cart && !contents.isEmpty && !isPlacingAnyRecipe && !isSaving

    fun multiplierToApplyOf(recipeId: RecipeId): Multiplier = multipliersToApply[recipeId] ?: MultiplierChoices.DEFAULT

    fun isPlacing(recipeId: RecipeId): Boolean = recipeId in placingRecipeIds

    fun canIncreaseMultiplier(recipeId: RecipeId): Boolean = multiplierNextTo(recipeId, offset = 1) != null

    fun canDecreaseMultiplier(recipeId: RecipeId): Boolean = multiplierNextTo(recipeId, offset = -1) != null

    fun canEditCartEntry(recipeId: RecipeId): Boolean = page is AddRecipesInBulkPage.Cart && !isSaving && !isPlacing(recipeId)

    fun withMultiplierIncreased(recipeId: RecipeId): AddRecipesInBulkState = withMultiplierChosen(recipeId, multiplierNextTo(recipeId, offset = 1))

    fun withMultiplierDecreased(recipeId: RecipeId): AddRecipesInBulkState = withMultiplierChosen(recipeId, multiplierNextTo(recipeId, offset = -1))

    fun placementStarted(recipeId: RecipeId): AddRecipesInBulkState? =
        if (page !is AddRecipesInBulkPage.Choosing || isPlacing(recipeId)) null else copy(placingRecipeIds = (placingRecipeIds + recipeId).toImmutableSet())

    fun placementFinished(recipeId: RecipeId, result: ObserveRecipeResult): AddRecipesInBulkState {
        val placed = (result as? ObserveRecipeResult.Found)?.let { contentsWithPlaced(recipeId, SessionRecipeForm.of(it), multiplierToApplyOf(recipeId)) }
        return copy(contents = placed ?: contents, placingRecipeIds = (placingRecipeIds - recipeId).toImmutableSet())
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
        if (page is AddRecipesInBulkPage.Choosing && !isPlacing(recipeId)) {
            copy(page = AddRecipesInBulkPage.Editing.ChoosableRecipe(recipeId, AddRecipesInBulkEditorLoad.Loading))
        } else {
            null
        }

    fun cartEntryEditingStarted(recipeId: RecipeId): AddRecipesInBulkState {
        if (!canEditCartEntry(recipeId)) return this
        val entry = contents.entries.find { it.recipeId == recipeId } ?: return this
        val editor = SessionRecipeEditorUiState.startingWith(entry.form)
        return copy(page = AddRecipesInBulkPage.Editing.CartEntry(recipeId, editor))
    }

    fun editorLoadFinished(recipeId: RecipeId, result: ObserveRecipeResult): AddRecipesInBulkState {
        val editingPage = page as? AddRecipesInBulkPage.Editing.ChoosableRecipe ?: return this
        if (editingPage.recipeId != recipeId || editingPage.load != AddRecipesInBulkEditorLoad.Loading) return this
        val load = when (result) {
            is ObserveRecipeResult.Found ->
                AddRecipesInBulkEditorLoad.Loaded.startingWith(SessionRecipeForm.of(result), multiplierToApplyOf(recipeId))
            ObserveRecipeResult.RecipeNoLongerExists -> AddRecipesInBulkEditorLoad.RecipeNoLongerExists
            is ObserveRecipeResult.Unexpected -> AddRecipesInBulkEditorLoad.LoadFailed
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
        return copy(page = editingPage.copy(load = load.withMultiplierSelected(multiplier)))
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
            when (val outcome = loaded.editor.completed()) {
                is SessionRecipeEditorOutcome.Continue -> copy(page = editingPage.copy(load = loaded.copy(editor = outcome.editor)))
                SessionRecipeEditorOutcome.Finish -> {
                    val placed = contentsWithPlaced(editingPage.recipeId, loaded.editor.form, loaded.multiplierToApply) ?: return null
                    copy(contents = placed, page = AddRecipesInBulkPage.Choosing())
                }
            }
        }
        is AddRecipesInBulkPage.Editing.CartEntry -> when (val outcome = editingPage.editor.completed()) {
            is SessionRecipeEditorOutcome.Continue -> copy(page = editingPage.copy(editor = outcome.editor))
            SessionRecipeEditorOutcome.Finish -> {
                val entry = contents.entries.find { it.recipeId == editingPage.recipeId } ?: return editingCancelled()
                copy(contents = contents.replaced(entry.copy(form = editingPage.editor.form)), page = AddRecipesInBulkPage.Cart())
            }
        }
        is AddRecipesInBulkPage.Choosing, is AddRecipesInBulkPage.Cart -> this
    }

    fun editingCloseRequested(): AddRecipesInBulkState = when (val editingPage = page) {
        is AddRecipesInBulkPage.Editing.ChoosableRecipe -> when (val load = editingPage.load) {
            is AddRecipesInBulkEditorLoad.Loaded -> when (val outcome = load.closeRequested()) {
                is SessionRecipeEditorOutcome.Continue -> copy(page = editingPage.copy(load = load.copy(editor = outcome.editor)))
                SessionRecipeEditorOutcome.Finish -> copy(page = AddRecipesInBulkPage.Choosing())
            }
            AddRecipesInBulkEditorLoad.Loading,
            AddRecipesInBulkEditorLoad.LoadFailed,
            AddRecipesInBulkEditorLoad.RecipeNoLongerExists,
            -> copy(page = AddRecipesInBulkPage.Choosing())
        }
        is AddRecipesInBulkPage.Editing.CartEntry -> when (val outcome = editingPage.editor.closeRequested()) {
            is SessionRecipeEditorOutcome.Continue -> copy(page = editingPage.copy(editor = outcome.editor))
            SessionRecipeEditorOutcome.Finish -> copy(page = AddRecipesInBulkPage.Cart())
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

    private val isPlacingAnyRecipe: Boolean get() = placingRecipeIds.isNotEmpty()

    private fun contentsWithPlaced(recipeId: RecipeId, form: SessionRecipeForm, multiplierToApply: Multiplier): RecipeCartContents? {
        val multiplied = form.multipliedBy(multiplierToApply) ?: return null
        return contents.placed(RecipeCartEntry(recipeId, appliedMultiplier = multiplierToApply, form = multiplied))
    }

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
        val multiplierToApply: Multiplier,
        private val initialMultiplierToApply: Multiplier,
    ) : AddRecipesInBulkEditorLoad {
        val hasUnsavedChanges: Boolean get() = multiplierToApply != initialMultiplierToApply || editor.hasUnsavedChanges

        fun withMultiplierSelected(multiplier: Multiplier): Loaded =
            if (editor.saveStatus == SaveStatus.Saving) this else copy(multiplierToApply = multiplier)

        fun closeRequested(): SessionRecipeEditorOutcome =
            editor.closeRequested(hasOtherUnsavedChanges = multiplierToApply != initialMultiplierToApply)

        companion object {
            fun startingWith(form: SessionRecipeForm, multiplierToApply: Multiplier) = Loaded(
                editor = SessionRecipeEditorUiState.startingWith(form),
                multiplierToApply = multiplierToApply,
                initialMultiplierToApply = multiplierToApply,
            )
        }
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
        val editor: SessionRecipeEditorUiState?

        data class ChoosableRecipe(override val recipeId: RecipeId, val load: AddRecipesInBulkEditorLoad) : Editing {
            override val editor: SessionRecipeEditorUiState? get() = (load as? AddRecipesInBulkEditorLoad.Loaded)?.editor
        }

        data class CartEntry(override val recipeId: RecipeId, override val editor: SessionRecipeEditorUiState) : Editing
    }
}

sealed interface AddRecipesInBulkStatus {
    data class InProgress(val state: AddRecipesInBulkState) : AddRecipesInBulkStatus

    data object Finished : AddRecipesInBulkStatus
}

enum class RecipeCartView { ITEMS_IN_CART, ITEMS_AFTER_SHOPPING_LIST_ADDITION, RECIPES }
