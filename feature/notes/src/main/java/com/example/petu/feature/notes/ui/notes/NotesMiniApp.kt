package com.example.petu.feature.notes.ui.notes

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.MiniApp
import com.example.petu.core.miniapp.MiniAppManifest
import com.example.petu.core.miniapp.SettingsEntry
import com.example.petu.feature.notes.domain.service.NotesBackupContributor
import com.example.petu.feature.notes.ui.archive.NotesArchiveScreen
import com.example.petu.feature.notes.ui.editor.NoteEditorScreen
import com.example.petu.feature.notes.ui.editor.NoteEditorViewModel
import com.example.petu.feature.notes.ui.home.NotesHomeScreen
import com.example.petu.feature.notes.ui.navigation.NoteEditorRoute
import com.example.petu.feature.notes.ui.navigation.NotesArchiveRoute
import com.example.petu.feature.notes.ui.navigation.NotesHomeRoute
import javax.inject.Inject

class NotesMiniApp @Inject constructor(
    private val notesBackupContributor: NotesBackupContributor,
) : MiniApp {

    override val manifest = MiniAppManifest(
        id = "notes",
        displayName = "Notes",
        icon = Icons.Filled.Notes,
        accentColor = AppTints.Notes.accent,
        entryRoute = NotesHomeRoute,
        order = 2,
    )

    override val dashboardCard: (@Composable (onOpenApp: () -> Unit) -> Unit) = { onOpenApp ->
        NotesDashboardCard(onOpenApp = onOpenApp)
    }

    override val settingsEntries: List<SettingsEntry> = emptyList()

    override val backupContributor: BackupContributor = notesBackupContributor

    // No permissions, no workers, no notification channels - per 04-feature-specs/notes.md.

    override fun NavGraphBuilder.registerNavGraph(navController: NavHostController) {
        composable<NotesHomeRoute> {
            NotesHomeScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToNote = { noteId -> navController.navigate(NoteEditorRoute(noteId)) },
                onNavigateToNewNote = { navController.navigate(NoteEditorRoute()) },
                onNavigateToArchive = { navController.navigate(NotesArchiveRoute) },
            )
        }

        composable<NoteEditorRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<NoteEditorRoute>()
            val viewModel: NoteEditorViewModel = hiltViewModel()
            LaunchedEffect(route.noteId) { viewModel.load(route.noteId) }
            NoteEditorScreen(
                onNavigateBack = { navController.popBackStack() },
                viewModel = viewModel,
            )
        }

        composable<NotesArchiveRoute> {
            NotesArchiveScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToNote = { noteId -> navController.navigate(NoteEditorRoute(noteId)) },
            )
        }
    }
}
