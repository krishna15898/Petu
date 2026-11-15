package com.mrperfectlyfine.petu.core.designsystem.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt

/** Controls leave with downward scrolling and return immediately on upward scrolling. */
@Composable
fun PetuScrollingControls(
    modifier: Modifier = Modifier,
    controls: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    var height by remember { mutableFloatStateOf(0f) }
    var offset by remember { mutableFloatStateOf(0f) }
    val connection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // Font/window changes can shrink the measured controls between gestures.
                val before = offset.coerceIn(-height, 0f)
                offset = (before + available.y).coerceIn(-height, 0f)
                return Offset(0f, offset - before)
            }
        }
    }
    Column(modifier.nestedScroll(connection)) {
        Column(Modifier.clipToBounds().layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minHeight = 0))
            height = placeable.height.toFloat()
            val top = offset.coerceIn(-height, 0f).roundToInt()
            layout(placeable.width, (placeable.height + top).coerceAtLeast(0)) {
                placeable.placeRelative(0, top)
            }
        }, content = controls)
        content()
    }
}
