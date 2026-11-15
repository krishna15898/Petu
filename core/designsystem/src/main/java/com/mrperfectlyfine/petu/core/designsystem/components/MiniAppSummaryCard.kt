package com.mrperfectlyfine.petu.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mrperfectlyfine.petu.core.designsystem.theme.AppTint
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuCardOnCream
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuHairline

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

/** The plain cream card with a hairline border used for rows without a pastel tint (bento cells, transactions, quiet rows). */
@Composable
fun PetuOutlineCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = PetuCardOnCream,
    cornerRadius: Dp = 22.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier = modifier
            .clip(shape)
            .background(backgroundColor, shape)
            .border(1.dp, PetuHairline, shape)
            .padding(contentPadding),
        content = content,
    )
}
