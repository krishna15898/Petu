package com.example.petu.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.petu.core.designsystem.theme.PetuCardOnCream
import com.example.petu.core.designsystem.theme.PetuHairline
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.core.designsystem.theme.PetuLavenderContainer
import com.example.petu.core.designsystem.theme.PetuLavenderDeep

/** The pill-shaped Home / Apps / Settings tab strip shown on the dashboard and apps screens. */
@Composable
fun PetuBottomNavBar(
    selected: PetuNavTab,
    onSelect: (PetuNavTab) -> Unit,
    modifier: Modifier = Modifier,
    // The center tab shows the currently open mini-app's name once one has been
    // opened (it re-enters that app rather than the picker) - see AppNavHost.
    appsLabel: String = PetuNavTab.Apps.label,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(PetuCardOnCream, RoundedCornerShape(100))
            .border(1.dp, PetuHairline, RoundedCornerShape(100))
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PetuNavTab.entries.forEach { tab ->
            val isSelected = tab == selected
            Text(
                text = if (tab == PetuNavTab.Apps) appsLabel else tab.label,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(tab) }
                    .let {
                        if (isSelected) it.background(PetuLavenderContainer, RoundedCornerShape(100)) else it
                    }
                    .padding(vertical = 10.dp),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (isSelected) PetuLavenderDeep else PetuInkMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

enum class PetuNavTab(val label: String) {
    Home("Home"),
    Apps("Apps"),
    Settings("Settings"),
}
