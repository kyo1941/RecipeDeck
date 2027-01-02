package com.example.recipedeck.app

import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.window.ComposeUIViewController
import com.example.recipedeck.data.recipeDeckDatabaseBuilder
import com.example.recipedeck.ui.settings.AppVersion
import dev.zacsweers.metro.createGraphFactory
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

private val appGraph: AppGraph by lazy {
    createGraphFactory<AppGraph.Factory>().create(
        databaseBuilder = recipeDeckDatabaseBuilder(),
        leftoverRecipeEditStore = DataStoreLeftoverRecipeEditStore("${applicationSupportPath()}/$LEFTOVER_RECIPE_EDITS_FILE_NAME"),
        appearanceStore = DataStoreAppearanceStore("${applicationSupportPath()}/$APPEARANCE_FILE_NAME"),
        openSourceLibraryCatalog = BundledOpenSourceLibraryCatalog(BundledOpenSourceLibraryCatalog.IOS),
        appVersion = AppVersion(NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: ""),
    )
}

@OptIn(ExperimentalForeignApi::class)
private fun applicationSupportPath(): String {
    val directory = NSFileManager.defaultManager.URLForDirectory(
        directory = NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    return requireNotNull(directory?.path) { "Application Support のフォルダを開けない" }
}

@Suppress("ktlint:standard:function-naming")
fun MainViewController() = ComposeUIViewController(
    // 既定の FocusableAboveKeyboard は、キーボードに隠れる長い入力欄を見せるために画面ごと上へずらし、上部のバーが画面の外に出る。
    configure = { onFocusBehavior = OnFocusBehavior.DoNothing },
) { App(appGraph) }
