package com.mrperfectlyfine.petu.feature.finance.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionStyle
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuCardOnCream
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.core.sharing.data.model.SavedPerson
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.feature.finance.data.model.TxnSource
import com.mrperfectlyfine.petu.feature.finance.data.model.categoryLabel
import com.mrperfectlyfine.petu.feature.finance.domain.split.splitInfoOrNull
import com.mrperfectlyfine.petu.feature.finance.ui.home.formatMinorAsRupees
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Shared by recent and all transactions so dates and spacing stay consistent. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FinanceTransactionRow(
    txn: Txn,
    people: List<SavedPerson>,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    isSelectionMode: Boolean = false,
    selected: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    val date = txn.occurredAt.atZone(ZoneId.systemDefault()).toLocalDate()
    val signedAmount = (if (txn.direction == Direction.CREDIT) "+" else "-") + formatMinorAsRupees(txn.amountMinor)
    val split = txn.splitInfoOrNull()
    val splitLabel = when {
        split == null -> null
        txn.source == TxnSource.NEARBY_SPLIT -> {
            val sender = people.firstOrNull { it.deviceId == split.senderDeviceId }?.displayName ?: split.senderName
            "From $sender"
        }
        else -> {
            val names = split.participants
                .filter { it.included && it.amountMinor > 0 && it.deviceId != split.senderDeviceId }
                .map { participant ->
                    people.firstOrNull { it.deviceId == participant.deviceId }?.displayName ?: participant.name
                }
            if (names.isEmpty()) null else "Split with ${names.joinToString(", ")}"
        }
    }
    val status = buildList {
        if (txn.needsReview) add("Needs review")
        when (txn.aiAnalysisStatus) {
            "PENDING", "RUNNING" -> add("Analyzing…")
            "FAILED" -> add(txn.aiAnalysisError?.takeIf { it.isNotBlank() } ?: "Couldn't finish AI analysis")
        }
    }.joinToString(" · ")

    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (isSelectionMode) {
            Checkbox(checked = selected, onCheckedChange = { onClick() })
        } else {
            Column(
                modifier = Modifier
                    .width(32.dp)
                    .padding(top = 2.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(locale))
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium)
                Text(
                    date.format(DateTimeFormatter.ofPattern("MMM", locale)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = txn.merchant.ifBlank { "Unknown transaction" },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = txn.categoryLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = signedAmount,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    softWrap = false,
                    color = if (txn.direction == Direction.CREDIT) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
            if (status.isNotEmpty()) {
                Text(status, style = MaterialTheme.typography.bodySmall,
                    color = if (txn.aiAnalysisStatus == "FAILED") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (splitLabel != null) {
                Text(splitLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeToDeleteTransaction(
    onRequestDelete: () -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    val requestDelete = rememberUpdatedState(onRequestDelete)
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val swipeState = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    val onSwipe = remember(swipeState, scope) {
        { _: SwipeToDismissBoxValue ->
            scope.launch {
                swipeState.snapTo(SwipeToDismissBoxValue.Settled)
                requestDelete.value()
            }
            Unit
        }
    }
    val shape = MaterialTheme.shapes.medium
    SwipeToDismissBox(
        state = swipeState,
        modifier = Modifier.clip(shape),
        enableDismissFromStartToEnd = isRtl,
        enableDismissFromEndToStart = !isRtl,
        onDismiss = onSwipe,
        backgroundContent = {
            if (swipeState.dismissDirection != SwipeToDismissBoxValue.Settled) Box(
                modifier = Modifier.fillMaxSize()
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 16.dp),
                contentAlignment = if (isRtl) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) {
        content(
            Modifier.clip(shape).background(PetuCardOnCream).semantics {
                customActions = listOf(CustomAccessibilityAction("Delete transaction") {
                    requestDelete.value()
                    true
                })
            },
        )
    }
}

@Composable
internal fun DeleteTransactionDialog(txn: Txn, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete transaction?") },
        text = { Text("Delete ${txn.merchant.ifBlank { "this transaction" }} from Spends? This can't be undone.") },
        confirmButton = {
            PetuActionButton(onClick = onConfirm, style = PetuActionStyle.Destructive) { Text("Delete") }
        },
        dismissButton = { PetuActionButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
