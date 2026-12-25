package com.example.recipedeck.ui.shopping

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.shopping.SessionItemId
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.domain.shopping.ShoppingListItemSource
import com.example.recipedeck.domain.shopping.ShoppingListItemSourceId
import com.example.recipedeck.ui.CenteredContent
import com.example.recipedeck.ui.LoadFailedContent
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.amount.amountText
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.added_to_shopping_list
import com.example.recipedeck.ui.resources.added_to_shopping_list_undo
import com.example.recipedeck.ui.resources.navigation_shopping_list
import com.example.recipedeck.ui.resources.shopping_list_add_recipe
import com.example.recipedeck.ui.resources.shopping_list_amount_separator
import com.example.recipedeck.ui.resources.shopping_list_finish
import com.example.recipedeck.ui.resources.shopping_list_finish_cancel
import com.example.recipedeck.ui.resources.shopping_list_finish_confirm
import com.example.recipedeck.ui.resources.shopping_list_finish_failed
import com.example.recipedeck.ui.resources.shopping_list_finish_message
import com.example.recipedeck.ui.resources.shopping_list_finish_title
import com.example.recipedeck.ui.resources.shopping_list_finish_unpurchased_items
import com.example.recipedeck.ui.resources.shopping_list_load_failed
import com.example.recipedeck.ui.resources.shopping_list_manual_addition
import com.example.recipedeck.ui.resources.shopping_list_no_active_session
import com.example.recipedeck.ui.resources.shopping_list_no_items
import com.example.recipedeck.ui.resources.shopping_list_purchase_save_failed
import com.example.recipedeck.ui.resources.shopping_list_remove_item
import com.example.recipedeck.ui.resources.shopping_list_remove_item_confirm
import com.example.recipedeck.ui.resources.shopping_list_remove_item_failed
import com.example.recipedeck.ui.resources.shopping_list_removed_item
import com.example.recipedeck.ui.resources.shopping_list_removed_part_of_item
import com.example.recipedeck.ui.resources.shopping_list_unspecified_amount
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

@Composable
fun ShoppingListScreenHolder(viewModel: ShoppingListViewModel, onAddRecipeClick: () -> Unit, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val showsPurchaseSaveFailure by viewModel.showsPurchaseSaveFailure.collectAsStateWithLifecycle()
    val showsFinishFailure by viewModel.showsFinishFailure.collectAsStateWithLifecycle()
    val showsRemovalFailure by viewModel.showsRemovalFailure.collectAsStateWithLifecycle()
    val undoTarget by viewModel.undoTarget.collectAsStateWithLifecycle()
    DisposableEffect(viewModel) {
        onDispose {
            viewModel.interruptPurchaseSaveFailureNotice()
            viewModel.discardUndoTarget()
            viewModel.discardFinishFailure()
            viewModel.discardRemovalFailure()
        }
    }

    ShoppingListScreen(
        uiState = uiState,
        showsPurchaseSaveFailure = showsPurchaseSaveFailure,
        showsFinishFailure = showsFinishFailure,
        showsRemovalFailure = showsRemovalFailure,
        undoTarget = undoTarget,
        onRetry = viewModel::retry,
        onAddRecipeClick = onAddRecipeClick,
        onPurchasedToggle = viewModel::togglePurchased,
        onPurchaseSaveFailureNoticeFinished = viewModel::finishPurchaseSaveFailureNotice,
        onUndo = viewModel::undo,
        onUndoTargetDiscardIfStill = viewModel::discardUndoTargetIfStill,
        onFinishRequest = viewModel::requestFinish,
        onFinishCancel = viewModel::cancelFinish,
        onFinishConfirm = viewModel::confirmFinish,
        onRemovalRequest = viewModel::requestRemoval,
        onRemovalChoiceToggle = viewModel::toggleRemovalChoice,
        onRemovalCancel = viewModel::cancelRemoval,
        onRemovalConfirm = viewModel::confirmRemoval,
        onFinishFailureNoticeFinished = viewModel::discardFinishFailure,
        onRemovalFailureNoticeFinished = viewModel::discardRemovalFailure,
        modifier = modifier,
    )
}

