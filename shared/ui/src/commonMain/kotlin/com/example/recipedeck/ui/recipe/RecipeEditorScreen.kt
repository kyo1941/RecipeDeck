package com.example.recipedeck.ui.recipe

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.recipedeck.domain.NotBlankString
import com.example.recipedeck.domain.amount.AmountUnit
import com.example.recipedeck.domain.item.Item
import com.example.recipedeck.domain.item.ItemId
import com.example.recipedeck.ui.CenteredContent
import com.example.recipedeck.ui.ConfirmationDialog
import com.example.recipedeck.ui.ConfirmationMeaning
import com.example.recipedeck.ui.LoadFailedContent
import com.example.recipedeck.ui.ScreenPreview
import com.example.recipedeck.ui.ShownUiState
import com.example.recipedeck.ui.amount.unitText
import com.example.recipedeck.ui.navigation.CloseBackHandler
import com.example.recipedeck.ui.navigation.CloseButton
import com.example.recipedeck.ui.resources.Res
import com.example.recipedeck.ui.resources.leftover_edit
import com.example.recipedeck.ui.resources.leftover_reflect
import com.example.recipedeck.ui.resources.recipe_editor_add_ingredient
import com.example.recipedeck.ui.resources.recipe_editor_discard
import com.example.recipedeck.ui.resources.recipe_editor_discard_title
import com.example.recipedeck.ui.resources.recipe_editor_draft
import com.example.recipedeck.ui.resources.recipe_editor_fraction_slash
import com.example.recipedeck.ui.resources.recipe_editor_ingredient_name
import com.example.recipedeck.ui.resources.recipe_editor_ingredient_name_required
import com.example.recipedeck.ui.resources.recipe_editor_ingredients
import com.example.recipedeck.ui.resources.recipe_editor_keep_editing
import com.example.recipedeck.ui.resources.recipe_editor_memo
import com.example.recipedeck.ui.resources.recipe_editor_name
import com.example.recipedeck.ui.resources.recipe_editor_name_required
import com.example.recipedeck.ui.resources.recipe_editor_quantity
import com.example.recipedeck.ui.resources.recipe_editor_remove_ingredient
import com.example.recipedeck.ui.resources.recipe_editor_save
import com.example.recipedeck.ui.resources.recipe_editor_save_failed
import com.example.recipedeck.ui.resources.recipe_editor_title_create
import com.example.recipedeck.ui.resources.recipe_editor_title_edit
import com.example.recipedeck.ui.resources.recipe_editor_unit_none
import com.example.recipedeck.ui.resources.recipe_load_failed
import com.example.recipedeck.ui.resources.recipe_no_longer_exists
import com.example.recipedeck.ui.resources.storage_shortage_hint
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.stringResource

@Composable
fun CreateRecipeScreenHolder(viewModel: CreateRecipeViewModel, onClosed: () -> Unit, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState) {
        if (uiState == CreateRecipeUiState.Closed) onClosed()
    }
    ShownUiState(uiState, closed = CreateRecipeUiState.Closed) { shownUiState ->
        CreateRecipeScreen(shownUiState, actions = viewModel, modifier = modifier)
    }
}

@Composable
fun CreateRecipeScreen(uiState: CreateRecipeUiState, actions: RecipeEditorActions, modifier: Modifier = Modifier) {
    val title = stringResource(Res.string.recipe_editor_title_create)

    when (uiState) {
        CreateRecipeUiState.Closed -> Unit
        CreateRecipeUiState.Loading -> RecipeEditorFrame(title, actions, modifier) { contentModifier ->
            CenteredContent(contentModifier) { CircularProgressIndicator() }
        }
        is CreateRecipeUiState.Editing -> RecipeEditorContent(title, uiState.editor, actions, modifier)
    }
}

@Composable
fun EditRecipeScreenHolder(viewModel: EditRecipeViewModel, onClosed: () -> Unit, modifier: Modifier = Modifier) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(uiState) {
        if (uiState == EditRecipeUiState.Closed) onClosed()
    }
    ShownUiState(uiState, closed = EditRecipeUiState.Closed) { shownUiState ->
        EditRecipeScreen(shownUiState, actions = viewModel, onRetry = viewModel::retry, modifier = modifier)
    }
}

