package com.mrperfectlyfine.petu.core.designsystem.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInkMuted

/** Small uppercase, letter-spaced label used for card/section headings ("NUTRITION", "APPS"). */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = PetuInkMuted,
) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        style = MaterialTheme.typography.labelMedium,
        color = color,
    )
}
