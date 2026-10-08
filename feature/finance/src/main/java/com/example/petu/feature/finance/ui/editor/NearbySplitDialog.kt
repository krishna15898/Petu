package com.example.petu.feature.finance.ui.editor

import com.example.petu.core.designsystem.components.PetuActionButton
import com.example.petu.core.designsystem.components.PetuActionStyle

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.petu.core.designsystem.components.PetuAvatar
import com.example.petu.feature.finance.data.model.SavedPerson
import com.example.petu.feature.finance.domain.split.SplitInfo
import com.example.petu.feature.finance.domain.split.equalSplitAmounts
import com.example.petu.feature.finance.domain.split.equalSplitPercentages
import java.math.BigDecimal
import kotlin.math.roundToInt

private const val SELF_ID = "__self__"

private enum class SplitMode { EQUAL, PERCENT, AMOUNT }

@Composable
fun NearbySplitDialog(
    people: List<SavedPerson>,
    onlineIds: Set<String>,
    totalAmountMinor: Long,
    onDismiss: () -> Unit,
    onManagePeople: () -> Unit,
    onConfirm: (recipientIds: List<String>, percents: List<Int>?, amountsMinor: List<Long>?) -> Unit,
) {
    val saved = people.filter { it.isSaved }.sortedBy { it.displayName.lowercase() }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var mode by remember { mutableStateOf(SplitMode.EQUAL) }
    var percentages by remember { mutableStateOf(mapOf(SELF_ID to "100")) }
    var amountTexts by remember(totalAmountMinor) {
        mutableStateOf(mapOf(SELF_ID to formatSplitAmountMinor(totalAmountMinor)))
    }

    fun reset(ids: Set<String>) {
        val orderedIds = saved.filter { it.deviceId in ids }.map { it.deviceId }
        val participantIds = listOf(SELF_ID) + orderedIds
        val equalPercents = equalSplitPercentages(participantIds.size)
        percentages = participantIds.zip(equalPercents.map(Int::toString)).toMap()

        val equalAmounts = if (participantIds.size >= 2) {
            equalSplitAmounts(totalAmountMinor, participantIds.size)
        } else {
            listOf(totalAmountMinor)
        }
        amountTexts = participantIds.zip(equalAmounts.map(::formatSplitAmountMinor)).toMap()
    }

    LaunchedEffect(saved.map { it.deviceId }, totalAmountMinor) {
        val available = selectedIds.intersect(saved.map { it.deviceId }.toSet())
        if (available != selectedIds) selectedIds = available
        reset(available)
    }

    val ordered = saved.filter { it.deviceId in selectedIds }
    val participantIds = listOf(SELF_ID) + ordered.map { it.deviceId }

    val selfPercent = percentages[SELF_ID]?.toIntOrNull() ?: 0
    val peerPercents = ordered.map { percentages[it.deviceId]?.toIntOrNull() ?: 0 }
    val percentTotal = selfPercent + peerPercents.sum()

    val editableAmountIds = participantIds.dropLast(1)
    val enteredAmounts = editableAmountIds.map { parseSplitAmountMinor(amountTexts[it].orEmpty()) }
    val enteredAmountTotal = enteredAmounts.filterNotNull().sum()
    val remainingAmount = if (
        participantIds.size >= 2 &&
        enteredAmounts.size == enteredAmounts.count { it != null }
    ) {
        totalAmountMinor - enteredAmountTotal
    } else {
        null
    }
    val customAmounts = remainingAmount
        ?.takeIf { it > 0 }
        ?.let { enteredAmounts.filterNotNull() + it }

    val valid = when (mode) {
        SplitMode.EQUAL -> ordered.isNotEmpty() && totalAmountMinor > 0
        SplitMode.PERCENT ->
            ordered.isNotEmpty() &&
                selfPercent in 1..100 &&
                peerPercents.all { it in 1..100 } &&
                percentTotal == 100
        SplitMode.AMOUNT ->
            ordered.isNotEmpty() &&
                customAmounts?.size == participantIds.size &&
                customAmounts.all { it > 0 } &&
                customAmounts.sum() == totalAmountMinor
    } && ordered.size <= 7

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split expense") },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Choose saved people to split with. Offline shares send when you reconnect to the same Wi-Fi.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == SplitMode.EQUAL,
                        onClick = { mode = SplitMode.EQUAL },
                        label = { Text("Equally") },
                    )
                    FilterChip(
                        selected = mode == SplitMode.PERCENT,
                        onClick = {
                            mode = SplitMode.PERCENT
                            reset(selectedIds)
                        },
                        label = { Text("Custom %") },
                    )
                    FilterChip(
                        selected = mode == SplitMode.AMOUNT,
                        onClick = {
                            mode = SplitMode.AMOUNT
                            reset(selectedIds)
                        },
                        label = { Text("Amount") },
                    )
                }

                val selfIsAuto = mode == SplitMode.AMOUNT && participantIds.lastOrNull() == SELF_ID
                ShareRow(
                    name = "You",
                    photo = null,
                    subtitle = "This device",
                    selected = true,
                    onSelect = null,
                    percentage = if (mode == SplitMode.PERCENT) percentages[SELF_ID].orEmpty() else null,
                    onPercentage = { percentages = percentages + (SELF_ID to it) },
                    amount = if (mode == SplitMode.AMOUNT) {
                        if (selfIsAuto) remainingAmount?.takeIf { it > 0 }?.let(::formatSplitAmountMinor).orEmpty()
                        else amountTexts[SELF_ID].orEmpty()
                    } else {
                        null
                    },
                    amountReadOnly = selfIsAuto,
                    amountError = mode == SplitMode.AMOUNT && selfIsAuto && remainingAmount != null && remainingAmount <= 0,
                    onAmount = { amountTexts = amountTexts + (SELF_ID to it) },
                )

                if (saved.isEmpty()) {
                    Text(
                        "No saved people yet. Open People & sharing to pair with someone first.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }

                saved.forEach { person ->
                    val selected = person.deviceId in selectedIds
                    val isAutoAmount =
                        mode == SplitMode.AMOUNT &&
                            selected &&
                            participantIds.lastOrNull() == person.deviceId
                    ShareRow(
                        name = person.displayName,
                        photo = person.photoBase64,
                        subtitle = if (person.deviceId in onlineIds) "Nearby now" else "Offline · will send later",
                        selected = selected,
                        onSelect = { checked ->
                            if (!checked || selectedIds.size < 7) {
                                val next = if (checked) selectedIds + person.deviceId else selectedIds - person.deviceId
                                selectedIds = next
                                reset(next)
                            }
                        },
                        percentage = if (mode == SplitMode.PERCENT && selected) {
                            percentages[person.deviceId].orEmpty()
                        } else {
                            null
                        },
                        onPercentage = { percentages = percentages + (person.deviceId to it) },
                        amount = if (mode == SplitMode.AMOUNT && selected) {
                            if (isAutoAmount) remainingAmount?.takeIf { it > 0 }?.let(::formatSplitAmountMinor).orEmpty()
                            else amountTexts[person.deviceId].orEmpty()
                        } else {
                            null
                        },
                        amountReadOnly = isAutoAmount,
                        amountError = isAutoAmount && remainingAmount != null && remainingAmount <= 0,
                        onAmount = { amountTexts = amountTexts + (person.deviceId to it) },
                    )
                }

                PetuActionButton(onClick = onManagePeople) { Text("Manage saved people") }

                when {
                    mode == SplitMode.PERCENT && ordered.isNotEmpty() -> {
                        Text(
                            "Total: $percentTotal%",
                            color = if (percentTotal == 100) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        )
                    }
                    mode == SplitMode.AMOUNT && ordered.isNotEmpty() -> {
                        val message = if (remainingAmount != null && remainingAmount > 0) {
                            "Last share auto-fills to ₹${formatSplitAmountMinor(remainingAmount)} · total ₹${formatSplitAmountMinor(totalAmountMinor)}"
                        } else {
                            "Entered shares must leave at least ₹0.01 for the last person."
                        }
                        Text(
                            message,
                            color = if (valid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                Text(
                    "Selected people will see the split details and original transaction message. Your note and saved nicknames stay private. Petu does not transfer money.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            PetuActionButton(
                enabled = valid,
                onClick = {
                    onConfirm(
                        ordered.map { it.deviceId },
                        if (mode == SplitMode.PERCENT) listOf(selfPercent) + peerPercents else null,
                        if (mode == SplitMode.AMOUNT) customAmounts else null,
                    )
                }, style = PetuActionStyle.Primary) { Text("Save split") }
        },
        dismissButton = { PetuActionButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ShareRow(
    name: String,
    photo: String?,
    subtitle: String,
    selected: Boolean,
    onSelect: ((Boolean) -> Unit)?,
    percentage: String? = null,
    onPercentage: (String) -> Unit = {},
    amount: String? = null,
    amountReadOnly: Boolean = false,
    amountError: Boolean = false,
    onAmount: (String) -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Checkbox(selected, onCheckedChange = onSelect)
        }
        PetuAvatar(name, photo, size = 32.dp)
        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (percentage != null) {
            OutlinedTextField(
                value = percentage,
                onValueChange = { value -> onPercentage(value.filter(Char::isDigit).take(3)) },
                suffix = { Text("%") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(90.dp),
            )
        } else if (amount != null) {
            OutlinedTextField(
                value = amount,
                onValueChange = { value ->
                    val next = value.take(24)
                    if (next.isEmpty() || Regex("[0-9]*(?:\\.[0-9]{0,2})?").matches(next)) {
                        onAmount(next)
                    }
                },
                prefix = { Text("₹") },
                readOnly = amountReadOnly,
                isError = amountError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.width(118.dp),
            )
        }
    }
}

@Composable
fun EditSplitDialog(
    split: SplitInfo,
    onDismiss: () -> Unit,
    onConfirm: (percents: List<Int>?, amountsMinor: List<Long>?) -> Unit,
) {
    val initialPercents = remember(split.revision) {
        split.allocationPercents ?: run {
            val derived = split.participants.map {
                ((it.amountMinor.toDouble() * 100.0) / split.originalAmountMinor.toDouble())
                    .roundToInt()
                    .coerceAtLeast(1)
            }.toMutableList()
            if (derived.isNotEmpty()) {
                derived[0] = (derived[0] + (100 - derived.sum())).coerceAtLeast(1)
            }
            derived
        }
    }
    val initialAmounts = remember(split.revision) { split.participants.map { it.amountMinor } }
    var mode by remember(split.revision) {
        mutableStateOf(if (split.allocationPercents == null) SplitMode.AMOUNT else SplitMode.PERCENT)
    }
    var percentValues by remember(split.revision) {
        mutableStateOf(initialPercents.map(Int::toString))
    }
    var amountValues by remember(split.revision) {
        mutableStateOf(initialAmounts.map(::formatSplitAmountMinor))
    }

    val parsedPercents = percentValues.map { it.toIntOrNull() ?: 0 }
    val percentValid =
        parsedPercents.size == split.participants.size &&
            parsedPercents.all { it in 1..100 } &&
            parsedPercents.sum() == 100

    val editableAmountCount = (split.participants.size - 1).coerceAtLeast(0)
    val enteredAmounts = amountValues.take(editableAmountCount).map(::parseSplitAmountMinor)
    val enteredTotal = enteredAmounts.filterNotNull().sum()
    val remaining = if (enteredAmounts.size == enteredAmounts.count { it != null }) {
        split.originalAmountMinor - enteredTotal
    } else {
        null
    }
    val parsedAmounts = remaining
        ?.takeIf { it > 0 }
        ?.let { enteredAmounts.filterNotNull() + it }
    val amountValid =
        parsedAmounts?.size == split.participants.size &&
            parsedAmounts.all { it > 0 } &&
            parsedAmounts.sum() == split.originalAmountMinor

    val changed = when (mode) {
        SplitMode.PERCENT -> percentValid && parsedPercents != initialPercents
        SplitMode.AMOUNT -> amountValid && parsedAmounts != initialAmounts
        SplitMode.EQUAL -> false
    }
    val valid = when (mode) {
        SplitMode.PERCENT -> percentValid
        SplitMode.AMOUNT -> amountValid
        SplitMode.EQUAL -> false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit split") },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Adjust each person's share. The last amount auto-fills so the split always matches the original total.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == SplitMode.PERCENT,
                        onClick = { mode = SplitMode.PERCENT },
                        label = { Text("Custom %") },
                    )
                    FilterChip(
                        selected = mode == SplitMode.AMOUNT,
                        onClick = { mode = SplitMode.AMOUNT },
                        label = { Text("Amount") },
                    )
                }
                split.participants.forEachIndexed { index, person ->
                    val isLast = index == split.participants.lastIndex
                    ShareRow(
                        name = person.name,
                        photo = person.photoBase64,
                        subtitle = if (index == 0) "You" else "Shared participant",
                        selected = true,
                        onSelect = null,
                        percentage = if (mode == SplitMode.PERCENT) {
                            percentValues.getOrElse(index) { "" }
                        } else {
                            null
                        },
                        onPercentage = { next ->
                            percentValues = percentValues.toMutableList().also { list -> list[index] = next }
                        },
                        amount = if (mode == SplitMode.AMOUNT) {
                            if (isLast) remaining?.takeIf { it > 0 }?.let(::formatSplitAmountMinor).orEmpty()
                            else amountValues.getOrElse(index) { "" }
                        } else {
                            null
                        },
                        amountReadOnly = mode == SplitMode.AMOUNT && isLast,
                        amountError = mode == SplitMode.AMOUNT && isLast && remaining != null && remaining <= 0,
                        onAmount = { next ->
                            amountValues = amountValues.toMutableList().also { list -> list[index] = next }
                        },
                    )
                }
                when (mode) {
                    SplitMode.PERCENT -> Text(
                        "Total: ${parsedPercents.sum()}%",
                        color = if (percentValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                    SplitMode.AMOUNT -> Text(
                        if (remaining != null && remaining > 0) {
                            "Last share auto-fills to ₹${formatSplitAmountMinor(remaining)} · total ₹${formatSplitAmountMinor(split.originalAmountMinor)}"
                        } else {
                            "Entered shares must leave at least ₹0.01 for the last person."
                        },
                        color = if (amountValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    SplitMode.EQUAL -> Unit
                }
            }
        },
        confirmButton = {
            PetuActionButton(
                enabled = valid && changed,
                onClick = {
                    onConfirm(
                        if (mode == SplitMode.PERCENT) parsedPercents else null,
                        if (mode == SplitMode.AMOUNT) parsedAmounts else null,
                    )
                }, style = PetuActionStyle.Primary) { Text("Save split") }
        },
        dismissButton = { PetuActionButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun parseSplitAmountMinor(raw: String): Long? = runCatching {
    val value = raw.trim()
    require(value.length in 1..24 && Regex("[0-9]+(?:\\.[0-9]{0,2})?").matches(value))
    BigDecimal(value).movePointRight(2).longValueExact().takeIf { it > 0 }
}.getOrNull()

private fun formatSplitAmountMinor(amountMinor: Long): String =
    BigDecimal.valueOf(amountMinor, 2).stripTrailingZeros().toPlainString()
