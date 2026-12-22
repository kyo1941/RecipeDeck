package com.example.recipedeck.ui.item

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.example.recipedeck.usecase.item.CreateItemResult
import com.example.recipedeck.usecase.item.CreateItemUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class CreateItemViewModel(
    private val createItem: CreateItemUseCase,
    registeredItemFinder: RegisteredItemFinder,
) : ViewModel(),
    ItemEditorActions {
    private val _uiState = MutableStateFlow<CreateItemUiState>(CreateItemUiState.Editing(ItemEditorUiState.startingWith("")))
    val uiState: StateFlow<CreateItemUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val displayNames = _uiState.filterIsInstance<CreateItemUiState.Editing>().map { it.editor.displayName }
            registeredItemFinder.registeredItemMatches(displayNames, renamingItemId = null).collect { match ->
                updateEditor { it.registeredItemFound(match) }
            }
        }
    }

    override fun changeDisplayName(displayName: String) = updateEditor { it.withDisplayNameChanged(displayName) }

    override fun save() {
        val saving = when (val state = _uiState.value) {
            is CreateItemUiState.Editing -> state.editor.saveRequested() ?: return
            CreateItemUiState.Closed -> return
        }
        _uiState.value = CreateItemUiState.Editing(saving)
        viewModelScope.launch {
            when (val result = createItem(saving.displayName)) {
                is CreateItemResult.Created -> _uiState.value = CreateItemUiState.Closed
                CreateItemResult.DisplayNameRequired -> updateEditor { it.displayNameRequired() }
                is CreateItemResult.AlreadyExists -> updateEditor { it.alreadyRegistered(result.existingItem) }
                is CreateItemResult.Unexpected -> {
                    logger.e(result.cause) { "Item を作成できなかった" }
                    updateEditor { it.saveFailed() }
                }
            }
        }
    }

    override fun requestClose() {
        when (val state = _uiState.value) {
            is CreateItemUiState.Editing -> _uiState.value = when (val outcome = state.editor.closeRequested()) {
                is ItemEditorOutcome.Continue -> CreateItemUiState.Editing(outcome.editor)
                ItemEditorOutcome.Finish -> CreateItemUiState.Closed
            }
            CreateItemUiState.Closed -> Unit
        }
    }

    override fun discard() {
        _uiState.value = CreateItemUiState.Closed
    }

    override fun keepEditing() = updateEditor { it.discardCanceled() }

    private fun updateEditor(transform: (ItemEditorUiState) -> ItemEditorUiState) {
        when (val state = _uiState.value) {
            is CreateItemUiState.Editing -> _uiState.value = CreateItemUiState.Editing(transform(state.editor))
            CreateItemUiState.Closed -> Unit
        }
    }

    private companion object {
        val logger = Logger.withTag("CreateItemViewModel")
    }
}

sealed interface CreateItemUiState {
    data class Editing(val editor: ItemEditorUiState) : CreateItemUiState
    data object Closed : CreateItemUiState
}
