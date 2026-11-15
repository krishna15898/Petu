package com.mrperfectlyfine.petu.feature.nutrition.ui.settings

import androidx.compose.foundation.layout.WindowInsets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.AlertDialog
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListDivider
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListRow
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInkMuted

@Composable
fun NutritionSettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToTargets: () -> Unit,
    onNavigateToSavedMeals: () -> Unit,
) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
        ) {
            PetuTopBar(title = "Nutrition settings", onNavigateBack = onNavigateBack)
            Spacer(modifier = Modifier.height(12.dp))
            NutritionSettingsContent(
                onNavigateToTargets = onNavigateToTargets,
                onNavigateToSavedMeals = onNavigateToSavedMeals,
            )
        }
    }
}

@Composable
fun NutritionSettingsContent(
    onNavigateToTargets: () -> Unit,
    onNavigateToSavedMeals: () -> Unit,
    viewModel: NutritionSettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val linked by viewModel.linked.collectAsStateWithLifecycle()
    val unconfirmed by viewModel.unconfirmedUploads.collectAsStateWithLifecycle()
    var reviewUpload by remember { mutableStateOf<com.mrperfectlyfine.petu.feature.nutrition.data.model.GoogleHealthUpload?>(null) }
    var manageConnection by remember { mutableStateOf(false) }
    var showHealthDisclosure by rememberSaveable { mutableStateOf(false) }
    PetuOutlineCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
    ) {
        PetuListRow(
            title = "Daily Nutrition Targets",
            subtitle = "Set your daily goals for all nutrients",
            onClick = onNavigateToTargets,
            trailing = { RowChevron() },
        )
        PetuListDivider()
        PetuListRow(
            title = "Favourite meals",
            subtitle = "Manage meals you want to reuse quickly",
            onClick = onNavigateToSavedMeals,
            trailing = { RowChevron() },
        )
        if (com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthConfig.ENABLED) {
            PetuListDivider()
            PetuListRow(
                title = if (linked) "Google Health connected" else "Connect to Google Health",
                subtitle = if (linked) "Manage meal syncing and connection" else "Sync meals with Google Health (Fitbit)",
                onClick = { if (linked) manageConnection = true else showHealthDisclosure = true },
                trailing = { RowChevron() },
            )
        }
    }
    if (com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthConfig.ENABLED && showHealthDisclosure) AlertDialog(
        onDismissRequest = { showHealthDisclosure = false },
        title = { Text("Connect your Google Health meals") },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("Petu requests nutrition read access to verify your Google Health account identity and link meals to the right account.")
            Spacer(Modifier.height(12.dp))
            Text("When you sync, Petu sends meal names, logged times and nutrient amounts to Google Health. Write access lets Petu add meals and replace or delete the meal records it created.")
            Spacer(Modifier.height(12.dp))
            Text("This connection is optional. You can keep tracking meals locally without connecting. Disconnecting stops future syncing but does not delete meals already in Google Health or revoke your Google account grant.")
        } },
        confirmButton = { PetuPillButton("Continue to Google", onClick = {
            showHealthDisclosure = false
            viewModel.connectGoogleHealth(context)
        }) },
        dismissButton = { PetuOutlinedPillButton("Not now", onClick = { showHealthDisclosure = false }) },
    )
    if (com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthConfig.ENABLED && unconfirmed.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
            Text("Review unconfirmed uploads (${unconfirmed.size})", style = MaterialTheme.typography.titleSmall)
            Text("These deleted meals may still have a copy in Google Health. Check the food log in the account used for the meal.", style = MaterialTheme.typography.bodySmall)
            unconfirmed.forEach { upload ->
                PetuListRow(title = upload.foodName,
                    subtitle = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(upload.timestamp)),
                    onClick = { reviewUpload = upload }, trailing = { RowChevron() })
            }
        }
    }
    reviewUpload?.takeIf { com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthConfig.ENABLED }?.let { upload -> AlertDialog(
        onDismissRequest = { reviewUpload = null },
        title = { Text("Check Google Health") },
        text = { Text("Check for “${upload.foodName}” in the Google Health account used for this meal. Remove any copy there before clearing this reminder. This does not upload another meal.") },
        confirmButton = { PetuPillButton("Checked — clear reminder", onClick = {
            reviewUpload = null; viewModel.clearReviewedUpload(upload.attemptId)
        }) },
        dismissButton = { PetuOutlinedPillButton("Cancel", onClick = { reviewUpload = null }) },
    ) }
    if (com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthConfig.ENABLED && manageConnection) AlertDialog(
        onDismissRequest = { manageConnection = false },
        title = { Text("Google Health") },
        text = { Column {
            Text("Disconnecting stops future syncing in Petu and keeps your meals in both apps. Remove Petu's Google grant through your account permissions.")
            Spacer(Modifier.height(8.dp))
            PetuOutlinedPillButton("Google account permissions", onClick = {
                try { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse(com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthConfig.PERMISSIONS_URL))) }
                catch (_: android.content.ActivityNotFoundException) { viewModel.permissionsUnavailable() }
            })
        } },
        confirmButton = { PetuPillButton(text = "Reconnect", onClick = {
            manageConnection = false; showHealthDisclosure = true
        }) },
        dismissButton = { PetuOutlinedPillButton(text = "Disconnect", onClick = {
            manageConnection = false; viewModel.disconnectGoogleHealth()
        }) },
    )
}

@Composable
private fun RowChevron() {
    Text(text = "›", fontSize = 18.sp, color = PetuInkMuted)
}
