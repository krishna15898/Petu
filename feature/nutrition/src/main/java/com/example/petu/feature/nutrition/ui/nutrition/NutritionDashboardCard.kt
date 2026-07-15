package com.example.petu.feature.nutrition.ui.nutrition

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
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
        Row(
            modifier = Modifier.padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NutritionRing(
                percent = summary.percentOfTarget,
                trackColor = AppTints.Nutrition.container,
                progressColor = AppTints.Nutrition.accent,
            )
            Column {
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
        }
    }
}

@Composable
private fun CategoryDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(9.dp).background(color, CircleShape))
}

@Composable
private fun NutritionRing(
    percent: Int,
    trackColor: Color,
    progressColor: Color,
    modifier: Modifier = Modifier,
) {
    val size = 64.dp
    val strokeWidth = 7.dp
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val strokeWidthPx = strokeWidth.toPx()
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
            )
            drawArc(
                color = progressColor,
                startAngle = -90f,
                sweepAngle = 360f * (percent.coerceIn(0, 100) / 100f),
                useCenter = false,
                style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
            )
        }
        Text(text = "$percent%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }
}
