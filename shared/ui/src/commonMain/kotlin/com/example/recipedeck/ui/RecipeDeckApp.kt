package com.example.recipedeck.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.AndroidUiModes
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import com.example.recipedeck.ui.navigation.FullScreenModalProperties
import com.example.recipedeck.ui.navigation.FullScreenModalSystemBars
import com.example.recipedeck.ui.navigation.RecipeDeckNavigation
import com.example.recipedeck.ui.navigation.Route
import com.example.recipedeck.ui.navigation.TopLevelDestination
import com.example.recipedeck.ui.navigation.rememberRecipeDeckNavigation
import com.example.recipedeck.ui.navigation.withoutAnimationOnDestinationChange
import com.example.recipedeck.ui.recipe.CreateRecipeScreenHolder
import com.example.recipedeck.ui.recipe.EditRecipeScreenHolder
import com.example.recipedeck.ui.recipe.RecipeScreenHolder
import com.example.recipedeck.ui.settings.AppVersion
import com.example.recipedeck.ui.settings.AppearanceUiState
import com.example.recipedeck.ui.settings.AppearanceViewModel
import com.example.recipedeck.ui.settings.OpenSourceLibraryListScreenHolder
import com.example.recipedeck.ui.settings.OpenSourceLicenseScreenHolder
import com.example.recipedeck.ui.settings.SettingsScreenHolder
import com.example.recipedeck.ui.shopping.AddRecipeToShoppingSessionScreenHolder
import com.example.recipedeck.ui.shopping.AddRecipesInBulkScreenHolder
import com.example.recipedeck.ui.shopping.ShoppingListScreenHolder
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun RecipeDeckApp(viewModels: ScreenViewModels, appVersion: AppVersion) {
    val appearanceViewModel = viewModel { viewModels.appearanceViewModel }
    val appearance = when (val state = appearanceViewModel.uiState.collectAsStateWithLifecycle().value) {
        AppearanceUiState.Loading -> return
        is AppearanceUiState.Shown -> state.appearance
    }

    SystemAppearance(appearance)
    RecipeDeckTheme(isDark = appearance.isDark()) {
        val navigation = rememberRecipeDeckNavigation()
        Scaffold(bottomBar = { TopLevelNavigationBar(navigation.currentDestination, navigation::select) }) { innerPadding ->
            NavDisplay(
                entries = navigation.displayedEntries { route -> screenOf(route, viewModels, appearanceViewModel, appVersion, navigation) },
                sceneStrategies = listOf(DialogSceneStrategy(), SinglePaneSceneStrategy()),
                modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
                transitionSpec = withoutAnimationOnDestinationChange(defaultTransitionSpec()),
                popTransitionSpec = withoutAnimationOnDestinationChange(defaultPopTransitionSpec()),
                onBack = navigation::goBack,
            )
        }
    }
}

private fun screenOf(
    route: Route,
    viewModels: ScreenViewModels,
    appearanceViewModel: AppearanceViewModel,
    appVersion: AppVersion,
    navigation: RecipeDeckNavigation,
): NavEntry<Route> = when (route) {
    Route.RecipesAndItems -> NavEntry(route) {
        RecipesAndItemsScreenHolder(
            recipeListViewModel = viewModel { viewModels.recipeListViewModel },
            itemListViewModel = viewModel { viewModels.itemListViewModel },
            onRecipeClick = { recipeId -> navigation.open(Route.Recipe(recipeId.value)) },
            onItemClick = { itemId -> navigation.open(Route.RenameItem(itemId.value)) },
            onCreateItemClick = { navigation.open(Route.CreateItem) },
            onCreateRecipeClick = { navigation.open(Route.CreateRecipe()) },
            onResumeLeftoverClick = { navigation.open(Route.CreateRecipe(resumesLeftover = true)) },
            onSettingsClick = { navigation.open(Route.Settings) },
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
    is Route.CreateRecipe -> fullScreenModal(route) {
        CreateRecipeScreenHolder(
            viewModel = viewModel { viewModels.createRecipeViewModelFactory.create(route.resumesLeftover) },
            onClosed = navigation::goBack,
        )
    }
    is Route.EditRecipe -> fullScreenModal(route) {
        EditRecipeScreenHolder(
            viewModel = viewModel { viewModels.editRecipeViewModelFactory.create(RecipeId(route.recipeId)) },
            onClosed = navigation::goBack,
        )
    }
    Route.CreateItem -> fullScreenModal(route) {
        CreateItemScreenHolder(viewModel = viewModel { viewModels.createItemViewModel }, onClosed = navigation::goBack)
    }
    is Route.RenameItem -> fullScreenModal(route) {
        RenameItemScreenHolder(
            viewModel = viewModel { viewModels.renameItemViewModelFactory.create(ItemId(route.itemId)) },
            onClosed = navigation::goBack,
        )
    }
    is Route.AddRecipeToShoppingSession -> fullScreenModal(route) {
        AddRecipeToShoppingSessionScreenHolder(
            viewModel = viewModel { viewModels.addRecipeToShoppingSessionViewModelFactory.create(RecipeId(route.recipeId)) },
            onClosed = navigation::goBack,
        )
    }
    Route.AddRecipesInBulk -> fullScreenModal(route) {
        AddRecipesInBulkScreenHolder(viewModel = viewModel { viewModels.addRecipesInBulkViewModel }, onClosed = navigation::goBack)
    }
    Route.Settings -> NavEntry(route) {
        SettingsScreenHolder(
            appearanceViewModel = appearanceViewModel,
            appVersion = appVersion,
            onBack = navigation::goBack,
            onOpenSourceLicensesClick = { navigation.open(Route.OpenSourceLibraryList) },
        )
    }
    Route.OpenSourceLibraryList -> NavEntry(route) {
        OpenSourceLibraryListScreenHolder(
            viewModel = viewModel { viewModels.openSourceLibraryListViewModel },
            onBack = navigation::goBack,
            onLibraryClick = { libraryId -> navigation.open(Route.OpenSourceLicense(libraryId)) },
        )
    }
    is Route.OpenSourceLicense -> NavEntry(route) {
        OpenSourceLicenseScreenHolder(
            viewModel = viewModel { viewModels.openSourceLicenseViewModelFactory.create(route.libraryId) },
            onBack = navigation::goBack,
        )
    }
}

private fun fullScreenModal(route: Route, content: @Composable () -> Unit) =
    NavEntry(route, metadata = DialogSceneStrategy.dialog(FullScreenModalProperties)) {
        FullScreenModalSystemBars()
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) { content() }
    }

@Composable
private fun TopLevelNavigationBar(currentDestination: TopLevelDestination, onSelect: (TopLevelDestination) -> Unit) {
    Column {
        HorizontalDivider()
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            TopLevelDestination.entries.forEach { destination ->
                val selected = destination == currentDestination
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(destination) },
                    icon = {
                        Icon(
                            painter = painterResource(if (selected) destination.selectedIcon else destination.icon),
                            contentDescription = null,
                        )
                    },
                    label = { Text(stringResource(destination.label)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = Color.Transparent,
                    ),
                )
            }
        }
    }
}

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun TopLevelNavigationBarPreview() {
    ScreenPreview {
        Column {
            TopLevelDestination.entries.forEach { destination ->
                TopLevelNavigationBar(currentDestination = destination, onSelect = {})
            }
        }
    }
}
