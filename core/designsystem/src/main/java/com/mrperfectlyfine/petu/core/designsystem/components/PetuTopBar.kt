package com.mrperfectlyfine.petu.core.designsystem.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInk

/** The "‹ Title" header used on detail screens instead of a Material app bar. */
@Composable
fun PetuTopBar(
    title: String,
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Layout(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 10.dp),
        content = {
            if (onNavigateBack != null) {
                IconButton(onClick = onNavigateBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = PetuInk,
                    )
                }
            }
            Text(text = title, style = MaterialTheme.typography.headlineMedium)
            Row(verticalAlignment = Alignment.CenterVertically, content = actions)
        },
    ) { children, constraints ->
        val gap = 4.dp.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val back = if (onNavigateBack != null) children.first().measure(loose) else null
        val titleChild = children[if (back == null) 0 else 1]
        val actionButtons = children.last().measure(loose)
        val backWidth = back?.let { it.width + gap } ?: 0
        val actionWidth = if (actionButtons.width > 0) actionButtons.width + gap else 0
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth
            else constraints.constrainWidth(backWidth + actionWidth + titleChild.maxIntrinsicWidth(Constraints.Infinity))
        val inlineTitleWidth = (width - backWidth - actionWidth).coerceAtLeast(0)
        // Keep words intact at narrow widths and larger font sizes. Actions move
        // below the heading only when they would force a word to split.
        val stacked = actionButtons.width > 0 && titleChild.minIntrinsicWidth(Constraints.Infinity) > inlineTitleWidth
        val heading = titleChild.measure(loose.copy(maxWidth = if (stacked) (width - backWidth).coerceAtLeast(0) else inlineTitleWidth))
        val headingHeight = maxOf(back?.height ?: 0, heading.height, if (stacked) 0 else actionButtons.height)
        val height = constraints.constrainHeight(headingHeight + if (stacked) gap + actionButtons.height else 0)
        layout(width, height) {
            back?.placeRelative(0, (headingHeight - back.height) / 2)
            heading.placeRelative(backWidth, (headingHeight - heading.height) / 2)
            actionButtons.placeRelative(width - actionButtons.width,
                if (stacked) headingHeight + gap else (headingHeight - actionButtons.height) / 2)
        }
    }
}