@Composable
fun ShoppingListScreen(
    uiState: ShoppingListUiState,
    showsPurchaseSaveFailure: Boolean,
    showsFinishFailure: Boolean,
    showsRemovalFailure: Boolean,
    undoTarget: ShoppingListUndoTarget?,
    onRetry: () -> Unit,
    onAddRecipeClick: () -> Unit,
    onPurchasedToggle: (SessionItemId) -> Unit,
    onPurchaseSaveFailureNoticeFinished: () -> Unit,
    onUndo: () -> Unit,
    onUndoTargetDiscardIfStill: (ShoppingListUndoTarget) -> Unit,
    onFinishRequest: () -> Unit,
    onFinishCancel: () -> Unit,
    onFinishConfirm: () -> Unit,
    onRemovalRequest: (SessionItemId) -> Unit,
    onRemovalChoiceToggle: (RecipeId) -> Unit,
    onRemovalCancel: () -> Unit,
    onRemovalConfirm: () -> Unit,
    onFinishFailureNoticeFinished: () -> Unit,
    onRemovalFailureNoticeFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val purchaseSaveFailedMessage = stringResource(Res.string.shopping_list_purchase_save_failed)
    LaunchedEffect(showsPurchaseSaveFailure) {
        if (!showsPurchaseSaveFailure) return@LaunchedEffect
        snackbarHostState.showSnackbar(purchaseSaveFailedMessage, duration = SnackbarDuration.Long)
        onPurchaseSaveFailureNoticeFinished()
    }
    val undoMessage = when (undoTarget) {
        null -> ""
        is ShoppingListUndoTarget.RecipeAddition -> stringResource(Res.string.added_to_shopping_list)
        is ShoppingListUndoTarget.ItemRemoval -> stringResource(
            if (undoTarget.isWholeItem) Res.string.shopping_list_removed_item else Res.string.shopping_list_removed_part_of_item,
            undoTarget.displayName,
        )
    }
    val undoLabel = stringResource(Res.string.added_to_shopping_list_undo)
    LaunchedEffect(undoTarget) {
        if (undoTarget == null) return@LaunchedEffect
        when (snackbarHostState.showSnackbar(undoMessage, actionLabel = undoLabel, duration = SnackbarDuration.Short)) {
            SnackbarResult.ActionPerformed -> onUndo()
            SnackbarResult.Dismissed -> onUndoTargetDiscardIfStill(undoTarget)
        }
    }
    val finishFailedMessage = stringResource(Res.string.shopping_list_finish_failed)
    LaunchedEffect(showsFinishFailure) {
        if (!showsFinishFailure) return@LaunchedEffect
        snackbarHostState.showSnackbar(finishFailedMessage, duration = SnackbarDuration.Long)
        onFinishFailureNoticeFinished()
    }
    val removalFailedMessage = stringResource(Res.string.shopping_list_remove_item_failed)
    LaunchedEffect(showsRemovalFailure) {
        if (!showsRemovalFailure) return@LaunchedEffect
        snackbarHostState.showSnackbar(removalFailedMessage, duration = SnackbarDuration.Long)
        onRemovalFailureNoticeFinished()
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.navigation_shopping_list)) },
                actions = { TextButton(onClick = onAddRecipeClick) { Text(stringResource(Res.string.shopping_list_add_recipe)) } },
            )
        },
        bottomBar = {
            if (uiState is ShoppingListUiState.Shown) {
                OutlinedButton(
                    onClick = onFinishRequest,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    enabled = uiState.operation != ShoppingListOperation.Finishing,
                ) { Text(stringResource(Res.string.shopping_list_finish)) }
            }
        },
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)
        when (val state = uiState) {
            ShoppingListUiState.Loading -> CenteredContent(contentModifier) { CircularProgressIndicator() }
            ShoppingListUiState.NoActiveSession -> CenteredContent(contentModifier) { Text(stringResource(Res.string.shopping_list_no_active_session)) }
            is ShoppingListUiState.Shown -> ShoppingListContent(
                state = state,
                onPurchasedToggle = onPurchasedToggle,
                onRemovalRequest = onRemovalRequest,
                onRemovalChoiceToggle = onRemovalChoiceToggle,
                onRemovalCancel = onRemovalCancel,
                onRemovalConfirm = onRemovalConfirm,
                modifier = contentModifier,
            )
            ShoppingListUiState.LoadFailed -> LoadFailedContent(stringResource(Res.string.shopping_list_load_failed), onRetry, contentModifier)
        }
    }

    if (uiState is ShoppingListUiState.Shown && uiState.operation == ShoppingListOperation.ConfirmingFinish) {
        FinishShoppingConfirmationDialog(uiState.hasUnpurchasedItems, onFinishCancel, onFinishConfirm)
    }
}

