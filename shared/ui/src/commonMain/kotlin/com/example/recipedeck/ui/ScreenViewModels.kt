package com.example.recipedeck.ui

import com.example.recipedeck.ui.item.CreateItemViewModel
import com.example.recipedeck.ui.item.ItemListViewModel
import com.example.recipedeck.ui.item.RenameItemViewModelFactory
import com.example.recipedeck.ui.recipe.CreateRecipeViewModelFactory
import com.example.recipedeck.ui.recipe.EditRecipeViewModelFactory
import com.example.recipedeck.ui.recipe.RecipeListViewModel
import com.example.recipedeck.ui.recipe.RecipeViewModelFactory
import com.example.recipedeck.ui.settings.AppearanceViewModel
import com.example.recipedeck.ui.settings.OpenSourceLibraryListViewModel
import com.example.recipedeck.ui.settings.OpenSourceLicenseViewModelFactory
import com.example.recipedeck.ui.shopping.AddRecipeToShoppingSessionViewModelFactory
import com.example.recipedeck.ui.shopping.AddRecipesInBulkViewModel
import com.example.recipedeck.ui.shopping.ShoppingListViewModel

interface ScreenViewModels {
    val recipeListViewModel: RecipeListViewModel
    val itemListViewModel: ItemListViewModel
    val createItemViewModel: CreateItemViewModel
    val renameItemViewModelFactory: RenameItemViewModelFactory
    val shoppingListViewModel: ShoppingListViewModel
    val recipeViewModelFactory: RecipeViewModelFactory
    val createRecipeViewModelFactory: CreateRecipeViewModelFactory
    val editRecipeViewModelFactory: EditRecipeViewModelFactory
    val addRecipeToShoppingSessionViewModelFactory: AddRecipeToShoppingSessionViewModelFactory
    val addRecipesInBulkViewModel: AddRecipesInBulkViewModel
    val appearanceViewModel: AppearanceViewModel
    val openSourceLibraryListViewModel: OpenSourceLibraryListViewModel
    val openSourceLicenseViewModelFactory: OpenSourceLicenseViewModelFactory
}
