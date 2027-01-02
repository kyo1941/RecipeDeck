package com.example.recipedeck.ui.shopping

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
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
import com.example.recipedeck.ui.ConfirmationDialog
import com.example.recipedeck.ui.ConfirmationMeaning
import com.example.recipedeck.ui.LoadFailedContent
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.TopBarSurface
import com.example.recipedeck.ui.amount.amountText
import com.example.recipedeck.ui.navigation.BottomActionArea
import com.example.recipedeck.ui.navigation.LocalNavigationBarOverlap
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
import com.example.recipedeck.ui.resources.shopping_list_no_items_next_actions
import com.example.recipedeck.ui.resources.shopping_list_no_items_reason
import com.example.recipedeck.ui.resources.shopping_list_purchase_save_failed
import com.example.recipedeck.ui.resources.shopping_list_remove_item
import com.example.recipedeck.ui.resources.shopping_list_remove_item_confirm
import com.example.recipedeck.ui.resources.shopping_list_remove_item_failed
import com.example.recipedeck.ui.resources.shopping_list_removed_item
import com.example.recipedeck.ui.resources.shopping_list_removed_item_name_suffix
import com.example.recipedeck.ui.resources.shopping_list_removed_part_of_item
import com.example.recipedeck.ui.resources.shopping_list_unpurchased_item_count
import com.example.recipedeck.ui.resources.shopping_list_unspecified_amount
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.stringResource

@Composable
fun ShoppingListScreenHolder(viewModel: ShoppingListViewModel, onAddRecipeClick: () -> Unit, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val showsPurchaseSaveFailure by viewModel.showsPurchaseSaveFailure.collectAsStateWithLifecycle()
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
        onRemove = viewModel::remove,
        onFinishFailureNoticeFinished = viewModel::discardFinishFailure,
        onRemovalFailureNoticeFinished = viewModel::discardRemovalFailure,
        modifier = modifier,
    )
}

@Composable
fun ShoppingListScreen(
    uiState: ShoppingListUiState,
    showsPurchaseSaveFailure: Boolean,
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
    onRemove: (SessionItemId, Set<RecipeId>) -> Unit,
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
    val addedMessage = stringResource(Res.string.added_to_shopping_list)
    val removedItemNameSuffix = stringResource(Res.string.shopping_list_removed_item_name_suffix)
    val removedItemMessage = stringResource(Res.string.shopping_list_removed_item)
    val removedPartOfItemMessage = stringResource(Res.string.shopping_list_removed_part_of_item)
    val undoLabel = stringResource(Res.string.added_to_shopping_list_undo)
    LaunchedEffect(undoTarget) {
        val result = when (undoTarget) {
            null -> return@LaunchedEffect
            is ShoppingListUndoTarget.RecipeAddition ->
                snackbarHostState.showSnackbar(addedMessage, actionLabel = undoLabel, duration = SnackbarDuration.Short)
            is ShoppingListUndoTarget.ItemRemoval -> snackbarHostState.showSnackbar(
                ItemRemovalSnackbarVisuals(
                    itemName = undoTarget.displayName,
                    itemNameSuffix = removedItemNameSuffix,
                    removedMessage = if (undoTarget.isWholeItem) removedItemMessage else removedPartOfItemMessage,
                    actionLabel = undoLabel,
                ),
            )
        }
        when (result) {
            SnackbarResult.ActionPerformed -> onUndo()
            SnackbarResult.Dismissed -> onUndoTargetDiscardIfStill(undoTarget)
        }
    }
    val finishFailedMessage = stringResource(Res.string.shopping_list_finish_failed)
    val showsFinishFailure = uiState is ShoppingListUiState.Shown && uiState.finishStatus == FinishShoppingStatus.FAILED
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
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                when (val visuals = data.visuals) {
                    is ItemRemovalSnackbarVisuals -> ItemRemovalSnackbar(visuals, onUndo = data::performAction)
                    else -> Snackbar(data)
                }
            }
        },
        topBar = { ShoppingListTopBar(uiState, onAddRecipeClick) },
        bottomBar = {
            if (uiState is ShoppingListUiState.Shown) {
                FinishShoppingButton(canFinish = uiState.finishStatus != FinishShoppingStatus.FINISHING, onClick = onFinishRequest)
            }
        },
        contentWindowInsets = WindowInsets(bottom = LocalNavigationBarOverlap.current),
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)
        when (val state = uiState) {
            ShoppingListUiState.Loading -> CenteredContent(contentModifier) { CircularProgressIndicator() }
            ShoppingListUiState.NoActiveSession -> CenteredContent(contentModifier) { Text(stringResource(Res.string.shopping_list_no_active_session)) }
            is ShoppingListUiState.Shown -> ShoppingListContent(state, onPurchasedToggle, onRemove, innerPadding)
            ShoppingListUiState.LoadFailed -> LoadFailedContent(stringResource(Res.string.shopping_list_load_failed), onRetry, contentModifier)
        }
    }

    if (uiState is ShoppingListUiState.Shown && uiState.finishStatus == FinishShoppingStatus.CONFIRMING) {
        FinishShoppingConfirmationDialog(uiState.hasUnpurchasedItems, onFinishCancel, onFinishConfirm)
    }
}

