package com.mrperfectlyfine.petu.feature.period.ui.period

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.mrperfectlyfine.petu.core.miniapp.DashboardWidgetSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.SectionLabel
import com.mrperfectlyfine.petu.core.designsystem.theme.AppTints
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInkMuted
import com.mrperfectlyfine.petu.feature.period.ui.history.formatCycleHistoryDate

/** Period's shell-dashboard card slot - see MiniApp.dashboardCard. Owns its own ViewModel. */
@Composable
fun PeriodDashboardCard(
    size: DashboardWidgetSize,
    modifier: Modifier = Modifier,
    viewModel: PeriodDashboardViewModel = hiltViewModel(),
) {
    val summary by viewModel.summary.collectAsStateWithLifecycle()

    PetuOutlineCard(modifier = modifier.fillMaxWidth().fillMaxHeight()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            CategoryDot(color = AppTints.Period.accent)
            SectionLabel(text = "Period")
        }

        val dayOfCycle = summary.currentDayOfCycle
        if (dayOfCycle == null) {
            Text(
                text = summary.futureLoggedPeriodStart?.let { "Period logged for ${formatCycleHistoryDate(it, summary.today.year)}" }
                    ?: "No cycles logged yet",
                style = MaterialTheme.typography.bodySmall,
                color = PetuInkMuted,
                modifier = Modifier.padding(top = 8.dp),
            )
        } else {
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(text = "Day $dayOfCycle", style = MaterialTheme.typography.headlineMedium)
                Text(text = "of your cycle", style = MaterialTheme.typography.labelSmall, color = PetuInkMuted)
            }
            summary.nextPeriodInDays?.let { days ->
                Surface(
                    modifier = Modifier.padding(top = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = AppTints.Period.container,
                ) {
                    Text(
                        text = periodEstimateLabel(days),
                        style = MaterialTheme.typography.labelSmall,
                        color = AppTints.Period.onContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
        if (size != DashboardWidgetSize.COMPACT && dayOfCycle != null) {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (summary.isOnPeriod) Text("Period in progress", style = MaterialTheme.typography.bodySmall)
                summary.averageCycleDays?.let { Text("Average cycle · $it days", style = MaterialTheme.typography.bodySmall) }
                if (size == DashboardWidgetSize.EXPANDED) {
                    summary.averagePeriodDays?.let { Text("Average period · $it days", style = MaterialTheme.typography.bodySmall) }
                    val start = summary.fertileWindowStart
                    val end = summary.fertileWindowEnd
                    if (start != null && end != null && end >= summary.today) {
                        val year = summary.today.year
                        Text("Estimated fertile window · ${formatCycleHistoryDate(start, year)} to ${formatCycleHistoryDate(end, year)}",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Cycle dates are estimates. Do not use them as contraception.",
                        style = MaterialTheme.typography.labelSmall, color = PetuInkMuted)
                }
            }
        }
    }
}

@Composable
private fun CategoryDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(9.dp).background(color, CircleShape))
}
