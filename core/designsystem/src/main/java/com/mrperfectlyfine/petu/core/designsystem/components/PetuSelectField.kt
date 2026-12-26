package com.mrperfectlyfine.petu.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState

/** Standard read-only selection field, shared by filters, settings and mini-apps. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PetuSelectField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    matchRowHeight: Boolean = false,
    content: @Composable ColumnScope.(closeMenu: () -> Unit) -> Unit,
) {
    PetuSelectMenu(modifier, enabled, anchor = { anchorModifier, expanded ->
        OutlinedTextField(
            value = value, onValueChange = {}, readOnly = true, singleLine = singleLine,
            maxLines = if (singleLine) 1 else 2,
            enabled = enabled, label = { Text(label) },
            textStyle = MaterialTheme.typography.bodyMedium,
            shape = MaterialTheme.shapes.small,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = if (matchRowHeight) anchorModifier.fillMaxHeight() else anchorModifier,
        )
    }, content = content)
}

/** Row-form anchors share the same popup width, surface and dismissal behavior. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PetuSelectMenu(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    anchor: @Composable (Modifier, expanded: Boolean) -> Unit,
    content: @Composable ColumnScope.(closeMenu: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded && enabled,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = modifier,
    ) {
        anchor(Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled), expanded && enabled)
        ExposedDropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false },
            matchAnchorWidth = true,
            shape = MaterialTheme.shapes.small,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            tonalElevation = 0.dp,
        ) { content { expanded = false } }
    }
}

@Composable
fun PetuSelectOption(
    text: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    enabled: Boolean = true,
    supportingText: String? = null,
    multiSelect: Boolean = false,
) {
    DropdownMenuItem(
        text = {
            androidx.compose.foundation.layout.Column {
                Text(text, style = MaterialTheme.typography.bodyMedium)
                supportingText?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        },
        onClick = onClick, enabled = enabled,
        leadingIcon = if (multiSelect) {
            { Checkbox(checked = selected, onCheckedChange = null, enabled = enabled) }
        } else null,
        modifier = Modifier.fillMaxWidth().background(
            if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f) else Color.Transparent,
        ).semantics {
            if (multiSelect) {
                role = Role.Checkbox
                toggleableState = ToggleableState(selected)
            }
        },
    )
}
