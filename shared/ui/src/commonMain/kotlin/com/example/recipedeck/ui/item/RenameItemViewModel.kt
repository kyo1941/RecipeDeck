package com.example.recipedeck.ui.item

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.ui.recipe.LeftoverRecipeEditStore
import com.example.recipedeck.usecase.item.GetItemResult
import com.example.recipedeck.usecase.item.GetItemUseCase
import com.example.recipedeck.usecase.item.MergeItemsResult
import com.example.recipedeck.usecase.item.MergeItemsUseCase
import com.example.recipedeck.usecase.item.RenameItemResult
import com.example.recipedeck.usecase.item.RenameItemUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

interface RenameItemActions : ItemEditorActions {
    fun retry()
    fun merge()
    fun cancelMerge()
}

class RenameItemViewModel(
    private val itemId: ItemId,
    private val getItem: GetItemUseCase,
    private val renameItem: RenameItemUseCase,
    private val mergeItems: MergeItemsUseCase,
    private val leftoverEdits: LeftoverRecipeEditStore,
    registeredItemFinder: RegisteredItemFinder,
) : ViewModel(),
    RenameItemActions {
    private val _uiState = MutableStateFlow<RenameItemUiState>(RenameItemUiState.Loading)
    val uiState: StateFlow<RenameItemUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch { load() }
        viewModelScope.launch {
            val displayNames = _uiState.filterIsInstance<RenameItemUiState.Editing>().map { it.editor.displayName }
            registeredItemFinder.registeredItemMatches(displayNames, renamingItemId = itemId).collect { match ->
                updateEditor { it.registeredItemFound(match) }
            }
        }
    }

    override fun retry() {
        if (_uiState.value != RenameItemUiState.LoadFailed) return
        _uiState.value = RenameItemUiState.Loading
        viewModelScope.launch { load() }
    }

    override fun changeDisplayName(displayName: String) = updateEditor { it.withDisplayNameChanged(displayName) }

    override fun save() {
        val editing = _uiState.value as? RenameItemUiState.Editing ?: return
        val saving = editing.editor.saveRequested() ?: return
        _uiState.value = RenameItemUiState.Editing(saving)
        viewModelScope.launch {
            when (val result = renameItem(itemId, saving.displayName)) {
                is RenameItemResult.Renamed -> {
                    leftoverEdits.replaceItem(itemId, result.renamedItem)
                    _uiState.value = RenameItemUiState.Closed
                }
                RenameItemResult.DisplayNameRequired -> updateEditor { it.displayNameRequired() }
                is RenameItemResult.AlreadyExists ->
                    _uiState.value = RenameItemUiState.ConfirmingMerge(saving.alreadyRegistered(result.existingItem), result.existingItem)
                RenameItemResult.ItemNoLongerExists -> _uiState.value = RenameItemUiState.NoLongerExists
                is RenameItemResult.Unexpected -> {
                    logger.e(result.cause) { "Item の表示名を変えられなかった" }
                    updateEditor { it.saveFailed() }
                }
            }
        }
    }

    override fun merge() {
        val confirming = _uiState.value as? RenameItemUiState.ConfirmingMerge ?: return
        val saving = confirming.editor.saveRequested() ?: return
        val itemToKeep = confirming.itemToKeep
        _uiState.value = RenameItemUiState.Editing(saving)
        viewModelScope.launch {
            when (val result = mergeItems(itemIdToRemove = itemId, itemIdToKeep = itemToKeep.id)) {
                MergeItemsResult.Merged -> {
                    leftoverEdits.replaceItem(itemId, itemToKeep)
                    _uiState.value = RenameItemUiState.Closed
                }
                MergeItemsResult.SameItem -> _uiState.value = RenameItemUiState.Closed
                MergeItemsResult.ItemNoLongerExists -> _uiState.value = RenameItemUiState.NoLongerExists
                is MergeItemsResult.Unexpected -> {
                    logger.e(result.cause) { "Item をまとめられなかった" }
                    updateEditor { it.saveFailed() }
                }
            }
        }
    }

    override fun cancelMerge() {
        val confirming = _uiState.value as? RenameItemUiState.ConfirmingMerge ?: return
        _uiState.value = RenameItemUiState.Editing(confirming.editor)
    }

    override fun requestClose() {
        _uiState.value = when (val state = _uiState.value) {
            is RenameItemUiState.Editing -> when (val outcome = state.editor.closeRequested()) {
                is ItemEditorOutcome.Continue -> RenameItemUiState.Editing(outcome.editor)
                ItemEditorOutcome.Finish -> RenameItemUiState.Closed
            }
            is RenameItemUiState.ConfirmingMerge -> state
            RenameItemUiState.Loading,
            RenameItemUiState.LoadFailed,
            RenameItemUiState.NoLongerExists,
            RenameItemUiState.Closed,
            -> RenameItemUiState.Closed
        }
    }

    override fun discard() {
        _uiState.value = RenameItemUiState.Closed
    }

    override fun keepEditing() = updateEditor { it.discardCanceled() }

    private suspend fun load() {
        val result = getItem(itemId)
        if (result is GetItemResult.Unexpected) logger.e(result.cause) { "Item を読み込めなかった" }
        if (_uiState.value == RenameItemUiState.Loading) _uiState.value = result.toUiState()
    }

    private fun updateEditor(transform: (ItemEditorUiState) -> ItemEditorUiState) {
        val editing = _uiState.value as? RenameItemUiState.Editing ?: return
        _uiState.value = RenameItemUiState.Editing(transform(editing.editor))
    }

    private companion object {
        val logger = Logger.withTag("RenameItemViewModel")
    }
}

fun interface RenameItemViewModelFactory {
    fun create(itemId: ItemId): RenameItemViewModel
}

sealed interface RenameItemUiState {
    data object Loading : RenameItemUiState
    data object LoadFailed : RenameItemUiState
    data object NoLongerExists : RenameItemUiState
    data class Editing(val editor: ItemEditorUiState) : RenameItemUiState
    data class ConfirmingMerge(val editor: ItemEditorUiState, val itemToKeep: Item) : RenameItemUiState
    data object Closed : RenameItemUiState
}

private fun GetItemResult.toUiState(): RenameItemUiState = when (this) {
    is GetItemResult.Found -> RenameItemUiState.Editing(ItemEditorUiState.startingWith(item.displayName.value))
    GetItemResult.ItemNoLongerExists -> RenameItemUiState.NoLongerExists
    is GetItemResult.Unexpected -> RenameItemUiState.LoadFailed
}
