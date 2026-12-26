package com.mrperfectlyfine.petu.core.designsystem.components

import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/** Trailing row actions. The caller owns the editor and destructive confirmation. */
@Composable
fun PetuEditDeleteActions(
    itemName: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    deleteDescription: String = "Delete $itemName",
) {
    Row {
        IconButton(onClick = onEdit) {
            Icon(Icons.Outlined.Edit, contentDescription = "Edit $itemName")
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Outlined.Delete, contentDescription = deleteDescription, tint = MaterialTheme.colorScheme.error)
        }
    }
}
