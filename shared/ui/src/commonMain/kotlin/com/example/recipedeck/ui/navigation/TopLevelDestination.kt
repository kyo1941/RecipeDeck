package com.example.recipedeck.ui.navigation

import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.chef_hat
import com.example.recipedeck.ui.resources.chef_hat_filled
import com.example.recipedeck.ui.resources.navigation_recipes
import com.example.recipedeck.ui.resources.navigation_shopping_list
import com.example.recipedeck.ui.resources.shopping_cart
import com.example.recipedeck.ui.resources.shopping_cart_filled
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource

@Serializable
enum class TopLevelDestination(
    val root: Route,
    val label: StringResource,
    val icon: DrawableResource,
    val selectedIcon: DrawableResource,
) {
    RECIPES(
        root = Route.RecipesAndItems,
        label = Res.string.navigation_recipes,
        icon = Res.drawable.chef_hat,
        selectedIcon = Res.drawable.chef_hat_filled,
    ),
    SHOPPING_LIST(
        root = Route.ShoppingList,
        label = Res.string.navigation_shopping_list,
        icon = Res.drawable.shopping_cart,
        selectedIcon = Res.drawable.shopping_cart_filled,
    ),
    ;

    companion object {
        val START = RECIPES
    }
}