@Composable
private fun FinishShoppingConfirmationDialog(hasUnpurchasedItems: Boolean, onCancel: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(Res.string.shopping_list_finish_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.shopping_list_finish_message), color = MaterialTheme.colorScheme.onSurface)
                if (hasUnpurchasedItems) {
                    Text(
                        stringResource(Res.string.shopping_list_finish_unpurchased_items),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(Res.string.shopping_list_finish_confirm)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(Res.string.shopping_list_finish_cancel)) } },
    )
}

@Composable
private fun ShoppingListContent(
    state: ShoppingListUiState.Shown,
    onPurchasedToggle: (SessionItemId) -> Unit,
    onRemovalRequest: (SessionItemId) -> Unit,
    onRemovalChoiceToggle: (RecipeId) -> Unit,
    onRemovalCancel: () -> Unit,
    onRemovalConfirm: () -> Unit,
    modifier: Modifier,
) {
    if (state.items.isEmpty()) {
        CenteredContent(modifier) { Text(stringResource(Res.string.shopping_list_no_items)) }
        return
    }
    LazyColumn(modifier.fillMaxSize()) {
        items(state.items, key = { it.sessionItemId.value }) { item ->
            val choosing = (state.operation as? ShoppingListOperation.ChoosingSourcesToRemove)?.takeIf { it.sessionItemId == item.sessionItemId }
            ShoppingListItemContent(
                item = item,
                onPurchasedToggle = { onPurchasedToggle(item.sessionItemId) },
                onRemovalRequest = { onRemovalRequest(item.sessionItemId) },
                removalChoiceMenu = {
                    if (choosing != null) RemovalChoiceMenu(choosing, onRemovalChoiceToggle, onRemovalCancel, onRemovalConfirm)
                },
            )
        }
    }
}

@Composable
private fun ShoppingListItemContent(
    item: ShoppingListItemUiModel,
    onPurchasedToggle: () -> Unit,
    onRemovalRequest: () -> Unit,
    removalChoiceMenu: @Composable () -> Unit,
) {
    ListItem(
        modifier = Modifier.toggleable(
            value = item.isPurchased,
            role = Role.Checkbox,
            onValueChange = { onPurchasedToggle() },
        ),
        leadingContent = { Checkbox(checked = item.isPurchased, onCheckedChange = null) },
        headlineContent = { Text(item.displayName) },
        supportingContent = {
            Column {
                item.sources.forEach { source -> Text(sourceText(source)) }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(combinedAmountText(item.combinedAmount))
                Box {
                    TextButton(onClick = onRemovalRequest) { Text(stringResource(Res.string.shopping_list_remove_item)) }
                    removalChoiceMenu()
                }
            }
        },
    )
}

@Composable
private fun RemovalChoiceMenu(
    choosing: ShoppingListOperation.ChoosingSourcesToRemove,
    onChoiceToggle: (RecipeId) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    DropdownMenu(expanded = true, onDismissRequest = onCancel) {
        choosing.choices.forEach { choice ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = choice.isSelected,
                        role = Role.Checkbox,
                        onValueChange = { onChoiceToggle(choice.source.recipeId) },
                    )
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = choice.isSelected, onCheckedChange = null)
                Text(sourceText(choice.source), style = MaterialTheme.typography.labelLarge)
            }
        }
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text(stringResource(Res.string.shopping_list_remove_item_confirm)) },
            onClick = onConfirm,
            enabled = choosing.selectedSourceIds.isNotEmpty(),
        )
    }
}

@Composable
internal fun combinedAmountText(combinedAmount: CombinedAmount): String {
    val parts = combinedAmount.amounts.map { amountText(it) } +
        if (combinedAmount.hasUnspecifiedAmount) listOf(stringResource(Res.string.shopping_list_unspecified_amount)) else emptyList()
    return parts.joinToString(stringResource(Res.string.shopping_list_amount_separator))
}

@Composable
private fun sourceText(source: ShoppingListItemSourceUiModel): String = when (source) {
    is ShoppingListItemSourceUiModel.FromRecipe ->
        if (source.combinedAmount.amounts.isEmpty()) source.recipeName else "${source.recipeName} ${combinedAmountText(source.combinedAmount)}"
    is ShoppingListItemSourceUiModel.Manual -> listOfNotNull(
        stringResource(Res.string.shopping_list_manual_addition),
        source.amount?.let { amountText(it) },
    ).joinToString(" ")
}

