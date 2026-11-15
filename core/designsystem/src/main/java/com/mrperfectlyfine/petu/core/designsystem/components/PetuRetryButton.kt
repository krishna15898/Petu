package com.mrperfectlyfine.petu.core.designsystem.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Compact explicit Retry with a full touch target and a screen-reader label. */
@Composable
fun PetuRetryButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, contentDescription: String = "Retry AI analysis") {
    OutlinedIconButton(
        onClick = onClick, modifier = modifier.size(48.dp), enabled = enabled,
        colors = IconButtonDefaults.outlinedIconButtonColors(
            contentColor = MaterialTheme.colorScheme.primary,
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
        ),
    ) {
        Icon(Icons.Default.Refresh, contentDescription = contentDescription)
    }
}
