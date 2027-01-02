package com.example.recipedeck.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

class OpenSourceLibraryListViewModel(catalog: OpenSourceLibraryCatalog) : ViewModel() {
    val uiState: StateFlow<OpenSourceLibraryListUiState> = flow { emit(catalog.libraries().toUiState()) }
        .stateIn(viewModelScope, SharingStarted.Lazily, OpenSourceLibraryListUiState.Loading)
}

sealed interface OpenSourceLibraryListUiState {
    data object Loading : OpenSourceLibraryListUiState
    data class Shown(val libraries: ImmutableList<OpenSourceLibraryListItem>) : OpenSourceLibraryListUiState
}

data class OpenSourceLibraryListItem(val id: String, val name: String, val idWithVersion: String, val licenseNames: String)

private fun List<OpenSourceLibrary>.toUiState() = OpenSourceLibraryListUiState.Shown(
    sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, OpenSourceLibrary::name).thenBy(OpenSourceLibrary::id))
        .map { library ->
            OpenSourceLibraryListItem(
                id = library.id,
                name = library.name,
                idWithVersion = listOfNotNull(library.id, library.version).joinToString(" "),
                licenseNames = library.licenses.joinToString { it.name },
            )
        }
        .toImmutableList(),
)
