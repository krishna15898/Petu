package com.example.petu.feature.todo.ui.todo

import android.Manifest
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.ChannelSpec
import com.example.petu.core.miniapp.MiniApp
import com.example.petu.core.miniapp.MiniAppManifest
import com.example.petu.core.miniapp.PermissionSpec
import com.example.petu.core.miniapp.SettingsEntry
import com.example.petu.core.miniapp.SpecialAccess
import com.example.petu.core.miniapp.WorkerRegistration
import com.example.petu.feature.todo.domain.service.TodoBackupContributor
import com.example.petu.feature.todo.reminder.TodoNotifications
import com.example.petu.feature.todo.reminder.TodoReminderSyncWorker
import com.example.petu.feature.todo.ui.editor.TodoEditorScreen
import com.example.petu.feature.todo.ui.editor.TodoEditorViewModel
import com.example.petu.feature.todo.ui.home.TodoHomeScreen
import com.example.petu.feature.todo.ui.list.TodoListScreen
import com.example.petu.feature.todo.ui.list.TodoListViewModel
import com.example.petu.feature.todo.ui.navigation.TodoEditorRoute
import com.example.petu.feature.todo.ui.navigation.TodoHomeRoute
import com.example.petu.feature.todo.ui.navigation.TodoListRoute
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.navigation.compose.hiltViewModel
import java.util.concurrent.TimeUnit
import javax.inject.Inject

class TodoMiniApp @Inject constructor(
    private val todoBackupContributor: TodoBackupContributor,
) : MiniApp {

    override val manifest = MiniAppManifest(
        id = "todo",
        displayName = "Todo",
        icon = Icons.Filled.CheckCircle,
        accentColor = AppTints.Todo.accent,
        entryRoute = TodoHomeRoute,
        order = 1,
    )

    override val dashboardCard: (@Composable (onOpenApp: () -> Unit) -> Unit) = { onOpenApp ->
        TodoDashboardCard(onOpenApp = onOpenApp)
    }

    override val settingsEntries: List<SettingsEntry> = emptyList()

    override val backupContributor: BackupContributor = todoBackupContributor

    override val workers: List<WorkerRegistration> = listOf(
        WorkerRegistration(
            uniqueName = "todo.reminder-sync",
            request = { PeriodicWorkRequestBuilder<TodoReminderSyncWorker>(30, TimeUnit.MINUTES).build() },
            policy = ExistingPeriodicWorkPolicy.KEEP,
        )
    )

    override val requiredPermissions: List<PermissionSpec> = listOf(
        PermissionSpec(
            permission = Manifest.permission.POST_NOTIFICATIONS,
            rationale = "So task reminders can actually show up as notifications.",
        ),
        PermissionSpec(
            permission = null,
            specialAccess = SpecialAccess.SCHEDULE_EXACT_ALARM,
            rationale = "So reminders fire at the exact time you set, not up to 15 minutes late.",
        ),
    )

    override val notificationChannels: List<ChannelSpec> = listOf(
        ChannelSpec(
            id = TodoNotifications.CHANNEL_ID,
            name = TodoNotifications.CHANNEL_NAME,
            importance = TodoNotifications.CHANNEL_IMPORTANCE,
        )
    )

    override fun NavGraphBuilder.registerNavGraph(navController: NavHostController) {
        composable<TodoHomeRoute> {
            TodoHomeScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToList = { listId -> navController.navigate(TodoListRoute(listId)) },
                onNavigateToTask = { taskId -> navController.navigate(TodoEditorRoute(taskId)) },
                onNavigateToNewTask = { navController.navigate(TodoEditorRoute()) },
            )
        }

        composable<TodoListRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<TodoListRoute>()
            val viewModel: TodoListViewModel = hiltViewModel()
            LaunchedEffect(route.listId) { viewModel.load(route.listId) }
            TodoListScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToTask = { taskId -> navController.navigate(TodoEditorRoute(taskId)) },
                onNavigateToNewTask = { navController.navigate(TodoEditorRoute()) },
                viewModel = viewModel,
            )
        }

        composable<TodoEditorRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<TodoEditorRoute>()
            val viewModel: TodoEditorViewModel = hiltViewModel()
            LaunchedEffect(route.taskId) { viewModel.load(route.taskId) }
            TodoEditorScreen(
                onNavigateBack = { navController.popBackStack() },
                viewModel = viewModel,
            )
        }
    }
}
