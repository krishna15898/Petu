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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuAvatar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.miniapp.MiniApp
import com.example.petu.ui.profile.ProfileSummaryViewModel
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DashboardScreen(
    apps: List<MiniApp>,
    onOpenApp: (MiniApp) -> Unit,
    onEditProfile: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
    profileViewModel: ProfileSummaryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val profileState by profileViewModel.state.collectAsStateWithLifecycle()
    val cards = apps.mapNotNull { app -> app.dashboardCard?.let { app to it } }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp).padding(top = 4.dp, bottom = 8.dp),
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
                    Text(profileState.profile.name, style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionLabel(text = uiState.today.format(DASHBOARD_DATE_FORMAT))
                PetuAvatar(profileState.profile.name, profileState.profile.photoBase64,
                    modifier = Modifier.clickable(onClick = onEditProfile), size = 44.dp)
            }
        }

        if (cards.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                cards.take(2).forEach { (app, card) ->
                    Box(modifier = Modifier.weight(1f)) { card { onOpenApp(app) } }
                }
            }
            cards.drop(2).forEach { (app, card) -> card { onOpenApp(app) } }
        }
    }
}

private val DASHBOARD_DATE_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE '·' MMM d", Locale.getDefault())