@Composable
fun EditRecipeScreen(uiState: EditRecipeUiState, actions: RecipeEditorActions, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val title = stringResource(Res.string.recipe_editor_title_edit)

    when (uiState) {
        EditRecipeUiState.Closed -> Unit
        EditRecipeUiState.Loading -> RecipeEditorFrame(title, actions, modifier) { contentModifier ->
            CenteredContent(contentModifier) { CircularProgressIndicator() }
        }
        EditRecipeUiState.LoadFailed -> RecipeEditorFrame(title, actions, modifier) { contentModifier ->
            LoadFailedContent(stringResource(Res.string.recipe_load_failed), onRetry, contentModifier)
        }
        EditRecipeUiState.NoLongerExists -> RecipeEditorFrame(title, actions, modifier) { contentModifier ->
            CenteredContent(contentModifier) { Text(stringResource(Res.string.recipe_no_longer_exists)) }
        }
        is EditRecipeUiState.Editing -> RecipeEditorContent(title, uiState.editor, actions, modifier)
    }
}

@Composable
private fun RecipeEditorContent(title: String, editor: RecipeEditorUiState, actions: RecipeEditorActions, modifier: Modifier) {
    val isSaving = editor.saveStatus == SaveStatus.Saving

    RecipeEditorFrame(
        title = title,
        actions = actions,
        modifier = modifier,
        isCloseEnabled = !isSaving,
        topBarActions = {
            TextButton(onClick = actions::save, enabled = !isSaving) {
                Text(stringResource(Res.string.recipe_editor_save))
            }
        },
    ) { contentModifier -> RecipeEditorForm(editor, actions, contentModifier) }

    if (editor.isConfirmingDiscard) {
        ConfirmationDialog(
            title = stringResource(Res.string.recipe_editor_discard_title),
            confirmLabel = stringResource(Res.string.recipe_editor_discard),
            cancelLabel = stringResource(Res.string.recipe_editor_keep_editing),
            confirmMeaning = ConfirmationMeaning.NEGATIVE,
            onConfirm = actions::discard,
            onCancel = actions::keepEditing,
        )
    }
}

@Composable
private fun RecipeEditorFrame(
    title: String,
    actions: RecipeEditorActions,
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
                title = { Text(title) },
                navigationIcon = { CloseButton(onCloseRequest = actions::requestClose, enabled = isCloseEnabled) },
                actions = topBarActions,
            )
        },
    ) { innerPadding -> content(Modifier.padding(innerPadding)) }
}

