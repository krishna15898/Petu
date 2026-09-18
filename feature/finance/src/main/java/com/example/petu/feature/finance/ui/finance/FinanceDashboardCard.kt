package com.example.petu.feature.finance.ui.finance

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.AppTints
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

    PetuOutlineCard(modifier = modifier.fillMaxWidth().clickable(onClick = onOpenApp)) {
        SectionLabel(text = "Spends", color = AppTints.Finance.onContainer)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "This month's spend",
                    style = MaterialTheme.typography.labelSmall,
                    color = PetuInkMuted,
                )
                Text(
                    text = formatMinorAsRupees(summary.monthSpendMinor),
                    style = MaterialTheme.typography.headlineSmall,
                )
            }

            if (summary.recentCategoryTotals.isNotEmpty() && summary.recentCategoryTotals.sum() > 0L) {
                Spacer(modifier = Modifier.width(10.dp))
                SpendDonut(
                    totals = summary.recentCategoryTotals,
                    modifier = Modifier.size(72.dp),
                )
            }
        }
    }
}

@Composable
private fun SpendDonut(
    totals: List<Long>,
    modifier: Modifier = Modifier,
) {
    val total = totals.sum().coerceAtLeast(1L)
    val primary = MaterialTheme.colorScheme.primary
    val shades = listOf(
        primary,
        primary.copy(alpha = 0.78f),
        primary.copy(alpha = 0.58f),
        primary.copy(alpha = 0.40f),
        primary.copy(alpha = 0.25f),
    )

    Canvas(modifier = modifier) {
        var startAngle = -90f
        totals.take(5).forEachIndexed { index, value ->
            if (value <= 0L) return@forEachIndexed
            val sweep = value.toFloat() / total.toFloat() * 360f
            drawArc(
                color = shades[index % shades.size],
                startAngle = startAngle,
                sweepAngle = sweep,
                useCenter = false,
                style = Stroke(width = 16.dp.toPx()),
            )
            startAngle += sweep
        }
    }
}
