package com.mrperfectlyfine.petu.feature.finance.ui.finance

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.SectionLabel
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInkMuted
import com.mrperfectlyfine.petu.feature.finance.ui.home.formatMinorAsRupees

@Composable
fun FinanceDashboardCard(
    onOpenApp: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FinanceDashboardViewModel = hiltViewModel(),
) {
    val summary by viewModel.state.collectAsStateWithLifecycle()
    PetuOutlineCard(modifier = modifier.fillMaxWidth().clickable(onClick = onOpenApp)) {
        SectionLabel(text = "Spends", color = MaterialTheme.colorScheme.primary)
        Text("This month's spend", style = MaterialTheme.typography.labelSmall, color = PetuInkMuted,
            modifier = Modifier.padding(top = 12.dp))
        Text(formatMinorAsRupees(summary.monthSpendMinor), style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
        if (summary.pendingShares > 0) {
            Text("${summary.pendingShares} shared expense${if (summary.pendingShares == 1) "" else "s"} waiting to sync",
                style = MaterialTheme.typography.bodySmall, color = PetuInkMuted, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
