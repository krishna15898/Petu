package com.example.petu.core.designsystem.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Multiple choices using the same anchor, popup, typography and selection tint as other fields. */
@Composable
fun <T> PetuMultiSelectField(
    label: String,
    options: List<T>,
    selected: Set<T>,
    optionText: (T) -> String,
    onToggle: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    emptyText: String = "Choose options",
) {
    PetuSelectField(
        label = label,
        value = if (selected.isEmpty()) emptyText else "${selected.size} selected",
        modifier = modifier,
        enabled = enabled,
    ) {
        options.forEach { option ->
            PetuSelectOption(
                text = optionText(option),
                onClick = { onToggle(option) },
                selected = option in selected,
                enabled = enabled,
                multiSelect = true,
            )
        }
        // Selection remains open for multiple choices. Back/outside uses the shared dismissal.
    }
}
