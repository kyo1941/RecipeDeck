package com.example.recipedeck.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

class OpenSourceLicenseViewModel(libraryId: String, catalog: OpenSourceLibraryCatalog) : ViewModel() {
    val uiState: StateFlow<OpenSourceLicenseUiState> = flow { emit(catalog.libraries().find { it.id == libraryId }.toUiState()) }
        .stateIn(viewModelScope, SharingStarted.Lazily, OpenSourceLicenseUiState.Loading)
}

fun interface OpenSourceLicenseViewModelFactory {
    fun create(libraryId: String): OpenSourceLicenseViewModel
}

sealed interface OpenSourceLicenseUiState {
    data object Loading : OpenSourceLicenseUiState
    data class Shown(val libraryName: String, val licenses: ImmutableList<OpenSourceLicense>) : OpenSourceLicenseUiState
    data object LibraryNotUsed : OpenSourceLicenseUiState
}

private fun OpenSourceLibrary?.toUiState(): OpenSourceLicenseUiState =
    if (this == null) OpenSourceLicenseUiState.LibraryNotUsed else OpenSourceLicenseUiState.Shown(name, licenses)
