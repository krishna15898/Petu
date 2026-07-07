package com.example.petu.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.petu.core.designsystem.theme.InstrumentSerif
import com.example.petu.core.designsystem.theme.PetuCreamDeep
import com.example.petu.core.designsystem.theme.PetuInkMuted

/** A mini-app's rounded-square launcher icon (a letter/short-code on a pastel tint) + label. */
@Composable
fun AppIconTile(
    label: String,
    glyph: String,
    containerColor: Color,
    onContainerColor: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(
            modifier = Modifier
                .size(56.dp)
                .background(containerColor, RoundedCornerShape(20.dp))
                .let { if (onClick != null) it.clickable(onClick = onClick) else it },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = glyph,
                color = onContainerColor,
                fontFamily = InstrumentSerif,
                fontStyle = FontStyle.Normal,
                fontSize = MaterialTheme.typography.headlineSmall.fontSize,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = PetuInkMuted,
            textAlign = TextAlign.Center,
        )
    }
}

/** The "+" tile used for the "add a mini-app" affordance. */
@Composable
fun AddAppTile(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    AppIconTile(
        label = "Add",
        glyph = "+",
        containerColor = PetuCreamDeep,
        onContainerColor = PetuInkMuted,
        modifier = modifier,
        onClick = onClick,
    )
}
