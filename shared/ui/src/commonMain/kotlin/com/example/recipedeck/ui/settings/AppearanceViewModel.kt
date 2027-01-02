package com.example.recipedeck.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppearanceViewModel(private val store: AppearanceStore) : ViewModel() {
    val uiState: StateFlow<AppearanceUiState> = store.appearance
        .map { AppearanceUiState.Shown(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppearanceUiState.Loading)

    private val _showsSaveFailure = MutableStateFlow(false)
    val showsSaveFailure: StateFlow<Boolean> = _showsSaveFailure.asStateFlow()

    fun select(appearance: Appearance) {
        discardSaveFailure()
        viewModelScope.launch {
            if (!store.save(appearance)) _showsSaveFailure.value = true
        }
    }

    fun discardSaveFailure() {
        _showsSaveFailure.value = false
    }
}

sealed interface AppearanceUiState {
    data object Loading : AppearanceUiState
    data class Shown(val appearance: Appearance) : AppearanceUiState
}
