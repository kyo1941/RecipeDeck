package com.example.recipedeck.ui.shopping

import androidx.compose.ui.text.input.TextFieldValue
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.ui.recipe.FoundItems
import com.example.recipedeck.ui.recipe.ItemQuery
import com.example.recipedeck.ui.recipe.SaveStatus

interface SessionRecipeEditorActions {
    fun selectMultiplier(multiplier: Multiplier)
    fun changeRecipeIngredientQuantity(key: Long, quantity: TextFieldValue)
    fun insertRecipeIngredientFractionSlash(key: Long)
    fun changeRecipeIngredientUnit(key: Long, unit: AmountUnit?)
    fun changeExcluded(key: Long, isExcluded: Boolean)
    fun changeExtraIngredientName(key: Long, name: String)
    fun selectExtraItem(key: Long, item: Item)
    fun changeExtraIngredientQuantity(key: Long, quantity: TextFieldValue)
    fun insertExtraIngredientFractionSlash(key: Long)
    fun changeExtraIngredientUnit(key: Long, unit: AmountUnit?)
    fun addExtraIngredient()
    fun removeExtraIngredient(key: Long)
    fun save()
    fun requestClose()
    fun discard()
    fun keepEditing()
}

sealed interface SessionRecipeEditorOutcome {
    data class Continue(val editor: SessionRecipeEditorUiState) : SessionRecipeEditorOutcome

    data object Finish : SessionRecipeEditorOutcome
}

data class SessionRecipeEditorUiState(
    val form: SessionRecipeForm,
    val chosenMultiplier: Multiplier,
    private val initialForm: SessionRecipeForm,
    private val initialChosenMultiplier: Multiplier,
    private val isSaveRequested: Boolean = false,
    val saveStatus: SaveStatus = SaveStatus.Idle,
    val isConfirmingDiscard: Boolean = false,
    val itemQuery: ItemQuery? = null,
    private val foundItems: FoundItems? = null,
) {
    val hasUnsavedChanges: Boolean get() = chosenMultiplier != initialChosenMultiplier || !form.hasSameContentAs(initialForm)

    val extraIngredientKeysRequiringName: Set<Long>
        get() = if (isSaveRequested) {
            form.extraIngredients.rows.filter { it.ingredient.toInput().isInvalid }.map { it.key }.toSet()
        } else {
            emptySet()
        }

    val shownFoundItems: FoundItems?
        get() = foundItems?.takeIf { found ->
            found.query == itemQuery &&
                saveStatus != SaveStatus.Saving &&
                form.extraIngredients.rows.any { it.key == found.query.ingredientKey && it.ingredient.name == found.query.keyword }
        }

    fun withMultiplierSelected(multiplier: Multiplier): SessionRecipeEditorUiState =
        if (saveStatus == SaveStatus.Saving) this else copy(chosenMultiplier = multiplier)

    fun withFormChanged(transform: (SessionRecipeForm) -> SessionRecipeForm): SessionRecipeEditorUiState =
        if (saveStatus == SaveStatus.Saving) this else copy(form = transform(form))

    fun withExtraIngredientNameChanged(key: Long, name: String): SessionRecipeEditorUiState =
        if (saveStatus == SaveStatus.Saving) {
            this
        } else {
            copy(form = form.withExtraIngredientChanged(key) { it.withName(name) }, itemQuery = ItemQuery(key, name))
        }

    fun withExtraItemSelected(key: Long, item: Item): SessionRecipeEditorUiState =
        if (saveStatus == SaveStatus.Saving) {
            this
        } else {
            copy(form = form.withExtraIngredientChanged(key) { it.withItemSelected(item) }, itemQuery = null)
        }

    fun saveRequested(): SessionRecipeEditorUiState? =
        if (saveStatus == SaveStatus.Saving) null else copy(isSaveRequested = true, saveStatus = SaveStatus.Saving)

    fun saveRejected(): SessionRecipeEditorUiState = if (saveStatus == SaveStatus.Saving) copy(saveStatus = SaveStatus.Idle) else this

    fun saveFailed(): SessionRecipeEditorUiState = if (saveStatus == SaveStatus.Saving) copy(saveStatus = SaveStatus.Failed) else this

    fun closeRequested(): SessionRecipeEditorOutcome = when {
        saveStatus == SaveStatus.Saving -> SessionRecipeEditorOutcome.Continue(this)
        hasUnsavedChanges -> SessionRecipeEditorOutcome.Continue(copy(isConfirmingDiscard = true))
        else -> SessionRecipeEditorOutcome.Finish
    }

    fun saved(): SessionRecipeEditorOutcome =
        if (saveStatus == SaveStatus.Saving) SessionRecipeEditorOutcome.Finish else SessionRecipeEditorOutcome.Continue(this)

    companion object {
        fun startingWith(form: SessionRecipeForm, chosenMultiplier: Multiplier = MultiplierChoices.DEFAULT) =
            SessionRecipeEditorUiState(form = form, chosenMultiplier = chosenMultiplier, initialForm = form, initialChosenMultiplier = chosenMultiplier)
    }
}
