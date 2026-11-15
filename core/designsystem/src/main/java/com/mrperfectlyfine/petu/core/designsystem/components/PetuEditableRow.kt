package com.mrperfectlyfine.petu.core.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** A full-height tappable edit row; selecting it selects its current value once. */
@Composable
fun PetuEditableRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    editable: Boolean = true,
    isError: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier,
    onFocusChanged: (Boolean) -> Unit = {},
) {
    val requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    var editValue by remember { mutableStateOf(TextFieldValue(value)) }
    val displayedValue = editValue.copy(text = value)
    SideEffect { if (editValue != displayedValue) editValue = displayedValue }
    LaunchedEffect(focused) {
        if (focused) {
            // Select after the initial tap positions its cursor; later taps retain normal editing.
            withFrameNanos { }
            editValue = editValue.copy(selection = TextRange(0, editValue.text.length))
        }
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled = editable) {
            requester.requestFocus()
            keyboard?.show()
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1.2f))
        if (editable) {
            BasicTextField(
                value = displayedValue,
                onValueChange = { next ->
                    editValue = next
                    if (next.text != value) onValueChange(next.text)
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                ),
                modifier = Modifier.weight(0.8f).heightIn(min = 56.dp)
                    .focusRequester(requester).onFocusChanged { focused = it.isFocused; onFocusChanged(it.isFocused) },
                decorationBox = { field ->
                    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.CenterEnd) { field() }
                },
            )
        } else {
            Text(value, style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End,
                modifier = Modifier.weight(0.8f))
        }
    }
}
