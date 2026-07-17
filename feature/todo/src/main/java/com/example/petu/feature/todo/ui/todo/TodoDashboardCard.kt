package com.example.petu.feature.todo.ui.todo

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.designsystem.theme.InstrumentSerif
import com.example.petu.core.designsystem.theme.PetuInkMuted

/** Todo's shell-dashboard card slot - see MiniApp.dashboardCard. Owns its own ViewModel. */
@Composable
fun TodoDashboardCard(
    onOpenApp: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TodoDashboardViewModel = hiltViewModel(),
) {
    val summary by viewModel.summary.collectAsState()

    PetuOutlineCard(modifier = modifier.fillMaxWidth().clickable(onClick = onOpenApp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            CategoryDot(color = AppTints.Todo.accent)
            SectionLabel(text = "Todo")
        }
        Row(
            modifier = Modifier.padding(top = 12.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(text = "${summary.dueToday}", fontFamily = InstrumentSerif, style = MaterialTheme.typography.headlineMedium)
            Text(text = "due today", style = MaterialTheme.typography.labelSmall, color = PetuInkMuted)
        }
        if (summary.overdue > 0) {
            Text(
                text = "${summary.overdue} overdue",
                style = MaterialTheme.typography.labelSmall,
                color = AppTints.Todo.onContainer,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .background(AppTints.Todo.container, RoundedCornerShape(100))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            )
        }
        summary.topTitles.firstOrNull()?.let { title ->
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = PetuInkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun CategoryDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(9.dp).background(color, CircleShape))
}
