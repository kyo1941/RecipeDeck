package com.example.recipedeck.ui.recipe

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.ui.CenteredContent
import com.example.recipedeck.ui.LoadFailedContent
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.navigation.LocalNavigationBarOverlap
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.leftover_new_recipe
import com.example.recipedeck.ui.resources.leftover_resume
import com.example.recipedeck.ui.resources.recipe_list_draft
import com.example.recipedeck.ui.resources.recipe_list_ingredient_count
import com.example.recipedeck.ui.resources.recipe_list_load_failed
import com.example.recipedeck.ui.resources.recipe_list_no_recipes
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

private val SpaceForCreateButton = 88.dp

@Composable
fun RecipeListScreenHolder(
    viewModel: RecipeListViewModel,
    onRecipeClick: (RecipeId) -> Unit,
    onResumeLeftoverClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val hasLeftoverNewRecipe by viewModel.hasLeftoverNewRecipe.collectAsStateWithLifecycle()

    RecipeListScreen(
        uiState = uiState,
        hasLeftoverNewRecipe = hasLeftoverNewRecipe,
        onRecipeClick = onRecipeClick,
        onResumeLeftoverClick = onResumeLeftoverClick,
        onDiscardLeftoverClick = viewModel::discardLeftoverNewRecipe,
        onRetry = viewModel::retry,
        modifier = modifier,
    )
}

@Composable
fun RecipeListScreen(
    uiState: RecipeListUiState,
    hasLeftoverNewRecipe: Boolean,
    onRecipeClick: (RecipeId) -> Unit,
    onResumeLeftoverClick: () -> Unit,
    onDiscardLeftoverClick: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        if (hasLeftoverNewRecipe) {
            LeftoverEditBanner(
                message = stringResource(Res.string.leftover_new_recipe),
                useLabel = stringResource(Res.string.leftover_resume),
                onUse = onResumeLeftoverClick,
                onDiscard = onDiscardLeftoverClick,
            )
        }
        RecipeListContent(uiState, onRetry, onRecipeClick, Modifier.weight(1f))
    }
}

@Composable
private fun RecipeListContent(
    uiState: RecipeListUiState,
    onRetry: () -> Unit,
    onRecipeClick: (RecipeId) -> Unit,
    contentModifier: Modifier,
) {
    val navigationBarOverlap = LocalNavigationBarOverlap.current

    when (val state = uiState) {
        RecipeListUiState.Loading -> CenteredContent(contentModifier.padding(bottom = navigationBarOverlap)) { CircularProgressIndicator() }
        RecipeListUiState.NoRecipes -> CenteredContent(contentModifier.padding(bottom = navigationBarOverlap)) { Text(stringResource(Res.string.recipe_list_no_recipes)) }
        is RecipeListUiState.Shown -> RecipeListItems(state.items, onRecipeClick, contentModifier)
        RecipeListUiState.LoadFailed -> LoadFailedContent(stringResource(Res.string.recipe_list_load_failed), onRetry, contentModifier.padding(bottom = navigationBarOverlap))
    }
}

@Composable
private fun RecipeListItems(items: ImmutableList<RecipeListItem>, onRecipeClick: (RecipeId) -> Unit, modifier: Modifier) {
    val listState = rememberLazyListState()

    // LazyColumn は、先頭に行が増えると、それまで先頭だった行を画面に留めて増えた行を隠すため、先頭を見ているときは先頭に留め直す。
    // LaunchedEffect にすると、増えた行が隠れた後に動き、間に合わない。
    SideEffect {
        if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) listState.requestScrollToItem(0)
    }
    LazyColumn(modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = SpaceForCreateButton + LocalNavigationBarOverlap.current)) {
        items(items, key = { it.id.value }) { item ->
            RecipeListItemContent(item, onClick = { onRecipeClick(item.id) })
        }
    }
}

@Composable
private fun RecipeListItemContent(item: RecipeListItem, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(item.name, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (item.isDraft) DraftLabel()
                Text(
                    stringResource(Res.string.recipe_list_ingredient_count, item.ingredientCount),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        HorizontalDivider(Modifier.padding(start = 16.dp))
    }
}

@Composable
private fun DraftLabel() {
    Text(
        stringResource(Res.string.recipe_list_draft),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun RecipeListScreenShownPreview() {
    ScreenPreview {
        RecipeListScreenPreview(
            uiState = RecipeListUiState.Shown(
                persistentListOf(
                    RecipeListItem(RecipeId("recipe-1"), "生姜焼き", isDraft = false, ingredientCount = 5),
                    RecipeListItem(RecipeId("recipe-2"), "麻婆豆腐", isDraft = true, ingredientCount = 3),
                    RecipeListItem(RecipeId("recipe-3"), "鶏むね肉とたっぷり野菜の甘酢あんかけ（作り置き・お弁当用）", isDraft = false, ingredientCount = 12),
                    RecipeListItem(RecipeId("recipe-4"), "おばあちゃんに教わった、里芋とイカのほっくり煮物", isDraft = true, ingredientCount = 0),
                    RecipeListItem(RecipeId("recipe-5"), "カレー", isDraft = false, ingredientCount = 8),
                ),
            ),
        )
    }
}

@Preview
@Composable
private fun RecipeListScreenNoRecipesPreview() {
    ScreenPreview {
        RecipeListScreenPreview(RecipeListUiState.NoRecipes)
    }
}

@Preview
@Composable
private fun RecipeListScreenLeftoverNewRecipePreview() {
    ScreenPreview {
        RecipeListScreenPreview(RecipeListUiState.NoRecipes, hasLeftoverNewRecipe = true)
    }
}

@Preview
@Composable
private fun RecipeListScreenLoadFailedPreview() {
    ScreenPreview {
        RecipeListScreenPreview(RecipeListUiState.LoadFailed)
    }
}

@Composable
private fun RecipeListScreenPreview(uiState: RecipeListUiState, hasLeftoverNewRecipe: Boolean = false) {
    RecipeListScreen(
        uiState = uiState,
        hasLeftoverNewRecipe = hasLeftoverNewRecipe,
        onRecipeClick = {},
        onResumeLeftoverClick = {},
        onDiscardLeftoverClick = {},
        onRetry = {},
    )
}
