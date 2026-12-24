package com.example.recipedeck.ui.recipe

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class RecipeDeletionNotice {
    private val _isPending = MutableStateFlow(false)
    val isPending: StateFlow<Boolean> = _isPending.asStateFlow()

    fun post() {
        _isPending.value = true
    }

    fun finish() {
        _isPending.value = false
    }
}
