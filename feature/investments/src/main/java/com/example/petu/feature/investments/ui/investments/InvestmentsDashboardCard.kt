package com.example.petu.feature.investments.ui.investments

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.designsystem.theme.InstrumentSerif
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.investments.ui.home.formatMinorAsRupees

/** Investments' shell-dashboard card slot - see MiniApp.dashboardCard. Owns its own ViewModel. */
@Composable
fun InvestmentsDashboardCard(
    onOpenApp: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: InvestmentsDashboardViewModel = hiltViewModel(),
) {
    val summary by viewModel.summary.collectAsState()

    PetuOutlineCard(modifier = modifier.fillMaxWidth().fillMaxHeight().clickable(onClick = onOpenApp)) {
        SectionLabel(text = "Net Worth", color = AppTints.Investments.onContainer)

        Text(
            text = "Current net worth",
            style = MaterialTheme.typography.labelSmall,
            color = PetuInkMuted,
            modifier = Modifier.padding(top = 14.dp),
        )
        Text(
            text = formatMinorAsRupees(summary.netWorthMinor),
            fontFamily = InstrumentSerif,
            style = MaterialTheme.typography.headlineSmall,
        )

        Box(modifier = Modifier.weight(1f))
    }
}
