package com.example.recipedeck.ui.shopping

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.Amount
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.amount.Multiplier
import com.example.recipedeck.domain.amount.Quantity
import com.example.recipedeck.domain.amount.QuantityNotation
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.domain.recipe.Recipe
import com.example.recipedeck.domain.recipe.RecipeId
import com.example.recipedeck.domain.recipe.RecipeIngredient
import com.example.recipedeck.domain.recipe.RecipeStatus
import com.example.recipedeck.ui.CenteredContent
import com.example.recipedeck.ui.ConfirmationDialog
import com.example.recipedeck.ui.ConfirmationMeaning
import com.example.recipedeck.ui.LoadFailedContent
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.ShownUiState
import com.example.recipedeck.ui.amount.amountText
import com.example.recipedeck.ui.amount.text
import com.example.recipedeck.ui.navigation.CloseBackHandler
import com.example.recipedeck.ui.navigation.CloseButton
import com.example.recipedeck.ui.recipe.ADD_INGREDIENT_BUTTON_KEY
import com.example.recipedeck.ui.recipe.FoundItems
import com.example.recipedeck.ui.recipe.IngredientAmountFields
import com.example.recipedeck.ui.recipe.IngredientRow
import com.example.recipedeck.ui.recipe.MAX_SHOWN_FOUND_ITEMS
import com.example.recipedeck.ui.recipe.SaveFailedMessage
import com.example.recipedeck.ui.recipe.SaveStatus
import com.example.recipedeck.ui.recipe.rememberAddedIngredientFocus
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.recipe_editor_add_ingredient
import com.example.recipedeck.ui.resources.recipe_editor_discard
import com.example.recipedeck.ui.resources.recipe_editor_keep_editing
import com.example.recipedeck.ui.resources.recipe_load_failed
import com.example.recipedeck.ui.resources.recipe_no_longer_exists
import com.example.recipedeck.ui.resources.session_recipe_editor_add
import com.example.recipedeck.ui.resources.session_recipe_editor_add_failed
import com.example.recipedeck.ui.resources.session_recipe_editor_discard_title
import com.example.recipedeck.ui.resources.session_recipe_editor_excluded
import com.example.recipedeck.ui.resources.session_recipe_editor_extra_ingredients
import com.example.recipedeck.ui.resources.session_recipe_editor_extra_ingredients_not_multiplied
import com.example.recipedeck.ui.resources.session_recipe_editor_multiplied_amount
import com.example.recipedeck.ui.resources.session_recipe_editor_multiplied_amount_spoken
import com.example.recipedeck.ui.resources.session_recipe_editor_multiplier
import com.example.recipedeck.ui.resources.session_recipe_editor_multiplier_choice
import com.example.recipedeck.ui.resources.session_recipe_editor_recipe_ingredients
import com.example.recipedeck.ui.resources.session_recipe_editor_times_multiplier
import com.example.recipedeck.ui.resources.session_recipe_editor_title
import com.example.recipedeck.usecase.recipe.GetRecipeResult
import com.example.recipedeck.usecase.recipe.RecipeIngredientWithItem
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

@Composable
fun AddRecipeToShoppingSessionScreenHolder(
    viewModel: AddRecipeToShoppingSessionViewModel,
    onClosed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState) {
        if (uiState == AddRecipeToShoppingSessionUiState.Closed) onClosed()
    }
    ShownUiState(uiState, closed = AddRecipeToShoppingSessionUiState.Closed) { shownUiState ->
        AddRecipeToShoppingSessionScreen(
            uiState = shownUiState,
            actions = viewModel,
            onSelectMultiplier = viewModel::selectMultiplier,
            onRetry = viewModel::retry,
            modifier = modifier,
        )
    }
}

