package com.mrperfectlyfine.petu.feature.finance.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mrperfectlyfine.petu.core.designsystem.components.*
import com.mrperfectlyfine.petu.feature.finance.data.model.AccountType

@Composable
fun FinanceAccountDialog(saving: Boolean, error: String?, onDismiss: () -> Unit, onSave: (String, AccountType) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(AccountType.WALLET) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it.take(80) }, label = { Text("Account name") },
                    enabled = !saving, singleLine = true, modifier = Modifier.fillMaxWidth())
                PetuSelectField(label = "Type", value = type.name.lowercase().replaceFirstChar(Char::titlecase), enabled = !saving) { close ->
                    AccountType.entries.forEach { item -> PetuSelectOption(item.name.lowercase().replaceFirstChar(Char::titlecase),
                        selected = type == item, onClick = { type = item; close() }) }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { PetuActionButton(onClick = { onSave(name, type) }, enabled = name.isNotBlank() && !saving,
            style = PetuActionStyle.Primary) { Text(if (saving) "Creating…" else "Create") } },
        dismissButton = { PetuActionButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") } },
    )
}