private fun previewRecipeSource(id: String, recipeName: String, amount: Amount?) =
    ShoppingListItemSource.FromRecipe(
        id = ShoppingListItemSourceId(id),
        sessionRecipeId = SessionRecipeId("session-recipe-$id"),
        sourceRecipeId = RecipeId("recipe-$recipeName"),
        recipeName = checkNotNull(NotBlankString.of(recipeName)) { "空白でない名前を渡している" },
        amount = amount,
        isExcluded = false,
        isPurchased = false,
    )

private fun previewAmount(numerator: Long, denominator: Long, unit: AmountUnit?) =
    Amount(checkNotNull(Quantity.of(numerator, denominator)) { "正の分数を渡している" }, QuantityNotation.FRACTION, unit)

private val previewMapoTofuNegiSources = listOf(
    previewRecipeSource("negi-1", "麻婆豆腐", previewAmount(1, 2, AmountUnit.PIECE)),
    previewRecipeSource("negi-2", "麻婆豆腐", previewAmount(1, 2, AmountUnit.PIECE)),
)

private val previewMisoSoupNegiSources = listOf(previewRecipeSource("negi-3", "味噌汁", previewAmount(1, 3, AmountUnit.PIECE)))

private fun previewRecipeSourceUiModel(sources: List<ShoppingListItemSource.FromRecipe>) =
    ShoppingListItemSourceUiModel.FromRecipe(
        recipeId = sources.last().sourceRecipeId,
        recipeName = sources.last().recipeName.value,
        combinedAmount = CombinedAmount.of(sources),
        sourceIds = sources.map { it.id }.toSet(),
    )

private val previewItems = persistentListOf(
    ShoppingListItemUiModel(
        sessionItemId = SessionItemId("negi"),
        displayName = "長ネギ",
        combinedAmount = CombinedAmount.of(previewMapoTofuNegiSources + previewMisoSoupNegiSources),
        sources = persistentListOf(
            previewRecipeSourceUiModel(previewMapoTofuNegiSources),
            previewRecipeSourceUiModel(previewMisoSoupNegiSources),
        ),
        isPurchased = false,
    ),
    ShoppingListItemUiModel(
        sessionItemId = SessionItemId("salt"),
        displayName = "塩",
        combinedAmount = CombinedAmount.of(listOf(ShoppingListItemSource.Manual(ShoppingListItemSourceId("salt-1"), amount = null, isPurchased = true))),
        sources = persistentListOf(ShoppingListItemSourceUiModel.Manual(amount = null)),
        isPurchased = true,
    ),
)

@Preview
@Composable
private fun ShoppingListScreenListedPreview() {
    ScreenPreview {
        ShoppingListScreen(
            uiState = ShoppingListUiState.Shown(previewItems, ShoppingListOperation.NotRequested),
            showsPurchaseSaveFailure = false,
            showsFinishFailure = false,
            showsRemovalFailure = false,
            undoTarget = null,
            onRetry = {},
            onAddRecipeClick = {},
            onPurchasedToggle = {},
            onPurchaseSaveFailureNoticeFinished = {},
            onUndo = {},
            onUndoTargetDiscardIfStill = {},
            onFinishRequest = {},
            onFinishCancel = {},
            onFinishConfirm = {},
            onRemovalRequest = {},
            onRemovalChoiceToggle = {},
            onRemovalCancel = {},
            onRemovalConfirm = {},
            onFinishFailureNoticeFinished = {},
            onRemovalFailureNoticeFinished = {},
        )
    }
}

@Preview
@Composable
private fun ShoppingListScreenConfirmingFinishPreview() {
    ScreenPreview {
        ShoppingListScreen(
            uiState = ShoppingListUiState.Shown(previewItems, ShoppingListOperation.ConfirmingFinish),
            showsPurchaseSaveFailure = false,
            showsFinishFailure = false,
            showsRemovalFailure = false,
            undoTarget = null,
            onRetry = {},
            onAddRecipeClick = {},
            onPurchasedToggle = {},
            onPurchaseSaveFailureNoticeFinished = {},
            onUndo = {},
            onUndoTargetDiscardIfStill = {},
            onFinishRequest = {},
            onFinishCancel = {},
            onFinishConfirm = {},
            onRemovalRequest = {},
            onRemovalChoiceToggle = {},
            onRemovalCancel = {},
            onRemovalConfirm = {},
            onFinishFailureNoticeFinished = {},
            onRemovalFailureNoticeFinished = {},
        )
    }
}

