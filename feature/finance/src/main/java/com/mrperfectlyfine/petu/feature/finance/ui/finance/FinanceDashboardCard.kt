package com.mrperfectlyfine.petu.feature.finance.ui.finance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import com.mrperfectlyfine.petu.feature.finance.data.db.displayLabel
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.mrperfectlyfine.petu.core.miniapp.DashboardWidgetSize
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
    size: DashboardWidgetSize,
    modifier: Modifier = Modifier,
    viewModel: FinanceDashboardViewModel = hiltViewModel(),
) {
    val summary by viewModel.state.collectAsStateWithLifecycle()
    PetuOutlineCard(modifier = modifier.fillMaxWidth().then(if (size == DashboardWidgetSize.COMPACT) Modifier.fillMaxHeight() else Modifier)) {
        SectionLabel(text = "Spends", color = MaterialTheme.colorScheme.primary)
        Text("This month's spend", style = MaterialTheme.typography.labelSmall, color = PetuInkMuted,
            modifier = Modifier.padding(top = 12.dp))
        Text(formatMinorAsRupees(summary.monthSpendMinor), style = if (size == DashboardWidgetSize.COMPACT) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.headlineLarge,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
        if (size != DashboardWidgetSize.COMPACT && summary.pendingShares > 0) {
            Text("${summary.pendingShares} shared expense${if (summary.pendingShares == 1) "" else "s"} waiting to sync",
                style = MaterialTheme.typography.bodySmall, color = PetuInkMuted, modifier = Modifier.padding(top = 8.dp))
        }
        if (size == DashboardWidgetSize.EXPANDED && summary.topCategories.isNotEmpty()) {
            val largest = summary.topCategories.first().total
            Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel("Top categories")
                summary.topCategories.forEach { category ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(category.displayLabel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text(formatMinorAsRupees(category.total), style = MaterialTheme.typography.bodySmall)
                    }
                    LinearProgressIndicator(
                        progress = { (category.total.toDouble() / largest).toFloat() },
                        modifier = Modifier.fillMaxWidth(),
                        drawStopIndicator = {},
                    )
                }
            }
        }
    }
}
