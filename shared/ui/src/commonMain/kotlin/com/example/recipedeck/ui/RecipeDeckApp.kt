package com.example.recipedeck.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.scene.DialogSceneStrategy
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.ui.NavDisplay
import androidx.navigation3.ui.defaultPopTransitionSpec
import androidx.navigation3.ui.defaultTransitionSpec
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.ui.item.CreateItemScreenHolder
import com.example.recipedeck.ui.item.RenameItemScreenHolder
import com.example.recipedeck.ui.navigation.RecipeDeckNavigation
import com.example.recipedeck.ui.navigation.Route
import com.example.recipedeck.ui.navigation.TopLevelDestination
import com.example.recipedeck.ui.navigation.rememberRecipeDeckNavigation
import com.example.recipedeck.ui.navigation.withoutAnimationOnDestinationChange
import com.example.recipedeck.ui.recipe.CreateRecipeScreenHolder
import com.example.recipedeck.ui.recipe.EditRecipeScreenHolder
import com.example.recipedeck.ui.recipe.RecipeScreenHolder
import com.example.recipedeck.ui.shopping.AddRecipeToShoppingSessionScreenHolder
import com.example.recipedeck.ui.shopping.AddRecipesInBulkScreenHolder
import com.example.recipedeck.ui.shopping.ShoppingListScreenHolder
import org.jetbrains.compose.resources.stringResource

@Composable
fun RecipeDeckApp(viewModels: ScreenViewModels) {
    RecipeDeckTheme {
        val navigation = rememberRecipeDeckNavigation()
        Scaffold(bottomBar = { TopLevelNavigationBar(navigation) }) { innerPadding ->
            NavDisplay(
                entries = navigation.displayedEntries { route -> screenOf(route, viewModels, navigation) },
                sceneStrategies = listOf(DialogSceneStrategy(), SinglePaneSceneStrategy()),
                modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
                transitionSpec = withoutAnimationOnDestinationChange(defaultTransitionSpec()),
                popTransitionSpec = withoutAnimationOnDestinationChange(defaultPopTransitionSpec()),
                onBack = navigation::goBack,
            )
        }
    }
}

private fun screenOf(route: Route, viewModels: ScreenViewModels, navigation: RecipeDeckNavigation): NavEntry<Route> = when (route) {
    Route.RecipesAndItems -> NavEntry(route) {
        RecipesAndItemsScreenHolder(
            recipeListViewModel = viewModel { viewModels.recipeListViewModel },
            itemListViewModel = viewModel { viewModels.itemListViewModel },
            onRecipeClick = { recipeId -> navigation.open(Route.Recipe(recipeId.value)) },
            onItemClick = { itemId -> navigation.open(Route.RenameItem(itemId.value)) },
            onCreateItemClick = { navigation.open(Route.CreateItem) },
            onCreateRecipeClick = { navigation.open(Route.CreateRecipe()) },
            onResumeLeftoverClick = { navigation.open(Route.CreateRecipe(resumesLeftover = true)) },
        )
    }
    Route.ShoppingList -> NavEntry(route) {
        ShoppingListScreenHolder(
            viewModel = viewModel { viewModels.shoppingListViewModel },
            onAddRecipeClick = { navigation.open(Route.AddRecipesInBulk) },
        )
    }
    is Route.Recipe -> NavEntry(route) {
        RecipeScreenHolder(
            viewModel = viewModel { viewModels.recipeViewModelFactory.create(RecipeId(route.recipeId)) },
            onBack = navigation::goBack,
            onEditClick = { navigation.open(Route.EditRecipe(route.recipeId)) },
            onAddToShoppingListClick = { navigation.open(Route.AddRecipeToShoppingSession(route.recipeId)) },
        )
    }
    is Route.CreateRecipe -> NavEntry(route, metadata = DialogSceneStrategy.dialog(FullScreenModalProperties)) {
        CreateRecipeScreenHolder(
            viewModel = viewModel { viewModels.createRecipeViewModelFactory.create(route.resumesLeftover) },
            onClosed = navigation::goBack,
        )
    }
    is Route.EditRecipe -> NavEntry(route, metadata = DialogSceneStrategy.dialog(FullScreenModalProperties)) {
        EditRecipeScreenHolder(
            viewModel = viewModel { viewModels.editRecipeViewModelFactory.create(RecipeId(route.recipeId)) },
            onClosed = navigation::goBack,
        )
    }
    Route.CreateItem -> NavEntry(route, metadata = DialogSceneStrategy.dialog(FullScreenModalProperties)) {
        CreateItemScreenHolder(viewModel = viewModel { viewModels.createItemViewModel }, onClosed = navigation::goBack)
    }
    is Route.RenameItem -> NavEntry(route, metadata = DialogSceneStrategy.dialog(FullScreenModalProperties)) {
        RenameItemScreenHolder(
            viewModel = viewModel { viewModels.renameItemViewModelFactory.create(ItemId(route.itemId)) },
            onClosed = navigation::goBack,
        )
    }
    is Route.AddRecipeToShoppingSession -> NavEntry(route, metadata = DialogSceneStrategy.dialog(FullScreenModalProperties)) {
        AddRecipeToShoppingSessionScreenHolder(
            viewModel = viewModel { viewModels.addRecipeToShoppingSessionViewModelFactory.create(RecipeId(route.recipeId)) },
            onClosed = navigation::goBack,
        )
    }
    Route.AddRecipesInBulk -> NavEntry(route, metadata = DialogSceneStrategy.dialog(FullScreenModalProperties)) {
        AddRecipesInBulkScreenHolder(viewModel = viewModel { viewModels.addRecipesInBulkViewModel }, onClosed = navigation::goBack)
    }
}

private val FullScreenModalProperties = DialogProperties(
    dismissOnBackPress = false,
    dismissOnClickOutside = false,
    usePlatformDefaultWidth = false,
)

@Composable
private fun TopLevelNavigationBar(navigation: RecipeDeckNavigation) {
    Column {
        HorizontalDivider()
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            TopLevelDestination.entries.forEach { destination ->
                NavigationBarItem(
                    selected = navigation.currentDestination == destination,
                    onClick = { navigation.select(destination) },
                    icon = {},
                    label = { Text(stringResource(destination.label)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = Color.Transparent,
                    ),
                )
            }
        }
    }
}
