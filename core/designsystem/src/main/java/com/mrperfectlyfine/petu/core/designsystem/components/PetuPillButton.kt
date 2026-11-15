package com.mrperfectlyfine.petu.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

enum class PetuActionStyle { Primary, Secondary, Destructive }

/** Visible button affordance for actions; text content is never a bare clickable label. */
@Composable
fun PetuActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: PetuActionStyle = PetuActionStyle.Secondary,
    contentPadding: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 9.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val destructive = style == PetuActionStyle.Destructive
    val foreground = if (destructive) colors.error else colors.primary
    val background = if (destructive) colors.errorContainer else colors.primaryContainer
    if (style == PetuActionStyle.Primary) {
        TextButton(
            onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled,
            shape = RoundedCornerShape(100),
            colors = ButtonDefaults.textButtonColors(
                containerColor = colors.primaryContainer, contentColor = colors.onPrimaryContainer,
                disabledContainerColor = colors.primaryContainer.copy(alpha = 0.45f),
                disabledContentColor = colors.onPrimaryContainer.copy(alpha = 0.45f),
            ),
            contentPadding = contentPadding, content = content,
        )
    } else {
        OutlinedButton(
            onClick = onClick, modifier = modifier.heightIn(min = 48.dp), enabled = enabled,
            shape = RoundedCornerShape(100),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = background.copy(alpha = 0.28f), contentColor = foreground,
                disabledContainerColor = background.copy(alpha = 0.16f),
                disabledContentColor = foreground.copy(alpha = 0.45f),
            ),
            border = BorderStroke(1.dp, foreground.copy(alpha = if (enabled) 1f else 0.35f)),
            contentPadding = contentPadding, content = content,
        )
    }
}

/** The fully-rounded primary CTA used across mini-apps. */
@Composable
fun PetuPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    PetuActionButton(onClick, modifier, enabled, PetuActionStyle.Primary) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** The outlined pill variant ("Type it in"). */
@Composable
fun PetuOutlinedPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    PetuActionButton(onClick, modifier, enabled, PetuActionStyle.Secondary) {
        leadingIcon?.let {
            Icon(it, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}
