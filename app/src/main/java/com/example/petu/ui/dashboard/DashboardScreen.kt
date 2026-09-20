package com.example.petu.ui.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuAvatar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.ui.profile.ProfileSummaryViewModel
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DashboardScreen(
    onNavigateToNutrition: () -> Unit,
    onNavigateToPeriod: () -> Unit,
    onNavigateToFinance: () -> Unit,
    onEditProfile: () -> Unit,
    onManagePeople: () -> Unit,
    nutritionDashboardCard: @Composable (onOpenApp: () -> Unit) -> Unit,
    periodDashboardCard: @Composable (onOpenApp: () -> Unit) -> Unit,
    financeDashboardCard: @Composable (onOpenApp: () -> Unit) -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
    profileViewModel: ProfileSummaryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()
    val profileState by profileViewModel.state.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 4.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text("petu", style = MaterialTheme.typography.headlineMedium)
                if (profileState.profile.name != "Petu user") {
                    Text(
                        profileState.profile.name,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionLabel(text = uiState.today.format(DASHBOARD_DATE_FORMAT))
                PetuAvatar(
                    name = profileState.profile.name,
                    photoBase64 = profileState.profile.photoBase64,
                    modifier = Modifier.clickable(onClick = onEditProfile),
                    size = 44.dp,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(modifier = Modifier.weight(1f)) { financeDashboardCard(onNavigateToFinance) }
            Box(modifier = Modifier.weight(1f)) { nutritionDashboardCard(onNavigateToNutrition) }
        }

        periodDashboardCard(onNavigateToPeriod)

        if (profileState.pendingShares > 0) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onManagePeople),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "${profileState.pendingShares} shared expense${if (profileState.pendingShares == 1) "" else "s"} waiting to sync",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        "Tap to see saved people and delivery status.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

private val DASHBOARD_DATE_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE '·' MMM d", Locale.getDefault())
