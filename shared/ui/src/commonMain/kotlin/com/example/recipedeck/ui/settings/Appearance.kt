package com.example.recipedeck.ui.settings

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Appearance {
    @SerialName("follow-device")
    FOLLOW_DEVICE,

    @SerialName("light")
    LIGHT,

    @SerialName("dark")
    DARK,
}

interface AppearanceStore {
    val appearance: Flow<Appearance>

    suspend fun save(appearance: Appearance): Boolean
}
