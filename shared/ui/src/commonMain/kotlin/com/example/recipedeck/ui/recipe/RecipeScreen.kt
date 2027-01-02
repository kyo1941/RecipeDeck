package com.example.recipedeck.ui.recipe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.AndroidUiModes
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.ui.CenteredContent
import com.example.recipedeck.ui.ConfirmationDialog
import com.example.recipedeck.ui.ConfirmationMeaning
import com.example.recipedeck.ui.LoadFailedContent
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.ShownUiState
import com.example.recipedeck.ui.amount.amountText
import com.example.recipedeck.ui.navigation.LocalNavigationBarOverlap
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.added_to_shopping_list
import com.example.recipedeck.ui.resources.added_to_shopping_list_undo
import com.example.recipedeck.ui.resources.navigation_back
import com.example.recipedeck.ui.resources.recipe_add_to_shopping_list
import com.example.recipedeck.ui.resources.recipe_delete
import com.example.recipedeck.ui.resources.recipe_delete_cancel
import com.example.recipedeck.ui.resources.recipe_delete_confirm
import com.example.recipedeck.ui.resources.recipe_delete_failed
import com.example.recipedeck.ui.resources.recipe_delete_message
import com.example.recipedeck.ui.resources.recipe_delete_title
import com.example.recipedeck.ui.resources.recipe_draft
import com.example.recipedeck.ui.resources.recipe_edit
import com.example.recipedeck.ui.resources.recipe_ingredients
import com.example.recipedeck.ui.resources.recipe_load_failed
import com.example.recipedeck.ui.resources.recipe_memo
import com.example.recipedeck.ui.resources.recipe_no_ingredients
import com.example.recipedeck.ui.resources.recipe_no_longer_exists
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

@Composable
fun RecipeScreenHolder(
    viewModel: RecipeViewModel,
    onBack: () -> Unit,
    onEditClick: () -> Unit,
    onAddToShoppingListClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    DisposableEffect(viewModel) {
        onDispose {
            viewModel.discardUndoTarget()
            viewModel.discardDeletionFailure()
        }
    }
    LaunchedEffect(uiState) {
        if (uiState == RecipeUiState.Closed) onBack()
    }
    ShownUiState(uiState, closed = RecipeUiState.Closed) { shownUiState ->
        RecipeScreen(
            shownUiState,
            onBack = { if (uiState != RecipeUiState.Closed) onBack() },
            onEditClick = { if (uiState != RecipeUiState.Closed) onEditClick() },
            onAddToShoppingListClick = { if (uiState != RecipeUiState.Closed) onAddToShoppingListClick() },
            onRetry = viewModel::retry,
            onUndoAddition = viewModel::undoAddition,
            onUndoTargetDiscardIfStill = viewModel::discardUndoTargetIfStill,
            onDeletionRequest = viewModel::requestDeletion,
            onDeletionCancel = viewModel::cancelDeletion,
            onDeletionConfirm = viewModel::confirmDeletion,
            onDeletionFailureNoticeFinished = viewModel::discardDeletionFailure,
            modifier = modifier,
        )
    }
}

@Composable
fun RecipeScreen(
    uiState: RecipeUiState,
    onBack: () -> Unit,
    onEditClick: () -> Unit,
    onAddToShoppingListClick: () -> Unit,
    onRetry: () -> Unit,
    onUndoAddition: () -> Unit,
    onUndoTargetDiscardIfStill: (SessionRecipeId) -> Unit,
    onDeletionRequest: () -> Unit,
    onDeletionCancel: () -> Unit,
    onDeletionConfirm: () -> Unit,
    onDeletionFailureNoticeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        RecipeUiState.Closed -> Unit
        RecipeUiState.Loading -> RecipeFrame(onBack, modifier) { innerPadding ->
            CenteredContent(Modifier.padding(innerPadding)) { CircularProgressIndicator() }
        }
        RecipeUiState.NoLongerExists -> RecipeFrame(onBack, modifier) { innerPadding ->
            CenteredContent(Modifier.padding(innerPadding)) { Text(stringResource(Res.string.recipe_no_longer_exists)) }
        }
        RecipeUiState.LoadFailed -> RecipeFrame(onBack, modifier) { innerPadding ->
            LoadFailedContent(stringResource(Res.string.recipe_load_failed), onRetry, Modifier.padding(innerPadding))
        }
        is RecipeUiState.Shown -> ShownRecipe(
            uiState,
            onBack = onBack,
            onEditClick = onEditClick,
            onAddToShoppingListClick = onAddToShoppingListClick,
            onUndoAddition = onUndoAddition,
            onUndoTargetDiscardIfStill = onUndoTargetDiscardIfStill,
            onDeletionRequest = onDeletionRequest,
            onDeletionCancel = onDeletionCancel,
            onDeletionConfirm = onDeletionConfirm,
            onDeletionFailureNoticeFinished = onDeletionFailureNoticeFinished,
            modifier = modifier,
        )
    }
}

