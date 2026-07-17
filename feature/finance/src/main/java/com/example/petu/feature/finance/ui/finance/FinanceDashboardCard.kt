package com.example.petu.feature.finance.ui.finance

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.designsystem.theme.InstrumentSerif
import com.example.petu.core.designsystem.theme.PetuBarTrack
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.finance.ui.home.formatMinorAsRupees

/** Finance's shell-dashboard card slot - see MiniApp.dashboardCard. Owns its own ViewModel. */
@Composable
fun FinanceDashboardCard(
    onOpenApp: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FinanceDashboardViewModel = hiltViewModel(),
) {
    val summary by viewModel.summary.collectAsState()

    PetuOutlineCard(modifier = modifier.fillMaxWidth().fillMaxHeight().clickable(onClick = onOpenApp)) {
        SectionLabel(text = "Finance", color = AppTints.Finance.onContainer)

        Text(
            text = "Net worth",
            style = MaterialTheme.typography.labelSmall,
            color = PetuInkMuted,
            modifier = Modifier.padding(top = 14.dp),
        )
        Text(
            text = formatMinorAsRupees(summary.netWorthMinor),
            fontFamily = InstrumentSerif,
            style = MaterialTheme.typography.headlineMedium,
        )

        Text(
            text = "This month's spend",
            style = MaterialTheme.typography.labelSmall,
            color = PetuInkMuted,
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text = formatMinorAsRupees(summary.monthSpendMinor),
            fontFamily = InstrumentSerif,
            style = MaterialTheme.typography.headlineSmall,
        )

        Box(modifier = Modifier.weight(1f))

        if (summary.recentCategoryTotals.isNotEmpty()) {
            val maxTotal = summary.recentCategoryTotals.max().coerceAtLeast(1)
            Row(
                modifier = Modifier.fillMaxWidth().height(34.dp).padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                summary.recentCategoryTotals.forEach { total ->
                    val fraction = (total.toFloat() / maxTotal.toFloat()).coerceIn(0.08f, 1f)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp * fraction)
                            .background(PetuBarTrack, RoundedCornerShape(3.dp)),
                    )
                }
            }
        }
    }
}
