package com.example.recipedeck.ui.navigation

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.skia.Image
import platform.Foundation.NSData
import platform.Foundation.create
import platform.UIKit.UIColor
import platform.UIKit.UIImage
import platform.UIKit.UIImageRenderingMode
import platform.UIKit.UITabBar
import platform.UIKit.UITabBarDelegateProtocol
import platform.UIKit.UITabBarItem
import platform.darwin.NSObject

internal actual val isContentShownBehindNavigationBar = true

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal actual fun TopLevelNavigationBar(currentDestination: TopLevelDestination, onSelect: (TopLevelDestination) -> Unit) {
    val currentOnSelect = rememberUpdatedState(onSelect)
    val selectionDelegate = remember { TabSelectionDelegate { destination -> currentOnSelect.value(destination) } }
    val tabs = TopLevelDestination.entries.map { destination -> tabOf(destination) }
    val tint = MaterialTheme.colorScheme.primary.toUIColor()

    UIKitView(
        factory = {
            UITabBar().apply {
                setItems(tabs, animated = false)
                delegate = selectionDelegate
            }
        },
        modifier = Modifier.fillMaxWidth(),
        update = { tabBar ->
            tabBar.tintColor = tint
            tabBar.selectedItem = tabs[currentDestination.ordinal]
        },
        properties = UIKitInteropProperties(
            interactionMode = UIKitInteropInteractionMode.NonCooperative,
            isNativeAccessibilityEnabled = true,
            placedAsOverlay = true,
        ),
    )
}

// UITabBar は delegate を弱く参照するので、画面の側で持ち続ける。
private class TabSelectionDelegate(private val onSelect: (TopLevelDestination) -> Unit) :
    NSObject(),
    UITabBarDelegateProtocol {
    override fun tabBar(tabBar: UITabBar, didSelectItem: UITabBarItem) {
        onSelect(TopLevelDestination.entries[didSelectItem.tag.toInt()])
    }
}

@Composable
private fun tabOf(destination: TopLevelDestination): UITabBarItem {
    val label = stringResource(destination.label)
    val icon = painterResource(destination.icon)
    val selectedIcon = painterResource(destination.selectedIcon)
    val density = LocalDensity.current

    return remember(destination, label, icon, selectedIcon, density.density) {
        UITabBarItem(title = label, image = icon.toTemplateImage(density), selectedImage = selectedIcon.toTemplateImage(density)).apply {
            tag = destination.ordinal.toLong()
        }
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun Painter.toTemplateImage(density: Density): UIImage {
    val size: Size = intrinsicSize
    val bitmap = ImageBitmap(size.width.toInt(), size.height.toInt())
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), size) { draw(size) }
    val png = requireNotNull(Image.makeFromBitmap(bitmap.asSkiaBitmap()).encodeToData()).bytes
    val data = png.usePinned { pinned -> NSData.create(bytes = pinned.addressOf(0), length = png.size.toULong()) }
    return UIImage(data = data, scale = density.density.toDouble()).imageWithRenderingMode(UIImageRenderingMode.UIImageRenderingModeAlwaysTemplate)
}

private fun Color.toUIColor() =
    UIColor(red = red.toDouble(), green = green.toDouble(), blue = blue.toDouble(), alpha = alpha.toDouble())