@Composable
private fun ShownRecipe(
    state: RecipeUiState.Shown,
    onBack: () -> Unit,
    onEditClick: () -> Unit,
    onAddToShoppingListClick: () -> Unit,
    onUndoAddition: () -> Unit,
    onUndoTargetDiscardIfStill: (SessionRecipeId) -> Unit,
    onDeletionRequest: () -> Unit,
    onDeletionCancel: () -> Unit,
    onDeletionConfirm: () -> Unit,
    onDeletionFailureNoticeFinished: () -> Unit,
    modifier: Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val undoTarget = state.undoTarget
    val isOperable = state.deletionStatus != RecipeDeletionStatus.DELETING
    val addedMessage = stringResource(Res.string.added_to_shopping_list)
    val undoLabel = stringResource(Res.string.added_to_shopping_list_undo)
    val deletionFailedMessage = stringResource(Res.string.recipe_delete_failed)
    val showsDeletionFailure = state.deletionStatus == RecipeDeletionStatus.FAILED
    LaunchedEffect(undoTarget) {
        if (undoTarget == null) return@LaunchedEffect
        when (snackbarHostState.showSnackbar(addedMessage, actionLabel = undoLabel, duration = SnackbarDuration.Short)) {
            SnackbarResult.ActionPerformed -> onUndoAddition()
            SnackbarResult.Dismissed -> onUndoTargetDiscardIfStill(undoTarget)
        }
    }
    LaunchedEffect(showsDeletionFailure) {
        if (!showsDeletionFailure) return@LaunchedEffect
        snackbarHostState.showSnackbar(deletionFailedMessage, duration = SnackbarDuration.Long)
        onDeletionFailureNoticeFinished()
    }
    RecipeFrame(
        onBack = onBack,
        modifier = modifier,
        topBarActions = {
            TextButton(onClick = onEditClick, enabled = isOperable) { Text(stringResource(Res.string.recipe_edit)) }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding -> RecipeContent(state, isOperable, onAddToShoppingListClick, onDeletionRequest, innerPadding) }

    if (state.deletionStatus == RecipeDeletionStatus.CONFIRMING) {
        RecipeDeletionConfirmationDialog(onCancel = onDeletionCancel, onConfirm = onDeletionConfirm)
    }
}

@Composable
private fun RecipeDeletionConfirmationDialog(onCancel: () -> Unit, onConfirm: () -> Unit) {
    ConfirmationDialog(
        title = stringResource(Res.string.recipe_delete_title),
        confirmLabel = stringResource(Res.string.recipe_delete_confirm),
        cancelLabel = stringResource(Res.string.recipe_delete_cancel),
        confirmMeaning = ConfirmationMeaning.NEGATIVE,
        onConfirm = onConfirm,
        onCancel = onCancel,
        message = stringResource(Res.string.recipe_delete_message),
    )
}

@Composable
private fun RecipeFrame(
    onBack: () -> Unit,
    modifier: Modifier,
    topBarActions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier,
        snackbarHost = snackbarHost,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { TextButton(onClick = onBack) { Text(stringResource(Res.string.navigation_back)) } },
                actions = topBarActions,
            )
        },
        bottomBar = bottomBar,
        contentWindowInsets = WindowInsets(bottom = LocalNavigationBarOverlap.current),
    ) { innerPadding -> content(innerPadding) }
}

@Composable
private fun AddToShoppingListButton(enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp).fillMaxWidth().heightIn(min = 48.dp),
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
    ) { Text(stringResource(Res.string.recipe_add_to_shopping_list)) }
}

@Composable
private fun RecipeContent(
    state: RecipeUiState.Shown,
    isOperable: Boolean,
    onAddToShoppingListClick: () -> Unit,
    onDeletionRequest: () -> Unit,
    innerPadding: PaddingValues,
) {
    LazyColumn(
        modifier = Modifier.padding(top = innerPadding.calculateTopPadding()).fillMaxSize(),
        contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding() + 24.dp),
    ) {
        item { RecipeHeading(state.name, state.isDraft) }
        if (!state.isDraft) item { AddToShoppingListButton(enabled = isOperable, onClick = onAddToShoppingListClick) }
        item { SectionTitle(stringResource(Res.string.recipe_ingredients)) }
        if (state.ingredients.isEmpty()) {
            item {
                Text(
                    stringResource(Res.string.recipe_no_ingredients),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
        items(state.ingredients) { ingredient -> RecipeIngredientContent(ingredient) }
        state.memo?.let { memo ->
            item { SectionTitle(stringResource(Res.string.recipe_memo)) }
            item {
                Text(
                    memo,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp),
                )
            }
        }
        item {
            TextButton(onClick = onDeletionRequest, modifier = Modifier.padding(start = 4.dp, top = 40.dp), enabled = isOperable) {
                Text(stringResource(Res.string.recipe_delete))
            }
        }
    }
}

@Composable
private fun RecipeHeading(name: String, isDraft: Boolean) {
    Column(
        modifier = Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
        if (isDraft) DraftLabel()
    }
}

@Composable
private fun DraftLabel() {
    Text(
        stringResource(Res.string.recipe_draft),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.semantics { heading() }.padding(start = 16.dp, top = 24.dp, end = 16.dp),
    )
}

@Composable
private fun RecipeIngredientContent(ingredient: RecipeIngredientItem) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(ingredient.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).alignByBaseline())
            ingredient.amount?.let { amount ->
                Text(amountText(amount), style = MaterialTheme.typography.titleMedium, modifier = Modifier.alignByBaseline())
            }
        }
        HorizontalDivider(Modifier.padding(start = 16.dp))
    }
}

