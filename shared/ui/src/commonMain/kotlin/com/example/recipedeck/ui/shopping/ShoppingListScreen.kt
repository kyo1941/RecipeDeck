package com.example.recipedeck.ui.shopping

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.shopping.SessionItemId
import com.example.recipedeck.domain.shopping.ShoppingListItemSource
import com.example.recipedeck.domain.shopping.ShoppingListItemSourceId
import com.example.recipedeck.ui.CenteredContent
import com.example.recipedeck.ui.LoadFailedContent
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.amount.amountText
import com.example.recipedeck.ui.amount.text
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.shopping_list_amount_separator
import com.example.recipedeck.ui.resources.shopping_list_excluded
import com.example.recipedeck.ui.resources.shopping_list_load_failed
import com.example.recipedeck.ui.resources.shopping_list_manual_addition
import com.example.recipedeck.ui.resources.shopping_list_no_active_session
import com.example.recipedeck.ui.resources.shopping_list_no_items
import com.example.recipedeck.ui.resources.shopping_list_times_multiplier
import com.example.recipedeck.ui.resources.shopping_list_unspecified_amount
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

@Composable
fun ShoppingListScreenHolder(viewModel: ShoppingListViewModel, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    ShoppingListScreen(uiState, onRetry = viewModel::retry, modifier = modifier)
}

@Composable
fun ShoppingListScreen(uiState: ShoppingListUiState, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    when (val state = uiState) {
        ShoppingListUiState.Loading -> CenteredContent(modifier) { CircularProgressIndicator() }
        ShoppingListUiState.NoActiveSession -> CenteredContent(modifier) { Text(stringResource(Res.string.shopping_list_no_active_session)) }
        is ShoppingListUiState.Shown -> ShoppingListContent(state, modifier)
        ShoppingListUiState.LoadFailed -> LoadFailedContent(stringResource(Res.string.shopping_list_load_failed), onRetry, modifier)
    }
}

@Composable
private fun ShoppingListContent(state: ShoppingListUiState.Shown, modifier: Modifier) {
    if (state.items.isEmpty()) {
        CenteredContent(modifier) { Text(stringResource(Res.string.shopping_list_no_items)) }
        return
    }
    LazyColumn(modifier.fillMaxSize()) {
        items(state.items, key = { it.sessionItemId.value }) { item -> ShoppingListItemContent(item) }
    }
}

@Composable
private fun ShoppingListItemContent(item: ShoppingListItemUiModel) {
    ListItem(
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
private fun combinedAmountText(combinedAmount: CombinedAmount): String {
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
        recipeName = checkNotNull(NotBlankString.of(recipeName)) { "空白でない名前を渡している" },
        multiplier = checkNotNull(Multiplier.of(1)) { "1 は倍率になる" },
        amount = amount,
        isExcluded = isExcluded,
        isPurchased = false,
    )

private fun previewAmount(numerator: Long, denominator: Long, unit: AmountUnit?) =
    Amount(checkNotNull(Quantity.of(numerator, denominator)) { "正の分数を渡している" }, QuantityNotation.FRACTION, unit)

private val previewItems = persistentListOf(
    ShoppingListItemUiModel(
        sessionItemId = SessionItemId("negi"),
        displayName = "長ネギ",
        combinedAmount = CombinedAmount(persistentListOf(previewAmount(5, 6, AmountUnit.PIECE)), hasUnspecifiedAmount = false),
        sources = persistentListOf(
            previewRecipeSource("negi-1", "麻婆豆腐", previewAmount(1, 2, AmountUnit.PIECE)),
            previewRecipeSource("negi-2", "味噌汁", previewAmount(1, 3, AmountUnit.PIECE)),
        ),
    ),
    ShoppingListItemUiModel(
        sessionItemId = SessionItemId("tofu"),
        displayName = "豆腐",
        combinedAmount = CombinedAmount(persistentListOf(), hasUnspecifiedAmount = false),
        sources = persistentListOf(previewRecipeSource("tofu-1", "麻婆豆腐", previewAmount(1, 1, AmountUnit.PIECE), isExcluded = true)),
    ),
    ShoppingListItemUiModel(
        sessionItemId = SessionItemId("salt"),
        displayName = "塩",
        combinedAmount = CombinedAmount(persistentListOf(), hasUnspecifiedAmount = true),
        sources = persistentListOf(ShoppingListItemSource.Manual(ShoppingListItemSourceId("salt-1"), amount = null, isPurchased = false)),
    ),
)

@Preview
@Composable
private fun ShoppingListScreenListedPreview() {
    ScreenPreview {
        ShoppingListScreen(ShoppingListUiState.Shown(previewItems), onRetry = {})
    }
}

@Preview
@Composable
private fun ShoppingListScreenNoItemsPreview() {
    ScreenPreview {
        ShoppingListScreen(ShoppingListUiState.Shown(persistentListOf()), onRetry = {})
    }
}

@Preview
@Composable
private fun ShoppingListScreenNoActiveSessionPreview() {
    ScreenPreview {
        ShoppingListScreen(ShoppingListUiState.NoActiveSession, onRetry = {})
    }
}

@Preview
@Composable
private fun ShoppingListScreenLoadFailedPreview() {
    ScreenPreview {
        ShoppingListScreen(ShoppingListUiState.LoadFailed, onRetry = {})
    }
}
