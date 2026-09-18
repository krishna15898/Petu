package com.example.petu.feature.investments.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.example.petu.core.designsystem.components.PetuDatePickerDialog
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.SectionLabel
import java.time.LocalDate

/** Shared by instrument/liability editors and backed by the app-wide compact picker. */
@Composable
fun EditorDateField(label: String, date: LocalDate?, onDateSelected: (LocalDate?) -> Unit) {
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        PetuDatePickerDialog(
            initialDate = date ?: LocalDate.now(),
            onDismiss = { showDatePicker = false },
            onDateSelected = {
                showDatePicker = false
                onDateSelected(it)
            },
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel(text = label)
        PetuPillButton(text = date?.toString() ?: "Not set", onClick = { showDatePicker = true })
    }
}
