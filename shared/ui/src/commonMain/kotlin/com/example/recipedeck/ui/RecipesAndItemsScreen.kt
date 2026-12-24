package com.example.recipedeck.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.savedstate.compose.serialization.serializers.MutableStateSerializer
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.ui.item.ItemListScreenHolder
import com.example.recipedeck.ui.item.ItemListViewModel
import com.example.recipedeck.ui.recipe.RecipeListScreenHolder
import com.example.recipedeck.ui.recipe.RecipeListViewModel
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.recipe_deleted
import com.example.recipedeck.ui.resources.recipes_and_items_create
import com.example.recipedeck.ui.resources.recipes_and_items_create_item
import com.example.recipedeck.ui.resources.recipes_and_items_create_recipe
import com.example.recipedeck.ui.resources.recipes_and_items_create_sign
import com.example.recipedeck.ui.resources.recipes_and_items_items
import com.example.recipedeck.ui.resources.recipes_and_items_recipes
import kotlinx.serialization.Serializable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Serializable
enum class RecipesAndItemsTab(val label: StringResource) {
    RECIPES(Res.string.recipes_and_items_recipes),
    ITEMS(Res.string.recipes_and_items_items),
}

@Composable
fun RecipesAndItemsScreenHolder(
    recipeListViewModel: RecipeListViewModel,
    itemListViewModel: ItemListViewModel,
    onRecipeClick: (RecipeId) -> Unit,
    onItemClick: (ItemId) -> Unit,
    onCreateRecipeClick: () -> Unit,
    onCreateItemClick: () -> Unit,
    onResumeLeftoverClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedTab: MutableState<RecipesAndItemsTab> =
        rememberSerializable(serializer = MutableStateSerializer(RecipesAndItemsTab.serializer())) { mutableStateOf(RecipesAndItemsTab.RECIPES) }
    val tabStates = rememberSaveableStateHolder()
    val showsRecipeDeletion by recipeListViewModel.showsRecipeDeletion.collectAsStateWithLifecycle()

    DisposableEffect(recipeListViewModel) {
        onDispose { recipeListViewModel.finishRecipeDeletionNotice() }
    }

    RecipesAndItemsScreen(
        selectedTab = selectedTab.value,
        showsRecipeDeletion = showsRecipeDeletion,
        onRecipeDeletionNoticeFinished = recipeListViewModel::finishRecipeDeletionNotice,
        onTabSelect = { selectedTab.value = it },
        onCreateRecipeClick = onCreateRecipeClick,
        onCreateItemClick = onCreateItemClick,
        modifier = modifier,
    ) { tab, contentModifier ->
        tabStates.SaveableStateProvider(tab.name) {
            when (tab) {
                RecipesAndItemsTab.RECIPES -> RecipeListScreenHolder(recipeListViewModel, onRecipeClick, onResumeLeftoverClick, contentModifier)
                RecipesAndItemsTab.ITEMS -> ItemListScreenHolder(itemListViewModel, onItemClick, contentModifier)
            }
        }
    }
}

@Composable
fun RecipesAndItemsScreen(
    selectedTab: RecipesAndItemsTab,
    showsRecipeDeletion: Boolean,
    onRecipeDeletionNoticeFinished: () -> Unit,
    onTabSelect: (RecipesAndItemsTab) -> Unit,
    onCreateRecipeClick: () -> Unit,
    onCreateItemClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (RecipesAndItemsTab, Modifier) -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val recipeDeletedMessage = stringResource(Res.string.recipe_deleted)

    LaunchedEffect(showsRecipeDeletion) {
        if (!showsRecipeDeletion) return@LaunchedEffect
        snackbarHostState.showSnackbar(recipeDeletedMessage, duration = SnackbarDuration.Short)
        onRecipeDeletionNoticeFinished()
    }
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            PrimaryTabRow(selectedTabIndex = selectedTab.ordinal) {
                RecipesAndItemsTab.entries.forEach { tab ->
                    Tab(selected = tab == selectedTab, onClick = { onTabSelect(tab) }, text = { Text(stringResource(tab.label)) })
                }
            }
        },
        floatingActionButton = { CreateButton(onCreateRecipeClick, onCreateItemClick) },
    ) { innerPadding -> content(selectedTab, Modifier.padding(innerPadding)) }
}

@Composable
private fun CreateButton(onCreateRecipeClick: () -> Unit, onCreateItemClick: () -> Unit) {
    var isChoosing by remember { mutableStateOf(false) }
    val description = stringResource(Res.string.recipes_and_items_create)

    Box {
        FloatingActionButton(onClick = { isChoosing = true }, modifier = Modifier.semantics { contentDescription = description }) {
            Text(
                stringResource(Res.string.recipes_and_items_create_sign),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        DropdownMenu(expanded = isChoosing, onDismissRequest = { isChoosing = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.recipes_and_items_create_recipe)) },
                onClick = {
                    isChoosing = false
                    onCreateRecipeClick()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.recipes_and_items_create_item)) },
                onClick = {
                    isChoosing = false
                    onCreateItemClick()
                },
            )
        }
    }
}

@Preview
@Composable
private fun RecipesAndItemsScreenPreview() {
    ScreenPreview {
        RecipesAndItemsScreen(
            selectedTab = RecipesAndItemsTab.ITEMS,
            showsRecipeDeletion = false,
            onRecipeDeletionNoticeFinished = {},
            onTabSelect = {},
            onCreateRecipeClick = {},
            onCreateItemClick = {},
        ) { _, _ -> }
    }
}