@Composable
fun AddRecipeToShoppingSessionScreen(
    uiState: AddRecipeToShoppingSessionUiState,
    actions: SessionRecipeEditorActions,
    onSelectMultiplier: (Multiplier) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        AddRecipeToShoppingSessionUiState.Closed -> Unit
        AddRecipeToShoppingSessionUiState.Loading ->
            AddRecipeToShoppingSessionFrame(actions, modifier) { contentModifier ->
                CenteredContent(contentModifier) { CircularProgressIndicator() }
            }
        AddRecipeToShoppingSessionUiState.LoadFailed -> AddRecipeToShoppingSessionFrame(actions, modifier) { contentModifier ->
            LoadFailedContent(stringResource(Res.string.recipe_load_failed), onRetry, contentModifier)
        }
        AddRecipeToShoppingSessionUiState.NoLongerExists -> AddRecipeToShoppingSessionFrame(actions, modifier) { contentModifier ->
            CenteredContent(contentModifier) { Text(stringResource(Res.string.recipe_no_longer_exists)) }
        }
        is AddRecipeToShoppingSessionUiState.Editing -> AddRecipeToShoppingSessionEditorContent(uiState, actions, onSelectMultiplier, modifier)
    }
}

@Composable
private fun AddRecipeToShoppingSessionEditorContent(
    editing: AddRecipeToShoppingSessionUiState.Editing,
    actions: SessionRecipeEditorActions,
    onSelectMultiplier: (Multiplier) -> Unit,
    modifier: Modifier,
) {
    val editor = editing.editor
    val isSaving = editor.saveStatus == SaveStatus.Saving

    AddRecipeToShoppingSessionFrame(
        actions = actions,
        modifier = modifier,
        isCloseEnabled = !isSaving,
        topBarActions = {
            TextButton(onClick = actions::save, enabled = !isSaving) {
                Text(stringResource(Res.string.session_recipe_editor_add))
            }
        },
    ) { contentModifier ->
        SessionRecipeEditorForm(
            editor = editor,
            multiplierSelection = MultiplierSelection(editing.multiplier.multiplierToApply, editing.multipliedRecipeAmounts, onSelectMultiplier),
            actions = actions,
            modifier = contentModifier,
        )
    }

    if (editor.isConfirmingDiscard) SessionRecipeDiscardDialog(actions)
}

@Composable
private fun AddRecipeToShoppingSessionFrame(
    actions: SessionRecipeEditorActions,
    modifier: Modifier,
    isCloseEnabled: Boolean = true,
    topBarActions: @Composable RowScope.() -> Unit = {},
    content: @Composable (Modifier) -> Unit,
) {
    CloseBackHandler(onCloseRequest = actions::requestClose)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.session_recipe_editor_title)) },
                navigationIcon = { CloseButton(onCloseRequest = actions::requestClose, enabled = isCloseEnabled) },
                actions = topBarActions,
            )
        },
    ) { innerPadding -> content(Modifier.padding(innerPadding)) }
}

@Composable
internal fun SessionRecipeDiscardDialog(actions: SessionRecipeEditorActions) {
    ConfirmationDialog(
        title = stringResource(Res.string.session_recipe_editor_discard_title),
        confirmLabel = stringResource(Res.string.recipe_editor_discard),
        cancelLabel = stringResource(Res.string.recipe_editor_keep_editing),
        confirmMeaning = ConfirmationMeaning.NEGATIVE,
        onConfirm = actions::discard,
        onCancel = actions::keepEditing,
    )
}

internal data class MultiplierSelection(
    val multiplierToApply: Multiplier,
    val multipliedRecipeAmounts: ImmutableMap<Long, Amount?>,
    val onSelect: (Multiplier) -> Unit,
)

@Composable
internal fun SessionRecipeEditorForm(
    editor: SessionRecipeEditorUiState,
    multiplierSelection: MultiplierSelection?,
    actions: SessionRecipeEditorActions,
    modifier: Modifier,
) {
    var focusedNameKey by remember { mutableStateOf<Long?>(null) }

    SessionRecipeEditorForm(
        editor = editor,
        multiplierSelection = multiplierSelection,
        focusedNameKey = { focusedNameKey },
        onNameFocusChange = { key, focused ->
            focusedNameKey = if (focused) key else focusedNameKey.takeUnless { it == key }
        },
        actions = actions,
        modifier = modifier,
    )
}

