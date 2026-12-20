package com.example.recipedeck.ui.shopping

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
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
import com.example.recipedeck.ui.LoadFailedContent
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.amount.text
import com.example.recipedeck.ui.navigation.ModalBackHandler
import com.example.recipedeck.ui.navigation.ModalCloseButton
import com.example.recipedeck.ui.recipe.IngredientAmountFields
import com.example.recipedeck.ui.recipe.IngredientRow
import com.example.recipedeck.ui.recipe.SaveFailedMessage
import com.example.recipedeck.ui.recipe.SaveStatus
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
import com.example.recipedeck.ui.resources.session_recipe_editor_multiplier
import com.example.recipedeck.ui.resources.session_recipe_editor_multiplier_choice
import com.example.recipedeck.ui.resources.session_recipe_editor_recipe_ingredients
import com.example.recipedeck.ui.resources.session_recipe_editor_times_multiplier
import com.example.recipedeck.ui.resources.session_recipe_editor_title
import com.example.recipedeck.usecase.recipe.ObserveRecipeResult
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.stringResource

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
    AddRecipeToShoppingSessionScreen(
        uiState = uiState,
        actions = viewModel,
        onSelectMultiplier = viewModel::selectMultiplier,
        onRetry = viewModel::retry,
        modifier = modifier,
    )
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
        AddRecipeToShoppingSessionUiState.Loading, AddRecipeToShoppingSessionUiState.Closed ->
            AddRecipeToShoppingSessionFrame(actions, modifier) { contentModifier ->
                CenteredContent(contentModifier) { CircularProgressIndicator() }
            }
        AddRecipeToShoppingSessionUiState.LoadFailed -> AddRecipeToShoppingSessionFrame(actions, modifier) { contentModifier ->
            LoadFailedContent(stringResource(Res.string.recipe_load_failed), onRetry, contentModifier)
        }
        AddRecipeToShoppingSessionUiState.NoLongerExists -> AddRecipeToShoppingSessionFrame(actions, modifier) { contentModifier ->
            CenteredContent(contentModifier) { Text(stringResource(Res.string.recipe_no_longer_exists)) }
        }
        is AddRecipeToShoppingSessionUiState.Editing -> AddRecipeToShoppingSessionEditorContent(uiState.editorWithMultiplier, actions, onSelectMultiplier, modifier)
    }
}

@Composable
private fun AddRecipeToShoppingSessionEditorContent(
    editorWithMultiplier: SessionRecipeEditorWithMultiplier,
    actions: SessionRecipeEditorActions,
    onSelectMultiplier: (Multiplier) -> Unit,
    modifier: Modifier,
) {
    val editor = editorWithMultiplier.editor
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
            multiplierSelection = MultiplierSelection(editorWithMultiplier.multiplierToApply, onSelectMultiplier),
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
    ModalBackHandler(onCloseRequest = actions::requestClose)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(Res.string.session_recipe_editor_title)) },
                navigationIcon = { ModalCloseButton(onCloseRequest = actions::requestClose, enabled = isCloseEnabled) },
                actions = topBarActions,
            )
        },
    ) { innerPadding -> content(Modifier.padding(innerPadding)) }
}

@Composable
internal fun SessionRecipeDiscardDialog(actions: SessionRecipeEditorActions) {
    AlertDialog(
        onDismissRequest = actions::keepEditing,
        title = { Text(stringResource(Res.string.session_recipe_editor_discard_title)) },
        confirmButton = { TextButton(onClick = actions::discard) { Text(stringResource(Res.string.recipe_editor_discard)) } },
        dismissButton = { TextButton(onClick = actions::keepEditing) { Text(stringResource(Res.string.recipe_editor_keep_editing)) } },
    )
}

internal data class MultiplierSelection(
    val multiplierToApply: Multiplier,
    val onSelect: (Multiplier) -> Unit,
)

