package com.example.recipedeck.ui.settings

import kotlinx.coroutines.flow.MutableStateFlow

class FakeAppearanceStore(initial: Appearance = Appearance.FOLLOW_DEVICE) : AppearanceStore {
    override val appearance = MutableStateFlow(initial)
    var failsWrites = false

    override suspend fun save(appearance: Appearance): Boolean {
        if (failsWrites) return false
        this.appearance.value = appearance
        return true
    }
}
