package com.example.petu.feature.period.ui.period

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.designsystem.theme.InstrumentSerif
import com.example.petu.core.designsystem.theme.PetuInkMuted

/** Period's shell-dashboard card slot - see MiniApp.dashboardCard. Owns its own ViewModel. */
@Composable
fun PeriodDashboardCard(
    onOpenApp: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PeriodDashboardViewModel = hiltViewModel(),
) {
    val summary by viewModel.summary.collectAsState()

    PetuOutlineCard(modifier = modifier.fillMaxWidth().clickable(onClick = onOpenApp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            CategoryDot(color = AppTints.Period.accent)
            SectionLabel(text = "Period")
        }

        val dayOfCycle = summary.currentDayOfCycle
        if (dayOfCycle == null) {
            Text(
                text = "No cycles logged yet",
                style = MaterialTheme.typography.bodySmall,
                color = PetuInkMuted,
                modifier = Modifier.padding(top = 8.dp),
            )
        } else {
            Row(
                modifier = Modifier.padding(top = 12.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(text = "$dayOfCycle", fontFamily = InstrumentSerif, style = MaterialTheme.typography.headlineMedium)
                Text(text = "day of cycle", style = MaterialTheme.typography.labelSmall, color = PetuInkMuted)
            }
            summary.nextPeriodInDays?.let { days ->
                Text(
                    text = if (days <= 0) "Period expected today" else "Expected in $days day${if (days == 1L) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppTints.Period.onContainer,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .background(AppTints.Period.container, RoundedCornerShape(100))
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun CategoryDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(9.dp).background(color, CircleShape))
}
