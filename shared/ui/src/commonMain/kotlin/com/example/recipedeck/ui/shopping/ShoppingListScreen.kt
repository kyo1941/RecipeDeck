package com.example.recipedeck.ui.shopping

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.shopping.SessionItemId
import com.example.recipedeck.domain.shopping.SessionRecipeId
import com.example.recipedeck.domain.shopping.ShoppingListItemSource
import com.example.recipedeck.domain.shopping.ShoppingListItemSourceId
import com.example.recipedeck.ui.CenteredContent
import com.example.recipedeck.ui.LoadFailedContent
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.amount.amountText
import com.example.recipedeck.ui.amount.text
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.added_to_shopping_list
import com.example.recipedeck.ui.resources.added_to_shopping_list_undo
import com.example.recipedeck.ui.resources.navigation_shopping_list
import com.example.recipedeck.ui.resources.shopping_list_add_recipe
import com.example.recipedeck.ui.resources.shopping_list_amount_separator
import com.example.recipedeck.ui.resources.shopping_list_excluded
import com.example.recipedeck.ui.resources.shopping_list_load_failed
import com.example.recipedeck.ui.resources.shopping_list_manual_addition
import com.example.recipedeck.ui.resources.shopping_list_no_active_session
import com.example.recipedeck.ui.resources.shopping_list_no_items
import com.example.recipedeck.ui.resources.shopping_list_purchase_save_failed
import com.example.recipedeck.ui.resources.shopping_list_times_multiplier
import com.example.recipedeck.ui.resources.shopping_list_unspecified_amount
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

@Composable
fun ShoppingListScreenHolder(viewModel: ShoppingListViewModel, onAddRecipeClick: () -> Unit, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val showsPurchaseSaveFailure by viewModel.showsPurchaseSaveFailure.collectAsStateWithLifecycle()
    val undoTarget by viewModel.undoTarget.collectAsStateWithLifecycle()
    DisposableEffect(viewModel) {
        onDispose {
            viewModel.interruptPurchaseSaveFailureNotice()
            viewModel.discardUndoTarget()
        }
    }

    ShoppingListScreen(
        uiState = uiState,
        showsPurchaseSaveFailure = showsPurchaseSaveFailure,
        undoTarget = undoTarget,
        onRetry = viewModel::retry,
        onAddRecipeClick = onAddRecipeClick,
        onPurchasedToggle = viewModel::togglePurchased,
        onPurchaseSaveFailureNoticeFinished = viewModel::finishPurchaseSaveFailureNotice,
        onUndoAddition = viewModel::undoAddition,
        onUndoTargetDiscardIfStill = viewModel::discardUndoTargetIfStill,
        modifier = modifier,
    )
}

@Composable
fun ShoppingListScreen(
    uiState: ShoppingListUiState,
    showsPurchaseSaveFailure: Boolean,
    undoTarget: UndoableRecipeAddition.FromShoppingList?,
    onRetry: () -> Unit,
    onAddRecipeClick: () -> Unit,
    onPurchasedToggle: (SessionItemId) -> Unit,
    onPurchaseSaveFailureNoticeFinished: () -> Unit,
    onUndoAddition: () -> Unit,
    onUndoTargetDiscardIfStill: (UndoableRecipeAddition.FromShoppingList) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val purchaseSaveFailedMessage = stringResource(Res.string.shopping_list_purchase_save_failed)
    LaunchedEffect(showsPurchaseSaveFailure) {
        if (!showsPurchaseSaveFailure) return@LaunchedEffect
        snackbarHostState.showSnackbar(purchaseSaveFailedMessage, duration = SnackbarDuration.Long)
        onPurchaseSaveFailureNoticeFinished()
    }
    val addedMessage = stringResource(Res.string.added_to_shopping_list)
    val undoLabel = stringResource(Res.string.added_to_shopping_list_undo)
    LaunchedEffect(undoTarget) {
        if (undoTarget == null) return@LaunchedEffect
        when (snackbarHostState.showSnackbar(addedMessage, actionLabel = undoLabel, duration = SnackbarDuration.Short)) {
            SnackbarResult.ActionPerformed -> onUndoAddition()
            SnackbarResult.Dismissed -> onUndoTargetDiscardIfStill(undoTarget)
        }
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
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)
        when (val state = uiState) {
            ShoppingListUiState.Loading -> CenteredContent(contentModifier) { CircularProgressIndicator() }
            ShoppingListUiState.NoActiveSession -> CenteredContent(contentModifier) { Text(stringResource(Res.string.shopping_list_no_active_session)) }
            is ShoppingListUiState.Shown -> ShoppingListContent(state, onPurchasedToggle, contentModifier)
            ShoppingListUiState.LoadFailed -> LoadFailedContent(stringResource(Res.string.shopping_list_load_failed), onRetry, contentModifier)
        }
    }
}

@Composable
private fun ShoppingListContent(
    state: ShoppingListUiState.Shown,
    onPurchasedToggle: (SessionItemId) -> Unit,
    modifier: Modifier,
) {
    if (state.items.isEmpty()) {
        CenteredContent(modifier) { Text(stringResource(Res.string.shopping_list_no_items)) }
        return
    }
    LazyColumn(modifier.fillMaxSize()) {
        items(state.items, key = { it.sessionItemId.value }) { item ->
            ShoppingListItemContent(item, onPurchasedToggle = { onPurchasedToggle(item.sessionItemId) })
        }
    }
}

