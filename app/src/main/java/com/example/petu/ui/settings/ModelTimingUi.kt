package com.example.petu.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.petu.core.ai.catalog.ModelInfo
import com.example.petu.core.ai.timing.LocalTimingReference
import com.example.petu.core.ai.timing.ModelRunTiming
import com.example.petu.core.ai.timing.RunTimingAverage
import com.example.petu.core.ai.timing.averageFor
import com.example.petu.core.designsystem.components.PetuActionButton
import java.util.Locale

internal fun timingSeconds(milliseconds: Double): String =
    if (milliseconds < 1000) "<1 s" else String.format(Locale.getDefault(), "%.1f s", milliseconds / 1000)

internal fun timingAverageLabel(average: RunTimingAverage): String =
    "Average ${timingSeconds(average.averageMillis)} · ${average.count} ${if (average.count == 1) "run" else "runs"}" +
        if (average.failed > 0) " · ${average.failed} failed" else ""

internal fun modelTimingLabel(modelId: String, runs: List<ModelRunTiming>): String {
    runs.averageFor(modelId)?.let { return timingAverageLabel(it) + " on this device" }
    val reference = LocalTimingReference.models[modelId]
    return if (reference == null) "No runs measured on this device yet"
        else "Test CPU: ~${timingSeconds(reference.textAverageSeconds * 1000)} per text task"
}

internal fun timingTaskLabel(id: String): String = when (id) {
    "nutrition.analyze_text" -> "Meal description"
    "nutrition.analyze_image" -> "Meal photo"
    "nutrition.compute_targets" -> "Nutrition targets"
    "nutrition.edit_with_ai" -> "AI meal edits"
    "finance.analyze_rule" -> "Spend rule analysis"
    "finance.extract_title" -> "Spend title"
    "finance.categorize" -> "Spend category"
    else -> "Other analysis"
}

@Composable
internal fun ModelRunTimesDialog(model: ModelInfo, runs: List<ModelRunTiming>, onDismiss: () -> Unit) {
    val own = runs.averageFor(model.id)
    val tasks = runs.filter { it.modelId == model.id }.map { it.taskId }.distinct()
    val reference = LocalTimingReference.models[model.id]
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${model.displayName} run times") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("On this device", style = MaterialTheme.typography.titleSmall)
                Text(own?.let(::timingAverageLabel) ?: "Use this model to start measuring its run times.")
                tasks.forEach { task ->
                    runs.averageFor(model.id, task)?.let { Text("${timingTaskLabel(task)}: ${timingAverageLabel(it)}") }
                }
                Text("Averages use the last 10 completed runs, or fewer while learning. Each task also keeps its last 10. Failed runs are included and labelled; cancelled runs are excluded. Times include waiting for AI and loading the model.",
                    style = MaterialTheme.typography.bodySmall)
                if (reference != null) {
                    Text("Reference CPU tests", style = MaterialTheme.typography.titleSmall)
                    Text("Text task average: ${timingSeconds(reference.textAverageSeconds * 1000)} (${reference.textRuns} runs)")
                    reference.tasks.forEach { (task, value) ->
                        Text("${timingTaskLabel(task)}: ${timingSeconds(value.first * 1000)} (${value.second} runs)")
                    }
                    Text("Measured with synthetic inputs on a Linux CPU with a fresh model engine for each run. Your phone, inputs and model loading can change these times. Speed does not indicate accuracy.",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { PetuActionButton(onClick = onDismiss) { Text("Close") } },
    )
}
