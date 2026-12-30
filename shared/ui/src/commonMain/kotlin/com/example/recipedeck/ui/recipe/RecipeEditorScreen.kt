package com.example.recipedeck.ui.recipe

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
import com.example.recipedeck.ui.LoadFailedContent
import com.example.recipedeck.ui.ScreenPreview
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
import com.example.recipedeck.ui.resources.recipe_editor_unit_selector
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
    CreateRecipeScreen(uiState, actions = viewModel, modifier = modifier)
}

@Composable
fun CreateRecipeScreen(uiState: CreateRecipeUiState, actions: RecipeEditorActions, modifier: Modifier = Modifier) {
    val title = stringResource(Res.string.recipe_editor_title_create)

    when (uiState) {
        CreateRecipeUiState.Loading, CreateRecipeUiState.Closed -> RecipeEditorFrame(title, actions, modifier) { contentModifier ->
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
    EditRecipeScreen(uiState, actions = viewModel, onRetry = viewModel::retry, modifier = modifier)
}

@Composable
fun EditRecipeScreen(uiState: EditRecipeUiState, actions: RecipeEditorActions, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val title = stringResource(Res.string.recipe_editor_title_edit)

    when (uiState) {
        EditRecipeUiState.Loading, EditRecipeUiState.Closed -> RecipeEditorFrame(title, actions, modifier) { contentModifier ->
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
        AlertDialog(
            onDismissRequest = actions::keepEditing,
            title = { Text(stringResource(Res.string.recipe_editor_discard_title)) },
            confirmButton = { TextButton(onClick = actions::discard) { Text(stringResource(Res.string.recipe_editor_discard)) } },
            dismissButton = { TextButton(onClick = actions::keepEditing) { Text(stringResource(Res.string.recipe_editor_keep_editing)) } },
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
            Column {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = { CloseButton(onCloseRequest = actions::requestClose, enabled = isCloseEnabled) },
                    actions = topBarActions,
                )
                HorizontalDivider()
            }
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
    val foundItems = if (shownFoundItems != null && shownFoundItems.query.ingredientKey == focusedNameKey) {
        shownFoundItems.items.take(MAX_SHOWN_FOUND_ITEMS).toImmutableList()
    } else {
        persistentListOf()
    }

    Column(modifier.fillMaxSize().imePadding()) {
        LazyColumn(Modifier.weight(1f)) {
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
            item { NameField(editor.form.name, editor.isNameRequired, isEditable, onNameChange = { actions.changeName(it) }) }
            item { DraftSwitch(editor.form.isDraft, isEditable, onDraftChange = { actions.changeDraft(it) }) }
            item { IngredientsTitle() }
            items(editor.form.ingredients.rows, key = { it.key }) { row ->
                IngredientRow(
                    ingredient = row.ingredient,
                    isNameRequired = row.key in ingredientKeysRequiringName,
                    isQuantityFocused = focusedQuantityKey == row.key,
                    isEditable = isEditable,
                    onNameFocusChange = { focused ->
                        focusedNameKey = if (focused) row.key else focusedNameKey.takeUnless { it == row.key }
                    },
                    onQuantityFocusChange = { focused ->
                        focusedQuantityKey = if (focused) row.key else focusedQuantityKey.takeUnless { it == row.key }
                    },
                    onNameChange = { actions.changeIngredientName(row.key, it) },
                    onQuantityChange = { actions.changeQuantity(row.key, it) },
                    onFractionSlash = { actions.insertFractionSlash(row.key) },
                    onUnitChange = { actions.changeUnit(row.key, it) },
                    onRemove = { actions.removeIngredient(row.key) },
                )
            }
            item {
                TextButton(onClick = { actions.addIngredient() }, enabled = isEditable, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text(stringResource(Res.string.recipe_editor_add_ingredient))
                }
                HorizontalDivider()
            }
            item {
                UnframedTextField(
                    value = editor.form.memo,
                    onValueChange = { actions.changeMemo(it) },
                    label = stringResource(Res.string.recipe_editor_memo),
                    enabled = isEditable,
                    textStyle = MaterialTheme.typography.bodyLarge,
                    singleLine = false,
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
        if (foundItems.isNotEmpty()) {
            HorizontalDivider()
            FoundItems(foundItems, onItemSelect = { item -> focusedNameKey?.let { actions.selectItem(it, item) } }, Modifier.padding(horizontal = 20.dp))
        }
    }
}

@Composable
private fun NameField(name: String, isRequired: Boolean, isEditable: Boolean, onNameChange: (String) -> Unit) {
    val label = stringResource(Res.string.recipe_editor_name)
    val errorMessage = if (isRequired) stringResource(Res.string.recipe_editor_name_required) else null
    val labelColor = if (errorMessage != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant

    Column {
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 4.dp)) {
            Text(label, color = labelColor, style = MaterialTheme.typography.bodySmall, modifier = Modifier.clearAndSetSemantics {})
            UnframedTextField(
                value = name,
                onValueChange = onNameChange,
                label = label,
                enabled = isEditable,
                textStyle = MaterialTheme.typography.headlineSmall,
                errorMessage = errorMessage,
                placeholder = "",
                modifier = Modifier.fillMaxWidth(),
            )
            if (errorMessage != null) RequiredMessage(errorMessage)
        }
        HorizontalDivider(Modifier.padding(start = 20.dp))
    }
}

@Composable
private fun DraftSwitch(isDraft: Boolean, isEditable: Boolean, onDraftChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = isDraft, enabled = isEditable, role = Role.Switch, onValueChange = onDraftChange)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(Res.string.recipe_editor_draft))
        Switch(checked = isDraft, onCheckedChange = null, enabled = isEditable)
    }
}

@Composable
private fun IngredientsTitle() {
    Column {
        HorizontalDivider()
        Text(
            stringResource(Res.string.recipe_editor_ingredients),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 20.dp).padding(top = 20.dp, bottom = 4.dp),
        )
    }
}

@Composable
private fun RequiredMessage(message: String) {
    Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun SaveFailedMessage(message: String = stringResource(Res.string.recipe_editor_save_failed)) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(message, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.labelLarge)
        Text(
            stringResource(Res.string.storage_shortage_hint),
            color = MaterialTheme.colorScheme.onErrorContainer,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
internal fun IngredientRow(
    ingredient: IngredientForm,
    isNameRequired: Boolean,
    isQuantityFocused: Boolean,
    isEditable: Boolean,
    onNameFocusChange: (Boolean) -> Unit,
    onQuantityFocusChange: (Boolean) -> Unit,
    onNameChange: (String) -> Unit,
    onQuantityChange: (TextFieldValue) -> Unit,
    onFractionSlash: () -> Unit,
    onUnitChange: (AmountUnit?) -> Unit,
    onRemove: () -> Unit,
    amountSuffix: @Composable () -> Unit = {},
    foundItems: ImmutableList<Item> = persistentListOf(),
    onItemSelect: (Item) -> Unit = {},
) {
    val nameErrorMessage = if (isNameRequired) stringResource(Res.string.recipe_editor_ingredient_name_required) else null

    Column {
        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UnframedTextField(
                    value = ingredient.name,
                    onValueChange = onNameChange,
                    label = stringResource(Res.string.recipe_editor_ingredient_name),
                    enabled = isEditable,
                    errorMessage = nameErrorMessage,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.weight(1f).onFocusChanged { onNameFocusChange(it.isFocused) },
                )
                TextButton(
                    onClick = onRemove,
                    enabled = isEditable,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
                ) { Text(stringResource(Res.string.recipe_editor_remove_ingredient), style = MaterialTheme.typography.bodyMedium) }
            }
            if (nameErrorMessage != null) {
                RequiredMessage(nameErrorMessage)
                Spacer(Modifier.height(6.dp))
            }
            if (foundItems.isNotEmpty()) FoundItems(foundItems, onItemSelect)
            IngredientAmountFields(
                quantity = ingredient.quantity,
                unit = ingredient.unit,
                isQuantityFocused = isQuantityFocused,
                isEditable = isEditable,
                onQuantityFocusChange = onQuantityFocusChange,
                onQuantityChange = onQuantityChange,
                onFractionSlash = onFractionSlash,
                onUnitChange = onUnitChange,
                trailing = amountSuffix,
            )
        }
        HorizontalDivider(Modifier.padding(start = 20.dp))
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
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FramedQuantityField(
            value = quantity,
            onValueChange = onQuantityChange,
            label = stringResource(Res.string.recipe_editor_quantity),
            enabled = isEditable,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.width(120.dp).onFocusChanged { onQuantityFocusChange(it.isFocused) },
        )
        if (isQuantityFocused) {
            FramedButton(stringResource(Res.string.recipe_editor_fraction_slash), enabled = isEditable, onClick = onFractionSlash)
        }
        UnitSelector(unit = unit, enabled = isEditable, onUnitChange = onUnitChange)
        trailing()
    }
}

@Composable
private fun FramedButton(text: String, enabled: Boolean, onClick: () -> Unit, spokenText: String = text) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides FRAMED_BUTTON_MIN_HEIGHT) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
            border = if (enabled) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            } else {
                ButtonDefaults.outlinedButtonBorder(enabled = false)
            },
            contentPadding = PaddingValues(horizontal = 14.dp),
            modifier = Modifier.heightIn(min = FRAMED_BUTTON_MIN_HEIGHT),
        ) {
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.clearAndSetSemantics { contentDescription = spokenText },
            )
        }
    }
}

@Composable
private fun FoundItems(foundItems: ImmutableList<Item>, onItemSelect: (Item) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().height(FOUND_ITEMS_BAND_HEIGHT).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        foundItems.forEach { item ->
            SuggestionChip(onClick = { onItemSelect(item) }, label = { Text(item.displayName.value) })
        }
    }
}

@Composable
private fun UnitSelector(unit: AmountUnit?, enabled: Boolean, onUnitChange: (AmountUnit?) -> Unit) {
    var isExpanded by remember { mutableStateOf(false) }
    val unitLabel = unitLabel(unit)

    Box {
        FramedButton(
            stringResource(Res.string.recipe_editor_unit_selector, unitLabel),
            enabled = enabled,
            onClick = { isExpanded = true },
            spokenText = unitLabel,
        )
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
private val FRAMED_BUTTON_MIN_HEIGHT = 44.dp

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
private fun FoundItemsPreview() {
    val items = listOf("豚こま肉", "豚バラ肉", "豚ひき肉").mapIndexedNotNull { index, name ->
        NotBlankString.of(name)?.let { Item(ItemId("item-$index"), it) }
    }
    ScreenPreview {
        FoundItems(items.toImmutableList(), onItemSelect = {})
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
