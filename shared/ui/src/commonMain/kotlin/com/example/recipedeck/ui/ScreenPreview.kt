package com.example.recipedeck.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner

/**
 * 戻る操作を受ける画面も描けるように、戻る操作の受け口を自分で持つ。
 * アプリでは画面の土台（Android ではアクティビティ）が受け口を渡すが、Preview を画像にする描画では渡されず、描く途中で止まるため。
 * `androidx.compose.ui:ui-tooling` 1.13.0（Compose Multiplatform 1.13.0 が使う版）からは Preview を描くツールが受け口を渡すので、Compose Multiplatform を上げたら要らなくなる。
 */
@Composable
internal fun ScreenPreview(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides rememberNavigationEventDispatcherOwner(parent = null)) {
        MaterialTheme {
            Surface(content = content)
        }
    }
}