private fun previewAmount(numerator: Long, denominator: Long, notation: QuantityNotation, unit: AmountUnit?) =
    Amount(checkNotNull(Quantity.of(numerator, denominator)) { "正の分数を渡している" }, notation, unit)

private val previewIngredients = persistentListOf(
    RecipeIngredientItem("豚こま肉", previewAmount(200, 1, QuantityNotation.DECIMAL, AmountUnit.GRAM)),
    RecipeIngredientItem("玉ねぎ", previewAmount(1, 2, QuantityNotation.FRACTION, AmountUnit.PIECE)),
    RecipeIngredientItem("生姜", null),
)

private const val PREVIEW_MEMO = "玉ねぎは薄切りにして、豚肉と一緒にたれに10分漬ける。\n強火で焼いて、玉ねぎがしんなりしたら火を止める。"

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun RecipeScreenShownPreview() {
    RecipeScreenShownPreview(RecipeUiState.Shown("生姜焼き", isDraft = false, previewIngredients, PREVIEW_MEMO))
}

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun RecipeScreenLongNamesPreview() {
    RecipeScreenShownPreview(
        RecipeUiState.Shown(
            name = "鶏むね肉とたっぷり野菜の甘酢あんかけ（作り置き・お弁当用）",
            isDraft = false,
            ingredients = persistentListOf(
                RecipeIngredientItem("鶏むね肉（皮なし・ひと口大のそぎ切り）", previewAmount(600, 1, QuantityNotation.DECIMAL, AmountUnit.GRAM)),
                RecipeIngredientItem("冷凍の揚げなす", previewAmount(1, 2, QuantityNotation.FRACTION, AmountUnit.KILOGRAM)),
                RecipeIngredientItem("仕上げに散らす小ねぎと白いりごまと糸唐辛子", null),
            ),
            memo = PREVIEW_MEMO,
        ),
    )
}

@Preview
@Preview(uiMode = AndroidUiModes.UI_MODE_NIGHT_YES)
@Composable
private fun RecipeScreenDraftPreview() {
    RecipeScreenShownPreview(RecipeUiState.Shown("生姜焼き", isDraft = true, previewIngredients, PREVIEW_MEMO))
}

@Preview
@Composable
private fun RecipeScreenNoIngredientsPreview() {
    RecipeScreenShownPreview(RecipeUiState.Shown("生姜焼き", isDraft = false, persistentListOf(), memo = null))
}

@Preview
@Composable
private fun RecipeScreenConfirmingDeletionPreview() {
    RecipeScreenShownPreview(
        RecipeUiState.Shown("生姜焼き", isDraft = false, previewIngredients, PREVIEW_MEMO, deletionStatus = RecipeDeletionStatus.CONFIRMING),
    )
}

@Preview
@Composable
private fun RecipeScreenDeletingPreview() {
    RecipeScreenShownPreview(
        RecipeUiState.Shown("生姜焼き", isDraft = false, previewIngredients, PREVIEW_MEMO, deletionStatus = RecipeDeletionStatus.DELETING),
    )
}

@Composable
private fun RecipeScreenShownPreview(state: RecipeUiState.Shown) {
    ScreenPreview {
        RecipeScreen(
            uiState = state,
            onBack = {},
            onEditClick = {},
            onAddToShoppingListClick = {},
            onRetry = {},
            onUndoAddition = {},
            onUndoTargetDiscardIfStill = {},
            onDeletionRequest = {},
            onDeletionCancel = {},
            onDeletionConfirm = {},
            onDeletionFailureNoticeFinished = {},
        )
    }
}

@Preview
@Composable
private fun RecipeScreenNoLongerExistsPreview() {
    ScreenPreview {
        RecipeScreen(RecipeUiState.NoLongerExists, onBack = {}, onEditClick = {}, onAddToShoppingListClick = {}, onRetry = {}, onUndoAddition = {}, onUndoTargetDiscardIfStill = {}, onDeletionRequest = {}, onDeletionCancel = {}, onDeletionConfirm = {}, onDeletionFailureNoticeFinished = {})
    }
}

@Preview
@Composable
private fun RecipeScreenLoadFailedPreview() {
    ScreenPreview {
        RecipeScreen(RecipeUiState.LoadFailed, onBack = {}, onEditClick = {}, onAddToShoppingListClick = {}, onRetry = {}, onUndoAddition = {}, onUndoTargetDiscardIfStill = {}, onDeletionRequest = {}, onDeletionCancel = {}, onDeletionConfirm = {}, onDeletionFailureNoticeFinished = {})
    }
}