@Composable
private fun FinishShoppingConfirmationDialog(hasUnpurchasedItems: Boolean, onCancel: () -> Unit, onConfirm: () -> Unit) {
    ConfirmationDialog(
        title = stringResource(Res.string.shopping_list_finish_title),
        confirmLabel = stringResource(Res.string.shopping_list_finish_confirm),
        cancelLabel = stringResource(Res.string.shopping_list_finish_cancel),
        confirmMeaning = ConfirmationMeaning.POSITIVE,
        onConfirm = onConfirm,
        onCancel = onCancel,
        message = stringResource(Res.string.shopping_list_finish_message),
        note = if (hasUnpurchasedItems) stringResource(Res.string.shopping_list_finish_unpurchased_items) else null,
    )
}

@Composable
private fun ShoppingListContent(
    state: ShoppingListUiState.Shown,
    onPurchasedToggle: (SessionItemId) -> Unit,
    onRemove: (SessionItemId, Set<RecipeId>) -> Unit,
    innerPadding: PaddingValues,
) {
    if (state.items.isEmpty()) {
        NoItemsContent(Modifier.padding(innerPadding))
        return
    }
    LazyColumn(
        modifier = Modifier.padding(top = innerPadding.calculateTopPadding()).fillMaxSize(),
        contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding()),
    ) {
        items(state.items, key = { it.sessionItemId.value }) { item ->
            ShoppingListItemContent(
                item = item,
                onPurchasedToggle = { onPurchasedToggle(item.sessionItemId) },
                onRemove = { recipeIds -> onRemove(item.sessionItemId, recipeIds) },
            )
        }
    }
}

@Composable
private fun NoItemsContent(modifier: Modifier) {
    CenteredContent(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 32.dp)) {
        Text(
            stringResource(Res.string.shopping_list_no_items),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(Res.string.shopping_list_no_items_reason),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            stringResource(Res.string.shopping_list_no_items_next_actions),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ShoppingListItemContent(
    item: ShoppingListItemUiModel,
    onPurchasedToggle: () -> Unit,
    onRemove: (Set<RecipeId>) -> Unit,
) {
    val textColor = if (item.isPurchased) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = item.isPurchased, role = Role.Checkbox, onValueChange = { onPurchasedToggle() })
                .padding(start = 16.dp, top = 12.dp),
        ) {
            PurchaseMark(item.isPurchased)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(end = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        item.displayName,
                        color = textColor,
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (item.isPurchased) TextDecoration.LineThrough else null,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                    Text(combinedAmountText(item.combinedAmount), color = textColor, style = MaterialTheme.typography.titleMedium)
                }
                Row(Modifier.padding(end = 4.dp)) {
                    FlowRow(
                        modifier = Modifier.weight(1f).padding(top = 6.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        item.sources.forEach { source -> SourceLabel(sourceText(source)) }
                    }
                    RemoveItemButton(item.recipeSources, onRemove)
                }
            }
        }
        HorizontalDivider(Modifier.padding(start = 56.dp))
    }
}

