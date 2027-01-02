package com.example.recipedeck.ui.settings

import kotlinx.collections.immutable.ImmutableList

data class OpenSourceLibrary(
    val id: String,
    val name: String,
    val version: String?,
    val licenses: ImmutableList<OpenSourceLicense>,
)

data class OpenSourceLicense(val name: String, val text: String)

fun interface OpenSourceLibraryCatalog {
    suspend fun libraries(): List<OpenSourceLibrary>
}
