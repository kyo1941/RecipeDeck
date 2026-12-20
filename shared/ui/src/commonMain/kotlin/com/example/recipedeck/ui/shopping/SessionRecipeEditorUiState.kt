package com.example.recipedeck.ui.shopping

import androidx.compose.ui.text.input.TextFieldValue
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.ui.recipe.FoundItems
import com.example.recipedeck.ui.recipe.ItemQuery
import com.example.recipedeck.ui.recipe.SaveStatus

interface SessionRecipeEditorActions {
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

sealed interface SessionRecipeEditorOutcome<out T> {
    data class Continue<out T>(val editor: T) : SessionRecipeEditorOutcome<T>

    data object Finish : SessionRecipeEditorOutcome<Nothing>
}

data class SessionRecipeEditorUiState(
    val form: SessionRecipeForm,
    private val initialForm: SessionRecipeForm,
    private val isSaveRequested: Boolean = false,
    val saveStatus: SaveStatus = SaveStatus.Idle,
    val isConfirmingDiscard: Boolean = false,
    val itemQuery: ItemQuery? = null,
    private val foundItems: FoundItems? = null,
) {
    val hasUnsavedChanges: Boolean get() = !form.hasSameContentAs(initialForm)

    val extraIngredientKeysRequiringName: Set<Long>
        get() = if (isSaveRequested) {
            form.extraIngredients.rows.filter { it.ingredient.toInput().requiresDisplayName }.map { it.key }.toSet()
        } else {
            emptySet()
        }

    val shownFoundItems: FoundItems?
        get() = foundItems?.takeIf { found ->
            found.query == itemQuery &&
                saveStatus != SaveStatus.Saving &&
                form.extraIngredients.rows.any { it.key == found.query.ingredientKey && it.ingredient.name == found.query.keyword }
        }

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

    /** 保存しないので、名前がなく分量がある材料は、保存の結果を待たずにここで弾き、その欄を示す。 */
    fun completed(): SessionRecipeEditorOutcome<SessionRecipeEditorUiState> = when {
        saveStatus == SaveStatus.Saving -> SessionRecipeEditorOutcome.Continue(this)
        form.toInputs().any { it.ingredient.requiresDisplayName } -> SessionRecipeEditorOutcome.Continue(copy(isSaveRequested = true))
        else -> SessionRecipeEditorOutcome.Finish
    }

    fun saveRejected(): SessionRecipeEditorUiState = if (saveStatus == SaveStatus.Saving) copy(saveStatus = SaveStatus.Idle) else this

    fun saveFailed(): SessionRecipeEditorUiState = if (saveStatus == SaveStatus.Saving) copy(saveStatus = SaveStatus.Failed) else this

    fun discardConfirmationRequested(): SessionRecipeEditorUiState =
        if (saveStatus == SaveStatus.Saving) this else copy(isConfirmingDiscard = true)

    fun saved(): SessionRecipeEditorOutcome<SessionRecipeEditorUiState> =
        if (saveStatus == SaveStatus.Saving) SessionRecipeEditorOutcome.Finish else SessionRecipeEditorOutcome.Continue(this)

    companion object {
        fun startingWith(form: SessionRecipeForm) = SessionRecipeEditorUiState(form = form, initialForm = form)
    }
}

data class SessionRecipeEditorWithMultiplier(
    val editor: SessionRecipeEditorUiState,
    val multiplierToApply: Multiplier,
    private val initialMultiplierToApply: Multiplier,
) {
    val hasUnsavedChanges: Boolean get() = multiplierToApply != initialMultiplierToApply || editor.hasUnsavedChanges

    fun withMultiplierSelected(multiplier: Multiplier): SessionRecipeEditorWithMultiplier =
        if (editor.saveStatus == SaveStatus.Saving) this else copy(multiplierToApply = multiplier)

    fun withEditorChanged(transform: (SessionRecipeEditorUiState) -> SessionRecipeEditorUiState): SessionRecipeEditorWithMultiplier =
        copy(editor = transform(editor))

    fun closeRequested(): SessionRecipeEditorOutcome<SessionRecipeEditorWithMultiplier> = when {
        editor.saveStatus == SaveStatus.Saving -> SessionRecipeEditorOutcome.Continue(this)
        hasUnsavedChanges -> SessionRecipeEditorOutcome.Continue(copy(editor = editor.discardConfirmationRequested()))
        else -> SessionRecipeEditorOutcome.Finish
    }

    companion object {
        fun startingWith(form: SessionRecipeForm, multiplierToApply: Multiplier = MultiplierChoices.DEFAULT) =
            SessionRecipeEditorWithMultiplier(
                editor = SessionRecipeEditorUiState.startingWith(form),
                multiplierToApply = multiplierToApply,
                initialMultiplierToApply = multiplierToApply,
            )
    }
}