@Composable
internal fun SessionRecipeEditorForm(
    editor: SessionRecipeEditorUiState,
    multiplierSelection: MultiplierSelection?,
    actions: SessionRecipeEditorActions,
    modifier: Modifier,
) {
    var focusedQuantityKey by remember { mutableStateOf<String?>(null) }
    var focusedNameKey by remember { mutableStateOf<Long?>(null) }
    val isEditable = editor.saveStatus != SaveStatus.Saving
    val extraKeysRequiringName = editor.extraIngredientKeysRequiringName
    val shownFoundItems = editor.shownFoundItems
    val multiplier = multiplierSelection?.multiplierToApply

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (editor.saveStatus == SaveStatus.Failed) {
            item { SaveFailedMessage(stringResource(Res.string.session_recipe_editor_add_failed)) }
        }
        item {
            Text(
                editor.form.recipeName,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp),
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
                multiplier = multiplier,
                isQuantityFocused = focusedQuantityKey == quantityKey,
                isEditable = isEditable,
                onQuantityFocusChange = { focused ->
                    focusedQuantityKey = if (focused) quantityKey else focusedQuantityKey.takeUnless { it == quantityKey }
                },
                actions = actions,
            )
        }
        item { SectionTitle(stringResource(Res.string.session_recipe_editor_extra_ingredients)) }
        if (multiplier != null) {
            item {
                Text(
                    stringResource(Res.string.session_recipe_editor_extra_ingredients_not_multiplied),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        items(editor.form.extraIngredients.rows, key = { "extra-${it.key}" }) { row ->
            val quantityKey = "extra-${row.key}"
            IngredientRow(
                ingredient = row.ingredient,
                isNameRequired = row.key in extraKeysRequiringName,
                foundItems = if (focusedNameKey == row.key && shownFoundItems?.query?.ingredientKey == row.key) {
                    shownFoundItems.items.take(MAX_SHOWN_FOUND_ITEMS).toImmutableList()
                } else {
                    persistentListOf()
                },
                isQuantityFocused = focusedQuantityKey == quantityKey,
                isEditable = isEditable,
                onNameFocusChange = { focused ->
                    focusedNameKey = if (focused) row.key else focusedNameKey.takeUnless { it == row.key }
                },
                onQuantityFocusChange = { focused ->
                    focusedQuantityKey = if (focused) quantityKey else focusedQuantityKey.takeUnless { it == quantityKey }
                },
                onNameChange = { actions.changeExtraIngredientName(row.key, it) },
                onItemSelect = { actions.selectExtraItem(row.key, it) },
                onQuantityChange = { actions.changeExtraIngredientQuantity(row.key, it) },
                onFractionSlash = { actions.insertExtraIngredientFractionSlash(row.key) },
                onUnitChange = { actions.changeExtraIngredientUnit(row.key, it) },
                onRemove = { actions.removeExtraIngredient(row.key) },
            )
        }
        item {
            TextButton(onClick = actions::addExtraIngredient, enabled = isEditable, modifier = Modifier.padding(horizontal = 8.dp).padding(bottom = 16.dp)) {
                Text(stringResource(Res.string.recipe_editor_add_ingredient))
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp))
}

@Composable
private fun MultiplierSelector(selected: Multiplier, enabled: Boolean, onSelect: (Multiplier) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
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
    multiplier: Multiplier?,
    isQuantityFocused: Boolean,
    isEditable: Boolean,
    onQuantityFocusChange: (Boolean) -> Unit,
    actions: SessionRecipeEditorActions,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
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
            Text(row.ingredient.name, modifier = Modifier.weight(1f))
            Text(stringResource(Res.string.session_recipe_editor_excluded))
            Checkbox(checked = row.isExcluded, onCheckedChange = null, enabled = isEditable)
        }
        IngredientAmountFields(
            quantity = row.ingredient.quantity,
            unit = row.ingredient.unit,
            isQuantityFocused = isQuantityFocused,
            isEditable = isEditable,
            onQuantityFocusChange = onQuantityFocusChange,
            onQuantityChange = { actions.changeRecipeIngredientQuantity(row.key, it) },
            onFractionSlash = { actions.insertRecipeIngredientFractionSlash(row.key) },
            onUnitChange = { actions.changeRecipeIngredientUnit(row.key, it) },
        ) {
            if (multiplier != null) Text(stringResource(Res.string.session_recipe_editor_times_multiplier, multiplier.text()))
        }
    }
}

