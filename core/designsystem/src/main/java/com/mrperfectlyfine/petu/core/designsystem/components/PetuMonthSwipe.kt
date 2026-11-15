package com.mrperfectlyfine.petu.core.designsystem.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** Physical left opens the next month; right opens the previous, including in RTL. */
@Composable
fun Modifier.petuMonthSwipe(
    enabled: Boolean = true,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
): Modifier {
    val previous by rememberUpdatedState(onPrevious)
    val next by rememberUpdatedState(onNext)
    val minimumDistance = with(LocalDensity.current) { 48.dp.toPx() }
    if (!enabled) return this

    return pointerInput(minimumDistance) {
        awaitEachGesture {
            // Day cells and arrows can consume down; keep their ordinary taps intact.
            val down = awaitFirstDown(requireUnconsumed = false)
            var horizontal = false
            while (true) {
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } > 1) break
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (change.isConsumed) break
                val distance = change.position - down.position

                if (!horizontal) {
                    if (!change.pressed) break
                    if (abs(distance.y) > viewConfiguration.touchSlop && abs(distance.y) >= abs(distance.x)) break
                    horizontal = abs(distance.x) > viewConfiguration.touchSlop && abs(distance.x) > abs(distance.y)
                }
                if (horizontal) {
                    change.consume()
                    if (!change.pressed) {
                        if (distance.x <= -minimumDistance) next()
                        else if (distance.x >= minimumDistance) previous()
                        break
                    }
                }
            }
        }
    }
}