@Composable
private fun ShoppingListTopBar(uiState: ShoppingListUiState, onAddRecipeClick: () -> Unit) {
    val hasItems = uiState is ShoppingListUiState.Shown && uiState.items.isNotEmpty()

    Column {
        TopBarSurface {
            FlowRow(Modifier.fillMaxWidth().padding(start = 12.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.navigation_shopping_list),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(end = 12.dp),
                )
                Row(Modifier.weight(1f).width(IntrinsicSize.Max), verticalAlignment = Alignment.CenterVertically) {
                    if (hasItems) {
                        Text(
                            stringResource(Res.string.shopping_list_unpurchased_item_count, uiState.unpurchasedItemCount),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onAddRecipeClick) { Text(stringResource(Res.string.shopping_list_add_recipe)) }
                }
            }
        }
        if (hasItems) {
            PurchaseProgress(purchasedCount = uiState.purchasedItemCount, itemCount = uiState.items.size)
        } else {
            HorizontalDivider()
        }
    }
}

@Composable
private fun FinishShoppingButton(canFinish: Boolean, onClick: () -> Unit) {
    BottomActionArea {
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            enabled = canFinish,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
            border = if (canFinish) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
            } else {
                ButtonDefaults.outlinedButtonBorder(enabled = false)
            },
        ) { Text(stringResource(Res.string.shopping_list_finish)) }
    }
}

@Composable
private fun PurchaseProgress(purchasedCount: Int, itemCount: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(itemCount) { index ->
            val color = if (index < purchasedCount) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            Box(Modifier.weight(1f).height(3.dp).background(color))
        }
    }
}