private val previewChoosingSourcesToRemove = ShoppingListOperation.ChoosingSourcesToRemove(
    sessionItemId = SessionItemId("negi"),
    displayName = "長ネギ",
    choices = persistentListOf(
        RemovalChoice(previewRecipeSourceUiModel(previewMapoTofuNegiSources), isSelected = false),
        RemovalChoice(previewRecipeSourceUiModel(previewMisoSoupNegiSources), isSelected = true),
    ),
)

@Preview
@Composable
private fun ShoppingListScreenChoosingSourcesToRemovePreview() {
    ScreenPreview {
        ShoppingListScreen(
            uiState = ShoppingListUiState.Shown(previewItems, previewChoosingSourcesToRemove),
            showsPurchaseSaveFailure = false,
            showsFinishFailure = false,
            showsRemovalFailure = false,
            undoTarget = null,
            onRetry = {},
            onAddRecipeClick = {},
            onPurchasedToggle = {},
            onPurchaseSaveFailureNoticeFinished = {},
            onUndo = {},
            onUndoTargetDiscardIfStill = {},
            onFinishRequest = {},
            onFinishCancel = {},
            onFinishConfirm = {},
            onRemovalRequest = {},
            onRemovalChoiceToggle = {},
            onRemovalCancel = {},
            onRemovalConfirm = {},
            onFinishFailureNoticeFinished = {},
            onRemovalFailureNoticeFinished = {},
        )
    }
}

@Preview
@Composable
private fun ShoppingListScreenNoItemsPreview() {
    ScreenPreview {
        ShoppingListScreen(
            uiState = ShoppingListUiState.Shown(persistentListOf(), ShoppingListOperation.NotRequested),
            showsPurchaseSaveFailure = false,
            showsFinishFailure = false,
            showsRemovalFailure = false,
            undoTarget = null,
            onRetry = {},
            onAddRecipeClick = {},
            onPurchasedToggle = {},
            onPurchaseSaveFailureNoticeFinished = {},
            onUndo = {},
            onUndoTargetDiscardIfStill = {},
            onFinishRequest = {},
            onFinishCancel = {},
            onFinishConfirm = {},
            onRemovalRequest = {},
            onRemovalChoiceToggle = {},
            onRemovalCancel = {},
            onRemovalConfirm = {},
            onFinishFailureNoticeFinished = {},
            onRemovalFailureNoticeFinished = {},
        )
    }
}

@Preview
@Composable
private fun ShoppingListScreenNoActiveSessionPreview() {
    ScreenPreview {
        ShoppingListScreen(
            uiState = ShoppingListUiState.NoActiveSession,
            showsPurchaseSaveFailure = false,
            showsFinishFailure = false,
            showsRemovalFailure = false,
            undoTarget = null,
            onRetry = {},
            onAddRecipeClick = {},
            onPurchasedToggle = {},
            onPurchaseSaveFailureNoticeFinished = {},
            onUndo = {},
            onUndoTargetDiscardIfStill = {},
            onFinishRequest = {},
            onFinishCancel = {},
            onFinishConfirm = {},
            onRemovalRequest = {},
            onRemovalChoiceToggle = {},
            onRemovalCancel = {},
            onRemovalConfirm = {},
            onFinishFailureNoticeFinished = {},
            onRemovalFailureNoticeFinished = {},
        )
    }
}

@Preview
@Composable
private fun ShoppingListScreenLoadFailedPreview() {
    ScreenPreview {
        ShoppingListScreen(
            uiState = ShoppingListUiState.LoadFailed,
            showsPurchaseSaveFailure = false,
            showsFinishFailure = false,
            showsRemovalFailure = false,
            undoTarget = null,
            onRetry = {},
            onAddRecipeClick = {},
            onPurchasedToggle = {},
            onPurchaseSaveFailureNoticeFinished = {},
            onUndo = {},
            onUndoTargetDiscardIfStill = {},
            onFinishRequest = {},
            onFinishCancel = {},
            onFinishConfirm = {},
            onRemovalRequest = {},
            onRemovalChoiceToggle = {},
            onRemovalCancel = {},
            onRemovalConfirm = {},
            onFinishFailureNoticeFinished = {},
            onRemovalFailureNoticeFinished = {},
        )
    }
}
