package com.example.recipedeck.ui.item

import com.example.recipedeck.domain.item.Item

interface ItemEditorActions {
    fun changeDisplayName(displayName: String)
    fun save()
    fun requestClose()
    fun discard()
    fun keepEditing()
}

sealed interface ItemEditorStatus {
    data class InProgress(val editor: ItemEditorUiState) : ItemEditorStatus
    data object Finished : ItemEditorStatus
}

data class ItemEditorUiState(
    val displayName: String,
    private val initialDisplayName: String,
    val phase: ItemEditorPhase = ItemEditorPhase.Editing,
    private val registeredItemMatch: RegisteredItemMatch? = null,
) {
    val registeredItem: Item? get() = registeredItemMatch?.takeIf { it.displayName == displayName }?.item

    fun withDisplayNameChanged(displayName: String): ItemEditorUiState =
        if (phase == ItemEditorPhase.Saving) this else copy(displayName = displayName, phase = ItemEditorPhase.Editing)

    fun saveRequested(): ItemEditorUiState? =
        if (phase == ItemEditorPhase.Saving) null else copy(phase = ItemEditorPhase.Saving)

    fun displayNameRequired(): ItemEditorUiState = copy(phase = ItemEditorPhase.DisplayNameRequired)

    fun registeredItemFound(match: RegisteredItemMatch): ItemEditorUiState = copy(registeredItemMatch = match)

    fun alreadyRegistered(item: Item): ItemEditorUiState =
        copy(phase = ItemEditorPhase.Editing, registeredItemMatch = RegisteredItemMatch(displayName, item))

    fun saveFailed(): ItemEditorUiState = copy(phase = ItemEditorPhase.SaveFailed)

    fun closeRequested(): ItemEditorStatus = when {
        phase == ItemEditorPhase.Saving -> ItemEditorStatus.InProgress(this)
        displayName != initialDisplayName -> ItemEditorStatus.InProgress(copy(phase = ItemEditorPhase.ConfirmingDiscard))
        else -> ItemEditorStatus.Finished
    }

    fun discardCanceled(): ItemEditorUiState =
        if (phase == ItemEditorPhase.ConfirmingDiscard) copy(phase = ItemEditorPhase.Editing) else this

    companion object {
        fun startingWith(displayName: String) = ItemEditorUiState(displayName = displayName, initialDisplayName = displayName)
    }
}

data class RegisteredItemMatch(val displayName: String, val item: Item)

sealed interface ItemEditorPhase {
    data object Editing : ItemEditorPhase
    data object DisplayNameRequired : ItemEditorPhase
    data object Saving : ItemEditorPhase
    data object SaveFailed : ItemEditorPhase
    data object ConfirmingDiscard : ItemEditorPhase
}