@Composable
private fun ShoppingListItemContent(item: ShoppingListItemUiModel, onPurchasedToggle: () -> Unit) {
    ListItem(
        modifier = Modifier.toggleable(
            value = item.isPurchased,
            enabled = item.canMarkPurchased,
            role = Role.Checkbox,
            onValueChange = { onPurchasedToggle() },
        ),
        leadingContent = { Checkbox(checked = item.isPurchased, onCheckedChange = null, enabled = item.canMarkPurchased) },
        headlineContent = { Text(item.displayName) },
        supportingContent = {
            Column {
                item.sources.forEach { source -> Text(sourceText(source)) }
            }
        },
        trailingContent = { Text(combinedAmountText(item.combinedAmount)) },
    )
}

@Composable
internal fun combinedAmountText(combinedAmount: CombinedAmount): String {
    val parts = combinedAmount.amounts.map { amountText(it) } +
        if (combinedAmount.hasUnspecifiedAmount) listOf(stringResource(Res.string.shopping_list_unspecified_amount)) else emptyList()
    return parts.joinToString(stringResource(Res.string.shopping_list_amount_separator))
}

@Composable
private fun sourceText(source: ShoppingListItemSource): String = when (source) {
    is ShoppingListItemSource.FromRecipe -> listOfNotNull(
        source.recipeName.value,
        stringResource(Res.string.shopping_list_times_multiplier, source.multiplier.text()),
        source.amount?.let { amountText(it) },
        if (source.isExcluded) stringResource(Res.string.shopping_list_excluded) else null,
    ).joinToString(" ")
    is ShoppingListItemSource.Manual -> listOfNotNull(
        stringResource(Res.string.shopping_list_manual_addition),
        source.amount?.let { amountText(it) },
    ).joinToString(" ")
}

private fun previewRecipeSource(id: String, recipeName: String, amount: Amount?, isExcluded: Boolean = false) =
    ShoppingListItemSource.FromRecipe(
        id = ShoppingListItemSourceId(id),
        sessionRecipeId = SessionRecipeId("session-recipe-$recipeName"),
        recipeName = checkNotNull(NotBlankString.of(recipeName)) { "空白でない名前を渡している" },
        multiplier = checkNotNull(Multiplier.of(1)) { "1 は倍率になる" },
        amount = amount,
        isExcluded = isExcluded,
        isPurchased = false,
    )

private fun previewAmount(numerator: Long, denominator: Long, unit: AmountUnit?) =
    Amount(checkNotNull(Quantity.of(numerator, denominator)) { "正の分数を渡している" }, QuantityNotation.FRACTION, unit)

private val previewNegiSources = persistentListOf(
    previewRecipeSource("negi-1", "麻婆豆腐", previewAmount(1, 2, AmountUnit.PIECE)),
    previewRecipeSource("negi-2", "味噌汁", previewAmount(1, 3, AmountUnit.PIECE)),
)

private val previewSaltSources = persistentListOf<ShoppingListItemSource>(
    ShoppingListItemSource.Manual(ShoppingListItemSourceId("salt-1"), amount = null, isPurchased = true),
)

private val previewItems = persistentListOf(
    ShoppingListItemUiModel(
        sessionItemId = SessionItemId("negi"),
        displayName = "長ネギ",
        combinedAmount = CombinedAmount.of(previewNegiSources),
        sources = previewNegiSources,
        isPurchased = false,
        canMarkPurchased = true,
    ),
    ShoppingListItemUiModel(
        sessionItemId = SessionItemId("tofu"),
        displayName = "豆腐",
        combinedAmount = CombinedAmount.of(emptyList()),
        sources = persistentListOf(previewRecipeSource("tofu-1", "麻婆豆腐", previewAmount(1, 1, AmountUnit.PIECE), isExcluded = true)),
        isPurchased = true,
        canMarkPurchased = false,
    ),
    ShoppingListItemUiModel(
        sessionItemId = SessionItemId("salt"),
        displayName = "塩",
        combinedAmount = CombinedAmount.of(previewSaltSources),
        sources = previewSaltSources,
        isPurchased = true,
        canMarkPurchased = true,
    ),
)

@Preview
@Composable
private fun ShoppingListScreenListedPreview() {
    ScreenPreview {
        ShoppingListScreen(
            uiState = ShoppingListUiState.Shown(previewItems),
            showsPurchaseSaveFailure = false,
            undoTarget = null,
            onRetry = {},
            onAddRecipeClick = {},
            onPurchasedToggle = {},
            onPurchaseSaveFailureNoticeFinished = {},
            onUndoAddition = {},
            onUndoTargetDiscardIfStill = {},
        )
    }
}

@Preview
@Composable
private fun ShoppingListScreenNoItemsPreview() {
    ScreenPreview {
        ShoppingListScreen(
            uiState = ShoppingListUiState.Shown(persistentListOf()),
            showsPurchaseSaveFailure = false,
            undoTarget = null,
            onRetry = {},
            onAddRecipeClick = {},
            onPurchasedToggle = {},
            onPurchaseSaveFailureNoticeFinished = {},
            onUndoAddition = {},
            onUndoTargetDiscardIfStill = {},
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
            undoTarget = null,
            onRetry = {},
            onAddRecipeClick = {},
            onPurchasedToggle = {},
            onPurchaseSaveFailureNoticeFinished = {},
            onUndoAddition = {},
            onUndoTargetDiscardIfStill = {},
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
            undoTarget = null,
            onRetry = {},
            onAddRecipeClick = {},
            onPurchasedToggle = {},
            onPurchaseSaveFailureNoticeFinished = {},
            onUndoAddition = {},
            onUndoTargetDiscardIfStill = {},
        )
    }
}
