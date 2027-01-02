package com.example.recipedeck.app

import android.content.Context
import com.example.recipedeck.data.recipeDeckDatabaseBuilder
import com.example.recipedeck.ui.settings.AppVersion
import dev.zacsweers.metro.createGraphFactory

fun createAppGraph(context: Context): AppGraph = createGraphFactory<AppGraph.Factory>().create(
    databaseBuilder = recipeDeckDatabaseBuilder(context),
    leftoverRecipeEditStore = DataStoreLeftoverRecipeEditStore(context.filesDir.resolve(LEFTOVER_RECIPE_EDITS_FILE_NAME).absolutePath),
    appearanceStore = DataStoreAppearanceStore(context.filesDir.resolve(APPEARANCE_FILE_NAME).absolutePath),
    openSourceLibraryCatalog = BundledOpenSourceLibraryCatalog(BundledOpenSourceLibraryCatalog.ANDROID),
    appVersion = AppVersion(context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()),
)
