package com.mrperfectlyfine.petu.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuCardOnCream
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuHairline
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInkMuted

/** Home / Settings on the shell; the center slot appears only as the active mini-app shortcut. */
@Composable
fun PetuBottomNavBar(
    selected: PetuNavTab,
    onSelect: (PetuNavTab) -> Unit,
    modifier: Modifier = Modifier,
    // The center tab shows the currently open mini-app's name once one has been
    // opened (it re-enters that app rather than the picker) - see AppNavHost.
    appsLabel: String = PetuNavTab.Apps.label,
    appsIcon: ImageVector? = null,
    showAppsTab: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(PetuCardOnCream, RoundedCornerShape(100))
            .border(1.dp, PetuHairline, RoundedCornerShape(100))
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PetuNavTab.entries.filter { showAppsTab || it != PetuNavTab.Apps }.forEach { tab ->
            val isSelected = tab == selected
            val icon = when (tab) {
                PetuNavTab.Home -> Icons.Filled.Home
                PetuNavTab.Apps -> appsIcon ?: Icons.Filled.Widgets
                PetuNavTab.Settings -> Icons.Filled.Settings
            }
            val label = if (tab == PetuNavTab.Apps) appsLabel else tab.label
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(100))
                    .let {
                        if (isSelected) it.background(MaterialTheme.colorScheme.primaryContainer) else it
                    }
                    .clickable { onSelect(tab) }
                    .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else PetuInkMuted,
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else PetuInkMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

enum class PetuNavTab(val label: String) {
    Home("Home"),
    Apps("Apps"),
    Settings("Settings"),
}