@Composable
private fun RecipeEditorForm(editor: RecipeEditorUiState, actions: RecipeEditorActions, modifier: Modifier) {
    var focusedQuantityKey by remember { mutableStateOf<Long?>(null) }
    var focusedNameKey by remember { mutableStateOf<Long?>(null) }
    val isEditable = editor.saveStatus != SaveStatus.Saving
    val ingredientKeysRequiringName = editor.ingredientKeysRequiringName
    val shownFoundItems = editor.shownFoundItems

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (editor.offeredLeftover != null) {
            item {
                LeftoverEditBanner(
                    message = stringResource(Res.string.leftover_edit),
                    useLabel = stringResource(Res.string.leftover_reflect),
                    onUse = actions::reflectLeftover,
                    onDiscard = actions::discardLeftover,
                    enabled = isEditable,
                )
            }
        }
        if (editor.saveStatus == SaveStatus.Failed) {
            item { SaveFailedMessage() }
        }
        item {
            OutlinedTextField(
                value = editor.form.name,
                onValueChange = { actions.changeName(it) },
                enabled = isEditable,
                label = { Text(stringResource(Res.string.recipe_editor_name)) },
                isError = editor.isNameRequired,
                supportingText = if (editor.isNameRequired) {
                    { Text(stringResource(Res.string.recipe_editor_name_required)) }
                } else {
                    null
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(
                        value = editor.form.isDraft,
                        enabled = isEditable,
                        role = Role.Switch,
                        onValueChange = { actions.changeDraft(it) },
                    )
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(Res.string.recipe_editor_draft))
                Switch(checked = editor.form.isDraft, onCheckedChange = null, enabled = isEditable)
            }
        }
        item {
            Text(
                stringResource(Res.string.recipe_editor_ingredients),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        items(editor.form.ingredients.rows, key = { it.key }) { row ->
            IngredientRow(
                ingredient = row.ingredient,
                isNameRequired = row.key in ingredientKeysRequiringName,
                foundItems = if (focusedNameKey == row.key && shownFoundItems?.query?.ingredientKey == row.key) {
                    shownFoundItems.items.take(MAX_SHOWN_FOUND_ITEMS).toImmutableList()
                } else {
                    persistentListOf()
                },
                isQuantityFocused = focusedQuantityKey == row.key,
                isEditable = isEditable,
                onNameFocusChange = { focused ->
                    focusedNameKey = if (focused) row.key else focusedNameKey.takeUnless { it == row.key }
                },
                onQuantityFocusChange = { focused ->
                    focusedQuantityKey = if (focused) row.key else focusedQuantityKey.takeUnless { it == row.key }
                },
                onNameChange = { actions.changeIngredientName(row.key, it) },
                onItemSelect = { actions.selectItem(row.key, it) },
                onQuantityChange = { actions.changeQuantity(row.key, it) },
                onFractionSlash = { actions.insertFractionSlash(row.key) },
                onUnitChange = { actions.changeUnit(row.key, it) },
                onRemove = { actions.removeIngredient(row.key) },
            )
        }
        item {
            TextButton(onClick = { actions.addIngredient() }, enabled = isEditable, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(stringResource(Res.string.recipe_editor_add_ingredient))
            }
        }
        item {
            OutlinedTextField(
                value = editor.form.memo,
                onValueChange = { actions.changeMemo(it) },
                enabled = isEditable,
                label = { Text(stringResource(Res.string.recipe_editor_memo)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp),
            )
        }
    }
}

@Composable
internal fun SaveFailedMessage(message: String = stringResource(Res.string.recipe_editor_save_failed)) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(message, color = MaterialTheme.colorScheme.error)
        Text(stringResource(Res.string.storage_shortage_hint), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
internal fun IngredientRow(
    ingredient: IngredientForm,
    isNameRequired: Boolean,
    foundItems: ImmutableList<Item>,
    isQuantityFocused: Boolean,
    isEditable: Boolean,
    onNameFocusChange: (Boolean) -> Unit,
    onQuantityFocusChange: (Boolean) -> Unit,
    onNameChange: (String) -> Unit,
    onItemSelect: (Item) -> Unit,
    onQuantityChange: (TextFieldValue) -> Unit,
    onFractionSlash: () -> Unit,
    onUnitChange: (AmountUnit?) -> Unit,
    onRemove: () -> Unit,
    amountSuffix: @Composable () -> Unit = {},
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        IngredientNameField(
            name = ingredient.name,
            foundItems = foundItems,
            isNameRequired = isNameRequired,
            isEditable = isEditable,
            onNameChange = onNameChange,
            onItemSelect = onItemSelect,
            onFocusChange = onNameFocusChange,
        )
        IngredientAmountFields(
            quantity = ingredient.quantity,
            unit = ingredient.unit,
            isQuantityFocused = isQuantityFocused,
            isEditable = isEditable,
            onQuantityFocusChange = onQuantityFocusChange,
            onQuantityChange = onQuantityChange,
            onFractionSlash = onFractionSlash,
            onUnitChange = onUnitChange,
        ) {
            amountSuffix()
            TextButton(onClick = onRemove, enabled = isEditable) {
                Text(stringResource(Res.string.recipe_editor_remove_ingredient))
            }
        }
    }
}

@Composable
internal fun IngredientAmountFields(
    quantity: TextFieldValue,
    unit: AmountUnit?,
    isQuantityFocused: Boolean,
    isEditable: Boolean,
    onQuantityFocusChange: (Boolean) -> Unit,
    onQuantityChange: (TextFieldValue) -> Unit,
    onFractionSlash: () -> Unit,
    onUnitChange: (AmountUnit?) -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = quantity,
            onValueChange = onQuantityChange,
            enabled = isEditable,
            label = { Text(stringResource(Res.string.recipe_editor_quantity)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            singleLine = true,
            modifier = Modifier.weight(1f).onFocusChanged { onQuantityFocusChange(it.isFocused) },
        )
        if (isQuantityFocused) {
            TextButton(onClick = onFractionSlash, enabled = isEditable) {
                Text(stringResource(Res.string.recipe_editor_fraction_slash))
            }
        }
        UnitSelector(unit = unit, enabled = isEditable, onUnitChange = onUnitChange)
        trailing()
    }
}

@Composable
private fun IngredientNameField(
    name: String,
    foundItems: ImmutableList<Item>,
    isNameRequired: Boolean,
    isEditable: Boolean,
    onNameChange: (String) -> Unit,
    onItemSelect: (Item) -> Unit,
    onFocusChange: (Boolean) -> Unit,
) {
    Column {
        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            enabled = isEditable,
            label = { Text(stringResource(Res.string.recipe_editor_ingredient_name)) },
            isError = isNameRequired,
            supportingText = if (isNameRequired) {
                { Text(stringResource(Res.string.recipe_editor_ingredient_name_required)) }
            } else {
                null
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth().onFocusChanged { onFocusChange(it.isFocused) },
        )
        // ドロップダウンで重ねると直下の数量欄を覆って誤タップするため、欄の下に並べる。
        if (foundItems.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(FOUND_ITEMS_BAND_HEIGHT).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                foundItems.forEach { item ->
                    SuggestionChip(onClick = { onItemSelect(item) }, label = { Text(item.displayName.value) })
                }
            }
        }
    }
}

@Composable
private fun UnitSelector(unit: AmountUnit?, enabled: Boolean, onUnitChange: (AmountUnit?) -> Unit) {
    var isExpanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { isExpanded = true }, enabled = enabled) { Text(unitLabel(unit)) }
        DropdownMenu(expanded = isExpanded, onDismissRequest = { isExpanded = false }) {
            (listOf(null) + AmountUnit.entries).forEach { option ->
                DropdownMenuItem(
                    text = { Text(unitLabel(option)) },
                    onClick = {
                        onUnitChange(option)
                        isExpanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun unitLabel(unit: AmountUnit?): String = unit?.let { unitText(it) } ?: stringResource(Res.string.recipe_editor_unit_none)

private const val MAX_SHOWN_FOUND_ITEMS = 5
private val FOUND_ITEMS_BAND_HEIGHT = 48.dp

@Preview
@Composable
private fun CreateRecipeScreenEmptyPreview() {
    ScreenPreview {
        CreateRecipeScreen(CreateRecipeUiState.Editing(RecipeEditorUiState.startingWith(RecipeForm.empty())), PreviewRecipeEditorActions)
    }
}

@Preview
@Composable
private fun CreateRecipeScreenRequiredPreview() {
    val form = RecipeForm.empty().copy(
        ingredients = IngredientListForm.of(listOf(IngredientForm.empty().withQuantity(TextFieldValue("1/2")))),
    )
    val rejected = checkNotNull(RecipeEditorUiState.startingWith(form).saveRequested()?.saveRejected()) { "保存中でなければ、保存を始められるはず" }
    ScreenPreview {
        CreateRecipeScreen(CreateRecipeUiState.Editing(rejected), PreviewRecipeEditorActions)
    }
}

@Preview
@Composable
private fun CreateRecipeScreenItemCandidatesPreview() {
    val typing = RecipeEditorUiState.startingWith(RecipeForm.empty().copy(name = "生姜焼き")).withIngredientNameChanged(key = 0, name = "豚")
    val query = checkNotNull(typing.itemQuery) { "材料の名前を打ったら、候補を探すはず" }
    val items = listOf("豚こま肉", "豚バラ肉", "豚ひき肉").mapIndexedNotNull { index, name ->
        NotBlankString.of(name)?.let { Item(ItemId("item-$index"), it) }
    }
    val editor = typing.copy(foundItems = FoundItems(query, items.toImmutableList()))
    ScreenPreview {
        CreateRecipeScreen(CreateRecipeUiState.Editing(editor), PreviewRecipeEditorActions)
    }
}

@Preview
@Composable
private fun CreateRecipeScreenLeftoverPreview() {
    ScreenPreview {
        val editor = RecipeEditorUiState.startingWith(RecipeForm.empty()).copy(offeredLeftover = RecipeForm.empty().copy(name = "生姜焼き"))
        CreateRecipeScreen(CreateRecipeUiState.Editing(editor), PreviewRecipeEditorActions)
    }
}

@Preview
@Composable
private fun CreateRecipeScreenSaveFailedPreview() {
    val failed = checkNotNull(RecipeEditorUiState.startingWith(RecipeForm.empty().copy(name = "生姜焼き")).saveRequested()?.saveFailed()) { "保存中でなければ、保存を始められるはず" }
    ScreenPreview {
        CreateRecipeScreen(CreateRecipeUiState.Editing(failed), PreviewRecipeEditorActions)
    }
}

@Preview
@Composable
private fun CreateRecipeScreenConfirmingDiscardPreview() {
    val editor = RecipeEditorUiState.startingWith(RecipeForm.empty()).withFormChanged { it.copy(name = "生姜焼き") }
    val confirming = checkNotNull((editor.closeRequested() as? RecipeEditorStatus.InProgress)?.editor) { "変更があるときは、閉じる前に確認するはず" }
    ScreenPreview {
        CreateRecipeScreen(CreateRecipeUiState.Editing(confirming), PreviewRecipeEditorActions)
    }
}

@Preview
@Composable
private fun EditRecipeScreenLoadFailedPreview() {
    ScreenPreview {
        EditRecipeScreen(EditRecipeUiState.LoadFailed, PreviewRecipeEditorActions, onRetry = {})
    }
}

@Preview
@Composable
private fun EditRecipeScreenNoLongerExistsPreview() {
    ScreenPreview {
        EditRecipeScreen(EditRecipeUiState.NoLongerExists, PreviewRecipeEditorActions, onRetry = {})
    }
}

@Preview
@Composable
private fun SaveFailedMessagePreview() {
    ScreenPreview {
        SaveFailedMessage()
    }
}

@Preview
@Composable
private fun IngredientRowFilledPreview() {
    IngredientRowPreview(IngredientForm.empty().withName("玉ねぎ").withQuantity(TextFieldValue("1/2")).withUnit(AmountUnit.PIECE))
}

@Preview
@Composable
private fun IngredientRowNameRequiredPreview() {
    IngredientRowPreview(IngredientForm.empty().withQuantity(TextFieldValue("200")).withUnit(AmountUnit.GRAM), isNameRequired = true)
}

@Preview
@Composable
private fun IngredientRowQuantityFocusedPreview() {
    IngredientRowPreview(IngredientForm.empty().withName("玉ねぎ").withQuantity(TextFieldValue("1")), isQuantityFocused = true)
}

@Preview
@Composable
private fun IngredientRowNotEditablePreview() {
    IngredientRowPreview(IngredientForm.empty().withName("玉ねぎ").withQuantity(TextFieldValue("1/2")).withUnit(AmountUnit.PIECE), isEditable = false)
}

@Preview
@Composable
private fun IngredientNameFieldFoundItemsPreview() {
    val items = listOf("豚こま肉", "豚バラ肉", "豚ひき肉").mapIndexedNotNull { index, name ->
        NotBlankString.of(name)?.let { Item(ItemId("item-$index"), it) }
    }
    ScreenPreview {
        IngredientNameField(
            name = "豚",
            foundItems = items.toImmutableList(),
            isNameRequired = false,
            isEditable = true,
            onNameChange = {},
            onItemSelect = {},
            onFocusChange = {},
        )
    }
}

@Composable
private fun IngredientRowPreview(
    ingredient: IngredientForm,
    isNameRequired: Boolean = false,
    isQuantityFocused: Boolean = false,
    isEditable: Boolean = true,
) {
    ScreenPreview {
        IngredientRow(
            ingredient = ingredient,
            isNameRequired = isNameRequired,
            foundItems = persistentListOf(),
            isQuantityFocused = isQuantityFocused,
            isEditable = isEditable,
            onNameFocusChange = {},
            onQuantityFocusChange = {},
            onNameChange = {},
            onItemSelect = {},
            onQuantityChange = {},
            onFractionSlash = {},
            onUnitChange = {},
            onRemove = {},
        )
    }
}

private object PreviewRecipeEditorActions : RecipeEditorActions {
    override fun changeName(name: String) = Unit
    override fun changeDraft(isDraft: Boolean) = Unit
    override fun changeMemo(memo: String) = Unit
    override fun changeIngredientName(key: Long, name: String) = Unit
    override fun selectItem(key: Long, item: Item) = Unit
    override fun changeQuantity(key: Long, quantity: TextFieldValue) = Unit
    override fun insertFractionSlash(key: Long) = Unit
    override fun changeUnit(key: Long, unit: AmountUnit?) = Unit
    override fun addIngredient() = Unit
    override fun removeIngredient(key: Long) = Unit
    override fun reflectLeftover() = Unit
    override fun discardLeftover() = Unit
    override fun save() = Unit
    override fun requestClose() = Unit
    override fun discard() = Unit
    override fun keepEditing() = Unit
}