@Composable
private fun SessionRecipeEditorForm(
    editor: SessionRecipeEditorUiState,
    multiplierSelection: MultiplierSelection?,
    focusedNameKey: () -> Long?,
    onNameFocusChange: (Long, Boolean) -> Unit,
    actions: SessionRecipeEditorActions,
    modifier: Modifier,
) {
    var focusedQuantityKey by remember { mutableStateOf<String?>(null) }
    val isEditable = editor.saveStatus != SaveStatus.Saving
    val extraKeysRequiringName = editor.extraIngredientKeysRequiringName
    val shownFoundItems = editor.shownFoundItems
    val addedIngredientFocus = rememberAddedIngredientFocus(editor.form.extraIngredients, focusedNameKey)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = addedIngredientFocus.listState,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (editor.saveStatus == SaveStatus.Failed) {
            item { SaveFailedMessage(stringResource(Res.string.session_recipe_editor_add_failed)) }
        }
        item {
            Text(
                editor.form.recipeName.value,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        if (multiplierSelection != null) {
            item {
                MultiplierSelector(
                    selected = multiplierSelection.multiplierToApply,
                    enabled = isEditable,
                    onSelect = multiplierSelection.onSelect,
                )
            }
        }
        item { SectionTitle(stringResource(Res.string.session_recipe_editor_recipe_ingredients)) }
        items(editor.form.recipeIngredients, key = { "recipe-${it.key}" }) { row ->
            val quantityKey = "recipe-${row.key}"
            RecipeIngredientRow(
                row = row,
                multiplierSelection = multiplierSelection,
                isQuantityFocused = focusedQuantityKey == quantityKey,
                isEditable = isEditable,
                onQuantityFocusChange = { focused ->
                    focusedQuantityKey = if (focused) quantityKey else focusedQuantityKey.takeUnless { it == quantityKey }
                },
                actions = actions,
            )
        }
        item {
            SectionTitle(
                stringResource(Res.string.session_recipe_editor_extra_ingredients),
                modifier = Modifier.padding(top = 16.dp),
            )
        }
        if (multiplierSelection != null) {
            item {
                Text(
                    stringResource(Res.string.session_recipe_editor_extra_ingredients_not_multiplied),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
        items(editor.form.extraIngredients.rows, key = { "extra-${it.key}" }) { row ->
            val quantityKey = "extra-${row.key}"
            IngredientRow(
                ingredient = row.ingredient,
                isNameRequired = row.key in extraKeysRequiringName,
                foundItems = if (focusedNameKey() == row.key && shownFoundItems?.query?.ingredientKey == row.key) {
                    shownFoundItems.items.take(MAX_SHOWN_FOUND_ITEMS).toImmutableList()
                } else {
                    persistentListOf()
                },
                isQuantityFocused = focusedQuantityKey == quantityKey,
                isEditable = isEditable,
                onNameFocusChange = { focused -> onNameFocusChange(row.key, focused) },
                onQuantityFocusChange = { focused ->
                    focusedQuantityKey = if (focused) quantityKey else focusedQuantityKey.takeUnless { it == quantityKey }
                },
                onNameChange = { actions.changeExtraIngredientName(row.key, it) },
                onItemSelect = { actions.selectExtraItem(row.key, it) },
                onQuantityChange = { actions.changeExtraIngredientQuantity(row.key, it) },
                onFractionSlash = { actions.insertExtraIngredientFractionSlash(row.key) },
                onUnitChange = { actions.changeExtraIngredientUnit(row.key, it) },
                onRemove = { actions.removeExtraIngredient(row.key) },
                modifier = addedIngredientFocus.rowModifier(row.key),
                nameModifier = addedIngredientFocus.nameModifier(row.key),
            )
        }
        item(key = ADD_INGREDIENT_BUTTON_KEY) {
            TextButton(
                onClick = { addedIngredientFocus.focusNameAddedBy(actions::addExtraIngredient) },
                enabled = isEditable,
                modifier = Modifier.padding(horizontal = 8.dp).padding(bottom = 16.dp),
            ) {
                Text(stringResource(Res.string.recipe_editor_add_ingredient))
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = modifier.padding(horizontal = 20.dp))
}

@Composable
private fun MultiplierSelector(selected: Multiplier, enabled: Boolean, onSelect: (Multiplier) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Text(stringResource(Res.string.session_recipe_editor_multiplier), style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MultiplierChoices.ALL.forEach { multiplier ->
                FilterChip(
                    selected = multiplier == selected,
                    onClick = { onSelect(multiplier) },
                    enabled = enabled,
                    label = { Text(stringResource(Res.string.session_recipe_editor_multiplier_choice, multiplier.text())) },
                )
            }
        }
    }
}

@Composable
private fun RecipeIngredientRow(
    row: RecipeIngredientForm,
    multiplierSelection: MultiplierSelection?,
    isQuantityFocused: Boolean,
    isEditable: Boolean,
    onQuantityFocusChange: (Boolean) -> Unit,
    actions: SessionRecipeEditorActions,
) {
    val multipliedAmountHeight = with(LocalDensity.current) { MULTIPLIED_AMOUNT_HEIGHT.toDp() }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = row.isExcluded,
                    enabled = isEditable,
                    role = Role.Checkbox,
                    onValueChange = { actions.changeExcluded(row.key, it) },
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(row.item.displayName.value, modifier = Modifier.weight(1f))
            Text(stringResource(Res.string.session_recipe_editor_excluded))
            Checkbox(checked = row.isExcluded, onCheckedChange = null, enabled = isEditable)
        }
        IngredientAmountFields(
            quantity = row.quantity,
            unit = row.unit,
            isQuantityFocused = isQuantityFocused,
            isEditable = isEditable,
            onQuantityFocusChange = onQuantityFocusChange,
            onQuantityChange = { actions.changeRecipeIngredientQuantity(row.key, it) },
            onFractionSlash = { actions.insertRecipeIngredientFractionSlash(row.key) },
            onUnitChange = { actions.changeRecipeIngredientUnit(row.key, it) },
        )
        if (multiplierSelection != null && row.key in multiplierSelection.multipliedRecipeAmounts) {
            Box(Modifier.heightIn(min = multipliedAmountHeight), contentAlignment = Alignment.CenterStart) {
                MultipliedAmount(
                    multiplier = multiplierSelection.multiplierToApply,
                    multipliedAmount = multiplierSelection.multipliedRecipeAmounts[row.key],
                    isVisible = !row.isExcluded,
                )
            }
        }
    }
}

@Composable
private fun MultipliedAmount(multiplier: Multiplier, multipliedAmount: Amount?, isVisible: Boolean) {
    val multiplierText = multiplier.text()
    val multipliedAmountText = multipliedAmount?.let { amountText(it) }
    val spokenText = if (multipliedAmountText != null) {
        stringResource(Res.string.session_recipe_editor_multiplied_amount_spoken, multiplierText, multipliedAmountText)
    } else {
        stringResource(Res.string.session_recipe_editor_multiplier_choice, multiplierText)
    }

    Row(
        // 見せないときに部品ごと外すと、折り返した分の高さが消えて下の行が動くので、置いたまま透明にする。
        modifier = Modifier
            .alpha(if (isVisible) 1f else 0f)
            .clearAndSetSemantics { if (isVisible) contentDescription = spokenText },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            stringResource(Res.string.session_recipe_editor_times_multiplier, multiplierText),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
        if (multipliedAmountText != null) {
            Text(
                stringResource(Res.string.session_recipe_editor_multiplied_amount, multipliedAmountText),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

private val MULTIPLIED_AMOUNT_HEIGHT = 32.sp

private val previewForm: SessionRecipeForm get() = previewFormOf(porkName = "豚ひき肉")

private fun previewFormOf(porkName: String): SessionRecipeForm {
    fun notBlank(raw: String) = checkNotNull(NotBlankString.of(raw)) { "空白でない名前を渡している" }
    val tofu = Item(ItemId("item-tofu"), notBlank("豆腐"))
    val pork = Item(ItemId("item-pork"), notBlank(porkName))
    val onePiece = Amount(checkNotNull(Quantity.of(1)) { "1 は数量になる" }, QuantityNotation.DECIMAL, AmountUnit.PIECE)
    val porkGrams = Amount(checkNotNull(Quantity.of(200)) { "200 は数量になる" }, QuantityNotation.DECIMAL, AmountUnit.GRAM)
    return SessionRecipeForm.of(
        GetRecipeResult.Found(
            recipe = Recipe(
                id = RecipeId("recipe-1"),
                createdAt = Instant.parse("2026-10-04T10:00:00Z"),
                name = notBlank("麻婆豆腐"),
                status = RecipeStatus.READY,
                photoRef = null,
                memo = null,
                ingredients = persistentListOf(RecipeIngredient(tofu.id, onePiece), RecipeIngredient(pork.id, porkGrams)),
            ),
            ingredients = persistentListOf(
                RecipeIngredientWithItem(tofu, onePiece),
                RecipeIngredientWithItem(pork, porkGrams),
            ),
        ),
    )
}

@Preview
@Composable
private fun AddRecipeToShoppingSessionScreenEditingPreview() {
    val editor = SessionRecipeEditorUiState.startingWith(previewForm)
    val editing = AddRecipeToShoppingSessionUiState.Editing(editor, MultiplierSelectionState.startingWith())
    ScreenPreview {
        AddRecipeToShoppingSessionScreen(editing, PreviewSessionRecipeEditorActions, onSelectMultiplier = {}, onRetry = {})
    }
}

@Preview
@Composable
private fun AddRecipeToShoppingSessionScreenMultipliedPreview() {
    val twice = checkNotNull(Multiplier.of(2)) { "2 は倍率になる" }
    val editor = SessionRecipeEditorUiState.startingWith(previewForm).withFormChanged {
        it.withRecipeIngredientChanged(0) { row -> row.withExcluded(true) }
            .withExtraIngredientAdded()
            .withExtraIngredientChanged(0) { extra -> extra.withName("長ねぎ").withQuantity(TextFieldValue("1")).withUnit(AmountUnit.PIECE) }
    }
    val editing = AddRecipeToShoppingSessionUiState.Editing(editor, MultiplierSelectionState.startingWith())
        .withMultiplierSelected(twice)
    ScreenPreview {
        AddRecipeToShoppingSessionScreen(editing, PreviewSessionRecipeEditorActions, onSelectMultiplier = {}, onRetry = {})
    }
}

@Preview
@Composable
private fun AddRecipeToShoppingSessionScreenRoundedAndUnspecifiedPreview() {
    val quarter = checkNotNull(Multiplier.of(1, 4)) { "1/4 は倍率になる" }
    val form = previewFormOf(porkName = "国産豚ひき肉（赤身多め・ジャンボパックを小分けにして冷凍したもの）")
        .withRecipeIngredientChanged(0) { it.withQuantity(TextFieldValue("")) }
        .withRecipeIngredientChanged(1) { it.withQuantity(TextFieldValue("0.125")) }
    val editing = AddRecipeToShoppingSessionUiState.Editing(SessionRecipeEditorUiState.startingWith(form), MultiplierSelectionState.startingWith())
        .withMultiplierSelected(quarter)
    ScreenPreview {
        AddRecipeToShoppingSessionScreen(editing, PreviewSessionRecipeEditorActions, onSelectMultiplier = {}, onRetry = {})
    }
}

@Preview
@Composable
private fun SessionRecipeEditorFormItemCandidatesPreview() {
    val typing = SessionRecipeEditorUiState.startingWith(previewForm)
        .withFormChanged { it.withExtraIngredientAdded() }
        .withExtraIngredientNameChanged(key = 0, name = "豚")
    val query = checkNotNull(typing.itemQuery) { "材料の名前を打ったら、候補を探すはず" }
    val items = listOf("豚こま肉", "豚バラ肉", "豚ひき肉").mapIndexedNotNull { index, name ->
        NotBlankString.of(name)?.let { Item(ItemId("item-$index"), it) }
    }
    ScreenPreview {
        SessionRecipeEditorForm(
            editor = typing.copy(foundItems = FoundItems(query, items.toImmutableList())),
            multiplierSelection = MultiplierSelection(MultiplierChoices.DEFAULT, multipliedRecipeAmounts = persistentMapOf(), onSelect = {}),
            focusedNameKey = { query.ingredientKey },
            onNameFocusChange = { _, _ -> },
            actions = PreviewSessionRecipeEditorActions,
            modifier = Modifier,
        )
    }
}

@Preview
@Composable
private fun AddRecipeToShoppingSessionScreenNameRequiredPreview() {
    val typed = SessionRecipeEditorUiState.startingWith(previewForm).withFormChanged {
        it.withExtraIngredientAdded().withExtraIngredientChanged(0) { ingredient -> ingredient.withQuantity(TextFieldValue("1")) }
    }
    val rejected = checkNotNull(typed.saveRequested()?.saveRejected()) { "保存中でなければ、保存を始められるはず" }
    val editing = AddRecipeToShoppingSessionUiState.Editing(rejected, MultiplierSelectionState.startingWith())
    ScreenPreview {
        AddRecipeToShoppingSessionScreen(editing, PreviewSessionRecipeEditorActions, onSelectMultiplier = {}, onRetry = {})
    }
}

@Preview
@Composable
private fun AddRecipeToShoppingSessionScreenFailedPreview() {
    val failed = checkNotNull(SessionRecipeEditorUiState.startingWith(previewForm).saveRequested()?.saveFailed()) { "保存中でなければ、保存を始められるはず" }
    val editing = AddRecipeToShoppingSessionUiState.Editing(failed, MultiplierSelectionState.startingWith())
    ScreenPreview {
        AddRecipeToShoppingSessionScreen(editing, PreviewSessionRecipeEditorActions, onSelectMultiplier = {}, onRetry = {})
    }
}

@Preview
@Composable
private fun AddRecipeToShoppingSessionScreenConfirmingDiscardPreview() {
    val twice = checkNotNull(Multiplier.of(2)) { "2 は倍率になる" }
    val changed = AddRecipeToShoppingSessionUiState.Editing(
        editor = SessionRecipeEditorUiState.startingWith(previewForm),
        multiplier = MultiplierSelectionState.startingWith(),
    ).withMultiplierSelected(twice)
    val confirming = checkNotNull(changed.closeRequested() as? AddRecipeToShoppingSessionUiState.Editing) { "変更があるときは、閉じる前に確認するはず" }
    ScreenPreview {
        AddRecipeToShoppingSessionScreen(confirming, PreviewSessionRecipeEditorActions, onSelectMultiplier = {}, onRetry = {})
    }
}

@Preview
@Composable
private fun AddRecipeToShoppingSessionScreenLoadFailedPreview() {
    ScreenPreview {
        AddRecipeToShoppingSessionScreen(AddRecipeToShoppingSessionUiState.LoadFailed, PreviewSessionRecipeEditorActions, onSelectMultiplier = {}, onRetry = {})
    }
}

@Preview
@Composable
private fun AddRecipeToShoppingSessionScreenNoLongerExistsPreview() {
    ScreenPreview {
        AddRecipeToShoppingSessionScreen(AddRecipeToShoppingSessionUiState.NoLongerExists, PreviewSessionRecipeEditorActions, onSelectMultiplier = {}, onRetry = {})
    }
}

private object PreviewSessionRecipeEditorActions : SessionRecipeEditorActions {
    override fun changeRecipeIngredientQuantity(key: Long, quantity: TextFieldValue) = Unit
    override fun insertRecipeIngredientFractionSlash(key: Long) = Unit
    override fun changeRecipeIngredientUnit(key: Long, unit: AmountUnit?) = Unit
    override fun changeExcluded(key: Long, isExcluded: Boolean) = Unit
    override fun changeExtraIngredientName(key: Long, name: String) = Unit
    override fun selectExtraItem(key: Long, item: Item) = Unit
    override fun changeExtraIngredientQuantity(key: Long, quantity: TextFieldValue) = Unit
    override fun insertExtraIngredientFractionSlash(key: Long) = Unit
    override fun changeExtraIngredientUnit(key: Long, unit: AmountUnit?) = Unit
    override fun addExtraIngredient() = Unit
    override fun removeExtraIngredient(key: Long) = Unit
    override fun save() = Unit
    override fun requestClose() = Unit
    override fun discard() = Unit
    override fun keepEditing() = Unit
}
