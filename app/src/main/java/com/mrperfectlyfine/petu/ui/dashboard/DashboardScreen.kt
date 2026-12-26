package com.mrperfectlyfine.petu.ui.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrperfectlyfine.petu.R
import com.mrperfectlyfine.petu.core.designsystem.components.PetuAvatar
import com.mrperfectlyfine.petu.core.designsystem.components.SectionLabel
import com.mrperfectlyfine.petu.core.miniapp.MiniApp
import com.mrperfectlyfine.petu.core.miniapp.DashboardWidgetSize
import com.mrperfectlyfine.petu.ui.profile.ProfileSummaryViewModel
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
private fun HomeMark() {
    val artwork = ImageBitmap.imageResource(R.drawable.ic_launcher_artwork)
    val purple = colorResource(R.color.ic_launcher_background)
    // Green has the largest contrast between the launcher background and white.
    // Map that range to opacity so the original antialiased edges and cutout survive.
    val mask = remember(purple) {
        val green = purple.green * 255f
        val scale = 255f / (255f - green)
        ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
            0f, 0f, 0f, 0f, purple.red * 255f,
            0f, 0f, 0f, 0f, green,
            0f, 0f, 0f, 0f, purple.blue * 255f,
            0f, scale, 0f, 0f, -green * scale,
        )))
    }
    Image(
        // Center the white mark from the 512px launcher artwork in the 1:2 Home slot.
        painter = BitmapPainter(artwork, IntOffset(164, 53), IntSize(200, 400), FilterQuality.Medium),
        contentDescription = null,
        colorFilter = mask,
        modifier = Modifier.size(width = 14.dp, height = 28.dp),
    )
}

@Composable
fun DashboardScreen(
    apps: List<MiniApp>,
    onOpenApp: (MiniApp) -> Unit,
    onEditProfile: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
    profileViewModel: ProfileSummaryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val profileState by profileViewModel.state.collectAsStateWithLifecycle()
    val layout = uiState.layout
    val byId = apps.associateBy { it.manifest.id }
    val widgetIds = apps.filter { it.dashboardCard != null }.map { it.manifest.id }
    val shortcutIds = byId.keys.toList()
    val orderedWidgets = orderedHomeIds(layout.widgetOrder, widgetIds)
    val visibleWidgets = orderedWidgets.filterNot { it in layout.hiddenWidgets }
    val orderedShortcuts = orderedHomeIds(layout.shortcutOrder, shortcutIds)
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var editedId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingWidget by rememberSaveable { mutableStateOf(true) }
    fun edit(id: String, widget: Boolean) {
        editingWidget = widget
        editedId = id
    }
    fun sizeFor(id: String) = layout.widgetSizes[id] ?: byId.getValue(id).manifest.defaultWidgetSize

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HomeMark()
                Text("petu", style = MaterialTheme.typography.headlineMedium)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionLabel(text = uiState.today.format(DASHBOARD_DATE_FORMAT))
                IconButton(onClick = { editorOpen = true }) {
                    Icon(Icons.Filled.Edit, contentDescription = "Customize Home")
                }
                PetuAvatar(
                    profileState.profile.name,
                    profileState.profile.photoBase64,
                    modifier = Modifier.clickable(onClick = onEditProfile),
                    size = 44.dp,
                )
            }
        }

        if (visibleWidgets.isNotEmpty()) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val twoColumns = maxWidth >= 310.dp && LocalDensity.current.fontScale < 1.3f
                val rows = widgetRows(visibleWidgets, twoColumns, ::sizeFor)
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (row in rows) {
                        val halfWidth = twoColumns && sizeFor(row.first()) == DashboardWidgetSize.COMPACT
                        Row(
                            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            for (id in row) key(id) {
                                val app = byId.getValue(id)
                                val gesture = Modifier.combinedClickable(
                                    onClick = { onOpenApp(app) },
                                    onLongClickLabel = "Customize ${app.manifest.displayName} widget",
                                    onLongClick = { edit(id, true) },
                                )
                                val cell = if (halfWidth) Modifier.weight(1f).fillMaxHeight() else Modifier.fillMaxWidth()
                                Box(cell) { app.dashboardCard?.invoke(sizeFor(id), gesture) }
                            }
                            if (halfWidth && row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        if (apps.isNotEmpty()) {
            SectionLabel(
                text = "Mini apps",
                modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp),
            )
            orderedShortcuts.map(byId::getValue).chunked(4).forEach { rowApps ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rowApps.forEach { app ->
                        MiniAppLauncher(
                            app = app,
                            onClick = { onOpenApp(app) },
                            onLongClick = { edit(app.manifest.id, false) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(4 - rowApps.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
    if (editorOpen || editedId != null) {
        val picked = editedId?.let(byId::get)
        if (picked == null) {
            HomeCustomizationDialog(
                widgets = orderedWidgets.map(byId::getValue),
                shortcuts = orderedShortcuts.map(byId::getValue),
                hidden = layout.hiddenWidgets,
                onEdit = ::edit,
                onRestore = { id -> viewModel.customize { it.copy(hiddenWidgets = it.hiddenWidgets - id) } },
                onClose = { editorOpen = false },
            )
        } else {
            val id = picked.manifest.id
            val order = if (editingWidget) visibleWidgets else orderedShortcuts
            HomeItemDialog(
                name = picked.manifest.displayName,
                size = if (editingWidget) sizeFor(id) else null,
                position = order.indexOf(id),
                count = order.size,
                onResize = { size -> viewModel.customize { it.copy(widgetSizes = it.widgetSizes + (id to size)) } },
                onMove = { offset ->
                    val movingWidget = editingWidget
                    viewModel.customize { current ->
                        if (movingWidget) current.copy(widgetOrder = moveHomeItem(
                            orderedHomeIds(current.widgetOrder, widgetIds), id, offset, current.hiddenWidgets))
                        else current.copy(shortcutOrder = moveHomeItem(
                            orderedHomeIds(current.shortcutOrder, shortcutIds), id, offset))
                    }
                },
                onRemove = {
                    viewModel.customize { it.copy(hiddenWidgets = it.hiddenWidgets + id) }
                    editedId = null
                },
                onClose = { editedId = null },
            )
        }
    }
}

@Composable
private fun MiniAppLauncher(
    app: MiniApp,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = app.manifest.accentColor ?: MaterialTheme.colorScheme.primary
    Column(
        modifier = modifier.combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
            onLongClickLabel = "Move ${app.manifest.displayName} shortcut",
        ).padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .background(accent.copy(alpha = 0.18f), RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = app.manifest.icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(27.dp),
            )
        }
        Text(
            text = app.manifest.displayName,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
        )
    }
}

private val DASHBOARD_DATE_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE '·' MMM d", Locale.getDefault())
