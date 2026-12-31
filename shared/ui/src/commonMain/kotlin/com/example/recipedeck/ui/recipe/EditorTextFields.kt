package com.example.recipedeck.ui.recipe

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp

@Composable
internal fun UnframedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.titleMedium,
    errorMessage: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    placeholder: String = label,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val colors = OutlinedTextFieldDefaults.colors()
    val placeholderColor = when {
        !enabled -> colors.disabledPlaceholderColor
        errorMessage != null -> MaterialTheme.colorScheme.error
        else -> colors.unfocusedPlaceholderColor
    }

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = singleLine,
        minLines = minLines,
        keyboardOptions = keyboardOptions,
        textStyle = textStyle.copy(color = if (enabled) colors.unfocusedTextColor else colors.disabledTextColor),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier.semantics { if (errorMessage != null) error(errorMessage) },
        decorationBox = { innerTextField ->
            Box(
                Modifier.fieldName(label).fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 8.dp),
                contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
            ) {
                if (value.isEmpty()) Text(placeholder, color = placeholderColor, style = textStyle, modifier = Modifier.clearAndSetSemantics {})
                innerTextField()
            }
        },
    )
}

@Composable
internal fun FramedQuantityField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    label: String,
    enabled: Boolean,
    keyboardOptions: KeyboardOptions,
    modifier: Modifier = Modifier,
) {
    var isFocused by remember { mutableStateOf(false) }
    val colors = OutlinedTextFieldDefaults.colors()
    val frameColor = when {
        !enabled -> colors.disabledIndicatorColor
        isFocused -> colors.focusedIndicatorColor
        else -> colors.unfocusedIndicatorColor
    }

    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        keyboardOptions = keyboardOptions,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = if (enabled) colors.unfocusedTextColor else colors.disabledTextColor),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier.onFocusChanged { isFocused = it.isFocused },
        decorationBox = { innerTextField ->
            Box(
                Modifier
                    .fieldName(label)
                    .border(if (isFocused) 2.dp else 1.dp, frameColor, MaterialTheme.shapes.small)
                    .heightIn(min = 44.dp)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.text.isEmpty()) {
                    Text(
                        label,
                        color = if (enabled) colors.unfocusedPlaceholderColor else colors.disabledPlaceholderColor,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
                innerTextField()
            }
        },
    )
}

/**
 * 入力欄の中の要素に付ける。
 * 入力欄そのものに付けると、TalkBack の文字単位の移動が、入力した文字ではなく欄の名前を対象にし、カーソルが進まない。
 */
private fun Modifier.fieldName(name: String) = semantics { contentDescription = name }
