package com.example.petu.feature.nutrition.ui.nutrition

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.designsystem.theme.InstrumentSerif
import com.example.petu.core.designsystem.theme.PetuInkMuted

/** Nutrition's shell-dashboard card slot - see MiniApp.dashboardCard. Owns its own ViewModel. */
@Composable
fun NutritionDashboardCard(
    onOpenApp: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NutritionDashboardViewModel = hiltViewModel(),
) {
    val summary by viewModel.summary.collectAsState()

    PetuOutlineCard(modifier = modifier.fillMaxWidth().clickable(onClick = onOpenApp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            CategoryDot(color = AppTints.Nutrition.accent)
            SectionLabel(text = "Nutrition")
        }
        Column(modifier = Modifier.padding(top = 12.dp)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "${summary.consumedKcal}",
                    fontFamily = InstrumentSerif,
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = "of ${summary.targetKcal} kcal",
                    style = MaterialTheme.typography.labelSmall,
                    color = PetuInkMuted,
                )
            }
            NutritionBar(
                percent = summary.percentOfTarget,
                trackColor = AppTints.Nutrition.container,
                progressColor = AppTints.Nutrition.accent,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun CategoryDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(9.dp).background(color, CircleShape))
}

@Composable
private fun NutritionBar(
    percent: Int,
    trackColor: Color,
    progressColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(50))
            .background(trackColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(percent.coerceIn(0, 100) / 100f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(50))
                .background(progressColor)
        )
    }
}
