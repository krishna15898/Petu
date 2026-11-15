package com.mrperfectlyfine.petu.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionStyle

@Composable
fun RestoreStateDialog(state: RestoreUiState, onRecover: () -> Unit) {
    if (state.stability.isStable && !state.recovering) return
    val busy = state.stability.restoring || state.recovering
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(if (busy) "Updating Petu data" else "Restore interrupted") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (busy) "Please wait while Petu finishes restoring your data."
                    else "Recover your previous data before using Petu. The selected backup will not be imported again.")
                if (busy) Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Restoring…")
                }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            if (!busy) PetuActionButton(onClick = onRecover, style = PetuActionStyle.Primary) {
                Text("Recover previous data")
            }
        },
    )
}