@Composable
private fun PurchaseMark(isPurchased: Boolean) {
    val markColor = MaterialTheme.colorScheme.onPrimary
    val shape = if (isPurchased) {
        Modifier.background(MaterialTheme.colorScheme.primary, CircleShape)
    } else {
        Modifier.border(1.75.dp, MaterialTheme.colorScheme.outline, CircleShape)
    }

    Canvas(Modifier.size(26.dp).then(shape)) {
        if (isPurchased) {
            val bend = Offset(size.width * .44f, size.height * .68f)
            drawLine(markColor, Offset(size.width * .28f, size.height * .52f), bend, 2.25.dp.toPx(), StrokeCap.Round)
            drawLine(markColor, bend, Offset(size.width * .73f, size.height * .35f), 2.25.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
private fun SourceLabel(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

private data class RemovalMenu(
    val recipeSources: List<ShoppingListItemSourceUiModel.FromRecipe>,
    val selectedRecipeIds: Set<RecipeId> = recipeSources.map { it.recipeId }.toSet(),
    val isOpen: Boolean = true,
) {
    fun toggled(recipeId: RecipeId): RemovalMenu = when {
        !isOpen -> this
        recipeId in selectedRecipeIds -> copy(selectedRecipeIds = selectedRecipeIds - recipeId)
        else -> copy(selectedRecipeIds = selectedRecipeIds + recipeId)
    }

    fun confirmed(): RemovalMenu? = if (isOpen) closed() else null

    fun closed(): RemovalMenu = copy(isOpen = false)
}

@Composable
private fun RemoveItemButton(recipeSources: List<ShoppingListItemSourceUiModel.FromRecipe>, onRemove: (Set<RecipeId>) -> Unit) {
    var lastOpenedMenu by remember { mutableStateOf<RemovalMenu?>(null) }

    Box {
        TextButton(
            onClick = {
                val recipeIds = recipeSources.map { it.recipeId }.toSet()
                if (recipeIds.size > 1) lastOpenedMenu = RemovalMenu(recipeSources) else onRemove(recipeIds)
            },
        ) { Text(stringResource(Res.string.shopping_list_remove_item)) }
        lastOpenedMenu?.let { menu ->
            DropdownMenu(expanded = menu.isOpen, onDismissRequest = { lastOpenedMenu = lastOpenedMenu?.closed() }) {
                RemovalChoices(
                    recipeSources = menu.recipeSources,
                    selectedRecipeIds = menu.selectedRecipeIds,
                    onToggle = { recipeId -> lastOpenedMenu = lastOpenedMenu?.toggled(recipeId) },
                    onConfirm = {
                        lastOpenedMenu?.confirmed()?.let { confirmed ->
                            lastOpenedMenu = confirmed
                            onRemove(confirmed.selectedRecipeIds)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun RemovalChoices(
    recipeSources: List<ShoppingListItemSourceUiModel.FromRecipe>,
    selectedRecipeIds: Set<RecipeId>,
    onToggle: (RecipeId) -> Unit,
    onConfirm: () -> Unit,
) {
    recipeSources.forEach { source ->
        val isSelected = source.recipeId in selectedRecipeIds
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(value = isSelected, role = Role.Checkbox, onValueChange = { onToggle(source.recipeId) })
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = isSelected, onCheckedChange = null)
            Text(sourceText(source), style = MaterialTheme.typography.labelLarge)
        }
    }
    HorizontalDivider()
    DropdownMenuItem(
        text = { Text(stringResource(Res.string.shopping_list_remove_item_confirm)) },
        onClick = onConfirm,
        enabled = selectedRecipeIds.isNotEmpty(),
    )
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

private val previewPorkSources = listOf(
    previewRecipeSource("pork-1", "豚バラと白菜の重ね蒸し", previewAmount(300, 1, AmountUnit.GRAM)),
    previewRecipeSource("pork-2", "豚バラと白菜の重ね蒸し", previewAmount(2, 1, AmountUnit.PIECE)),
)

private val previewUnspecifiedPorkSources = listOf(previewRecipeSource("pork-3", "冷しゃぶサラダのごまだれがけ", amount = null))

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
        sessionItemId = SessionItemId("pork"),
        displayName = "豚バラ肉（薄切り・しゃぶしゃぶ用）",
        combinedAmount = CombinedAmount.of(previewPorkSources + previewUnspecifiedPorkSources),
        sources = persistentListOf(
            previewRecipeSourceUiModel(previewPorkSources),
            previewRecipeSourceUiModel(previewUnspecifiedPorkSources),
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
            uiState = ShoppingListUiState.Shown(previewItems, FinishShoppingStatus.NOT_REQUESTED),
            showsPurchaseSaveFailure = false,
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
            onRemove = { _, _ -> },
            onFinishFailureNoticeFinished = {},
            onRemovalFailureNoticeFinished = {},
        )
    }
}

@Preview(widthDp = 360, heightDp = 800, fontScale = 2f)
@Composable
private fun ShoppingListScreenLargeTextPreview() {
    ShoppingListScreenListedPreview()
}

@Preview
@Composable
private fun ShoppingListScreenConfirmingFinishPreview() {
    ConfirmingFinishPreview(previewItems)
}

@Preview
@Composable
private fun ShoppingListScreenConfirmingFinishAllPurchasedPreview() {
    ConfirmingFinishPreview(previewItems.map { it.copy(isPurchased = true) }.toImmutableList())
}

@Composable
private fun ConfirmingFinishPreview(items: ImmutableList<ShoppingListItemUiModel>) {
    ScreenPreview {
        ShoppingListScreen(
            uiState = ShoppingListUiState.Shown(items, FinishShoppingStatus.CONFIRMING),
            showsPurchaseSaveFailure = false,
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
            onRemove = { _, _ -> },
            onFinishFailureNoticeFinished = {},
            onRemovalFailureNoticeFinished = {},
        )
    }
}

@Preview
@Composable
private fun ShoppingListScreenFinishingPreview() {
    ScreenPreview {
        ShoppingListScreen(
            uiState = ShoppingListUiState.Shown(previewItems, FinishShoppingStatus.FINISHING),
            showsPurchaseSaveFailure = false,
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
            onRemove = { _, _ -> },
            onFinishFailureNoticeFinished = {},
            onRemovalFailureNoticeFinished = {},
        )
    }
}

@Preview
@Composable
private fun RemovalChoicesPreview() {
    ScreenPreview {
        Column {
            RemovalChoices(
                recipeSources = listOf(previewRecipeSourceUiModel(previewMapoTofuNegiSources), previewRecipeSourceUiModel(previewMisoSoupNegiSources)),
                selectedRecipeIds = setOf(RecipeId("recipe-味噌汁")),
                onToggle = {},
                onConfirm = {},
            )
        }
    }
}

@Preview
@Composable
private fun ShoppingListScreenNoItemsPreview() {
    ScreenPreview {
        ShoppingListScreen(
            uiState = ShoppingListUiState.Shown(persistentListOf(), FinishShoppingStatus.NOT_REQUESTED),
            showsPurchaseSaveFailure = false,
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
            onRemove = { _, _ -> },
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
            onRemove = { _, _ -> },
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
            onRemove = { _, _ -> },
            onFinishFailureNoticeFinished = {},
            onRemovalFailureNoticeFinished = {},
        )
    }
}
