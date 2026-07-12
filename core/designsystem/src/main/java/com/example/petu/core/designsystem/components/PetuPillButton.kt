package com.example.petu.core.designsystem.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.petu.core.designsystem.theme.PetuCream
import com.example.petu.core.designsystem.theme.PetuInk

/** The dark, fully-rounded call-to-action pill used across mini-app cards ("Log a meal"). */
@Composable
fun PetuPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = RoundedCornerShape(100),
        colors = ButtonDefaults.textButtonColors(
            containerColor = PetuInk,
            contentColor = PetuCream,
            disabledContainerColor = PetuInk.copy(alpha = 0.35f),
            disabledContentColor = PetuCream.copy(alpha = 0.7f),
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp),
    ) {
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
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = RoundedCornerShape(100),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 9.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}
