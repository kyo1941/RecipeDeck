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
    private val multipliersToApply: ImmutableMap<RecipeId, Multiplier> = persistentMapOf(),
    private val placingRecipeIds: ImmutableSet<RecipeId> = persistentSetOf(),
) {
    val canOpenCart: Boolean get() = page is AddRecipesInBulkPage.Choosing && !contents.isEmpty

    val canAddToShoppingList: Boolean get() = page is AddRecipesInBulkPage.Cart && !contents.isEmpty && !isPlacingAnyRecipe && !isSaving

    fun multiplierToApplyOf(recipeId: RecipeId): Multiplier = multipliersToApply[recipeId] ?: MultiplierChoices.DEFAULT

    fun isPlacing(recipeId: RecipeId): Boolean = recipeId in placingRecipeIds

    fun canIncreaseMultiplier(recipeId: RecipeId): Boolean = multiplierNextTo(recipeId, offset = 1) != null

    fun canDecreaseMultiplier(recipeId: RecipeId): Boolean = multiplierNextTo(recipeId, offset = -1) != null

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

    fun closeRequested(): AddRecipesInBulkStatus = when (page) {
        is AddRecipesInBulkPage.Choosing ->
            if (contents.isEmpty) AddRecipesInBulkStatus.Finished else AddRecipesInBulkStatus.InProgress(copy(page = page.copy(isConfirmingDiscard = true)))
        is AddRecipesInBulkPage.Cart -> AddRecipesInBulkStatus.InProgress(backToChoosingRequested())
    }

    fun discardConfirmed(): AddRecipesInBulkStatus =
        if ((page as? AddRecipesInBulkPage.Choosing)?.isConfirmingDiscard == true) AddRecipesInBulkStatus.Finished else AddRecipesInBulkStatus.InProgress(this)

    fun discardCancelled(): AddRecipesInBulkState {
        val choosing = page as? AddRecipesInBulkPage.Choosing ?: return this
        return copy(page = choosing.copy(isConfirmingDiscard = false))
    }

    fun additionRequested(): AddRecipesInBulkState {
        val cartPage = page as? AddRecipesInBulkPage.Cart ?: return this
        return if (canAddToShoppingList) copy(page = cartPage.copy(isConfirmingAddition = true)) else this
    }

    fun additionCancelled(): AddRecipesInBulkState {
        val cartPage = page as? AddRecipesInBulkPage.Cart ?: return this
        return copy(page = cartPage.copy(isConfirmingAddition = false))
    }

    fun additionConfirmed(): AddRecipesInBulkState? {
        val cartPage = page as? AddRecipesInBulkPage.Cart ?: return null
        if (!cartPage.isConfirmingAddition || !canAddToShoppingList) return null
        return copy(page = cartPage.copy(isConfirmingAddition = false, saveStatus = SaveStatus.Saving, lastRemoved = null))
    }

    fun added(): AddRecipesInBulkStatus = if (isSaving) AddRecipesInBulkStatus.Finished else AddRecipesInBulkStatus.InProgress(this)

    fun additionFailed(): AddRecipesInBulkState {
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

sealed interface AddRecipesInBulkPage {
    data class Choosing(val isConfirmingDiscard: Boolean = false) : AddRecipesInBulkPage

    data class Cart(
        val isConfirmingAddition: Boolean = false,
        val saveStatus: SaveStatus = SaveStatus.Idle,
        val lastRemoved: RemovedRecipeCartEntry? = null,
    ) : AddRecipesInBulkPage
}

sealed interface AddRecipesInBulkStatus {
    data class InProgress(val state: AddRecipesInBulkState) : AddRecipesInBulkStatus

    data object Finished : AddRecipesInBulkStatus
}
