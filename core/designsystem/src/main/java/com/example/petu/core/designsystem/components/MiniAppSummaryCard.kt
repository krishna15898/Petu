package com.example.petu.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.petu.core.designsystem.theme.AppTint
import com.example.petu.core.designsystem.theme.PetuCardOnCream

/** The rounded pastel card every mini-app's dashboard summary is stacked into. */
@Composable
fun MiniAppSummaryCard(
    tint: AppTint,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .background(tint.container, RoundedCornerShape(24.dp))
            .padding(PaddingValues(horizontal = 20.dp, vertical = 18.dp)),
        content = content,
    )
}

/** The plain cream card used for rows without a pastel tint (transactions, quiet rows). */
@Composable
fun PetuOutlineCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = PetuCardOnCream,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .background(backgroundColor, RoundedCornerShape(20.dp))
            .padding(PaddingValues(horizontal = 18.dp, vertical = 14.dp)),
        content = content,
    )
}