private const val MAX_SHOWN_FOUND_ITEMS = 5

private val previewForm: SessionRecipeForm
    get() {
        fun notBlank(raw: String) = checkNotNull(NotBlankString.of(raw)) { "空白でない名前を渡している" }
        val tofu = Item(ItemId("item-tofu"), notBlank("豆腐"))
        val pork = Item(ItemId("item-pork"), notBlank("豚ひき肉"))
        val onePiece = Amount(checkNotNull(Quantity.of(1)) { "1 は数量になる" }, QuantityNotation.DECIMAL, AmountUnit.PIECE)
        val porkGrams = Amount(checkNotNull(Quantity.of(200)) { "200 は数量になる" }, QuantityNotation.DECIMAL, AmountUnit.GRAM)
        return SessionRecipeForm.of(
            ObserveRecipeResult.Found(
                recipe = Recipe(
                    id = RecipeId("recipe-1"),
                    name = notBlank("麻婆豆腐"),
                    status = RecipeStatus.READY,
                    photoRef = null,
                    memo = null,
                    ingredients = persistentListOf(RecipeIngredient(tofu.id, onePiece), RecipeIngredient(pork.id, porkGrams)),
                ),
                ingredients = persistentListOf(
                    ObserveRecipeResult.Found.Ingredient(tofu, onePiece),
                    ObserveRecipeResult.Found.Ingredient(pork, porkGrams),
                ),
            ),
        )
    }

@Preview
@Composable
private fun AddRecipeToShoppingSessionScreenEditingPreview() {
    val twice = checkNotNull(Multiplier.of(2)) { "2 は倍率になる" }
    val editorWithMultiplier = SessionRecipeEditorWithMultiplier.startingWith(previewForm)
        .withMultiplierSelected(twice)
        .withEditorChanged { editor ->
            editor.withFormChanged { it.withRecipeIngredientChanged(0) { row -> row.withExcluded(true) }.withExtraIngredientAdded() }
        }
    ScreenPreview {
        AddRecipeToShoppingSessionScreen(
            AddRecipeToShoppingSessionUiState.Editing(editorWithMultiplier),
            PreviewSessionRecipeEditorActions,
            onSelectMultiplier = {},
            onRetry = {},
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
    val editorWithMultiplier = SessionRecipeEditorWithMultiplier.startingWith(previewForm).withEditorChanged { rejected }
    ScreenPreview {
        AddRecipeToShoppingSessionScreen(
            AddRecipeToShoppingSessionUiState.Editing(editorWithMultiplier),
            PreviewSessionRecipeEditorActions,
            onSelectMultiplier = {},
            onRetry = {},
        )
    }
}

@Preview
@Composable
private fun AddRecipeToShoppingSessionScreenFailedPreview() {
    val failed = checkNotNull(SessionRecipeEditorUiState.startingWith(previewForm).saveRequested()?.saveFailed()) { "保存中でなければ、保存を始められるはず" }
    val editorWithMultiplier = SessionRecipeEditorWithMultiplier.startingWith(previewForm).withEditorChanged { failed }
    ScreenPreview {
        AddRecipeToShoppingSessionScreen(
            AddRecipeToShoppingSessionUiState.Editing(editorWithMultiplier),
            PreviewSessionRecipeEditorActions,
            onSelectMultiplier = {},
            onRetry = {},
        )
    }
}

@Preview
@Composable
private fun AddRecipeToShoppingSessionScreenConfirmingDiscardPreview() {
    val twice = checkNotNull(Multiplier.of(2)) { "2 は倍率になる" }
    val changed = SessionRecipeEditorWithMultiplier.startingWith(previewForm).withMultiplierSelected(twice)
    val confirming = checkNotNull((changed.closeRequested() as? SessionRecipeEditorOutcome.Continue)?.editor) { "変更があるときは、閉じる前に確認するはず" }
    ScreenPreview {
        AddRecipeToShoppingSessionScreen(
            AddRecipeToShoppingSessionUiState.Editing(confirming),
            PreviewSessionRecipeEditorActions,
            onSelectMultiplier = {},
            onRetry = {},
        )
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
