package com.example.recipedeck.ui.shopping

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.tooling.preview.AndroidUiModes
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.iconSizeFollowingText
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.recipe_cart_review
import com.example.recipedeck.ui.resources.shopping_basket
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun RecipeCartButton(recipeCount: Int, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clickable(
                interactionSource = null,
                indication = ripple(bounded = false),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(12.dp),
    ) { CountedBasket(recipeCount, enabled) }
}

@Composable
private fun CountedBasket(recipeCount: Int, enabled: Boolean) {
    val textButtonColors = ButtonDefaults.textButtonColors()
    val density = LocalDensity.current.density
    val scale = iconSizeFollowingText(BASKET_SIZE) / BASKET_SIZE

    // BadgedBox は数字の位置を固定の dp で決めるので、かごだけを大きくすると数字がかごからずれる。
    // かごと数字を、同じ割合でまとめて大きくする。
    CompositionLocalProvider(LocalDensity provides Density(density * scale, fontScale = 1f)) {
        BadgedBox(badge = { if (recipeCount > 0) RecipeCount(recipeCount) }) {
            Icon(
                painterResource(Res.drawable.shopping_basket),
                contentDescription = stringResource(Res.string.recipe_cart_review, recipeCount),
                modifier = Modifier.size(BASKET_SIZE),
                tint = if (enabled) textButtonColors.contentColor else textButtonColors.disabledContentColor,
            )
        }
    }
}

@Composable
private fun RecipeCount(recipeCount: Int) {
    Badge(
        modifier = Modifier.clearAndSetSemantics {},
        containerColor = MaterialTheme.colorScheme.error,
        contentColor = MaterialTheme.colorScheme.onError,
    ) { Text("$recipeCount") }
}

private val BASKET_SIZE = 24.dp

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun RecipeCartButtonPreview() {
    ScreenPreview {
        Row { listOf(0, 1, 12).forEach { RecipeCartButton(recipeCount = it, enabled = it > 0, onClick = {}) } }
    }
}
