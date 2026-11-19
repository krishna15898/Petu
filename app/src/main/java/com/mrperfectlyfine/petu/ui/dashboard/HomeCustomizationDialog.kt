package com.mrperfectlyfine.petu.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListRow
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.SectionLabel
import com.mrperfectlyfine.petu.core.miniapp.DashboardWidgetSize
import com.mrperfectlyfine.petu.core.miniapp.MiniApp

@Composable
internal fun HomeCustomizationDialog(
    widgets: List<MiniApp>,
    shortcuts: List<MiniApp>,
    hidden: Set<String>,
    onEdit: (String, Boolean) -> Unit,
    onRestore: (String) -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Customize Home") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Widgets")
                for (app in widgets) {
                    val id = app.manifest.id
                    val name = app.manifest.displayName
                    if (id in hidden) {
                        PetuOutlinedPillButton(text = "Add $name widget", onClick = { onRestore(id) })
                    } else {
                        PetuListRow(title = name, subtitle = "Resize, move or remove", onClick = { onEdit(id, true) })
                    }
                }
                SectionLabel("Mini-app shortcuts")
                for (app in shortcuts) {
                    PetuListRow(title = app.manifest.displayName, subtitle = "Change position",
                        onClick = { onEdit(app.manifest.id, false) })
                }
            }
        },
        confirmButton = { PetuPillButton(text = "Done", onClick = onClose) },
    )
}

@Composable
internal fun HomeItemDialog(
    name: String,
    size: DashboardWidgetSize?,
    position: Int,
    count: Int,
    onResize: (DashboardWidgetSize) -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("$name ${if (size != null) "widget" else "shortcut"}") },
        text = {
            Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (size != null) {
                    SectionLabel("Size")
                    for (choice in DashboardWidgetSize.entries) {
                        Row(
                            Modifier.fillMaxWidth().selectable(
                                selected = size == choice, role = Role.RadioButton, onClick = { onResize(choice) },
                            ).padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            RadioButton(selected = size == choice, onClick = null)
                            val label = when (choice) {
                                DashboardWidgetSize.COMPACT -> "Compact"
                                DashboardWidgetSize.WIDE -> "Wide"
                                DashboardWidgetSize.EXPANDED -> "Expanded"
                            }
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                if (position >= 0) {
                    SectionLabel("Position ${position + 1} of $count")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        IconButton(enabled = position > 0, onClick = { onMove(-1) }) {
                            Icon(Icons.Filled.ArrowUpward, contentDescription = "Move $name earlier")
                        }
                        IconButton(enabled = position + 1 < count, onClick = { onMove(1) }) {
                            Icon(Icons.Filled.ArrowDownward, contentDescription = "Move $name later")
                        }
                    }
                }
                if (size != null) {
                    PetuOutlinedPillButton(text = "Remove widget", onClick = onRemove)
                    Text("Add it back from Customize Home.", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { PetuPillButton(text = "Done", onClick = onClose) },
    )
}

internal fun orderedHomeIds(preferred: List<String>, available: List<String>): List<String> =
    (preferred.filter { it in available } + available).distinct()

internal fun moveHomeItem(order: List<String>, id: String, offset: Int, hidden: Set<String> = emptySet()): List<String> {
    val visible = order.filterNot { it in hidden }
    val target = visible.indexOf(id).takeIf { it >= 0 }?.let { visible.getOrNull(it + offset) } ?: return order
    return order.map { when (it) { id -> target; target -> id; else -> it } }
}

internal fun widgetRows(
    ids: List<String>,
    twoColumns: Boolean,
    sizeOf: (String) -> DashboardWidgetSize,
): List<List<String>> = buildList {
    var index = 0
    while (index < ids.size) {
        val first = ids[index++]
        val next = ids.getOrNull(index)
        if (twoColumns && sizeOf(first) == DashboardWidgetSize.COMPACT && next != null &&
            sizeOf(next) == DashboardWidgetSize.COMPACT) {
            add(listOf(first, next))
            index++
        } else add(listOf(first))
    }
}
