package com.example.petu.feature.todo.ui.todo

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.miniapp.*
import com.example.petu.feature.todo.domain.service.TodoBackupContributor
import com.example.petu.feature.todo.reminder.TodoNotifications
import com.example.petu.feature.todo.reminder.TodoReminderSyncWorker
import com.example.petu.feature.todo.ui.editor.TodoEditorScreen
import com.example.petu.feature.todo.ui.editor.TodoEditorViewModel
import com.example.petu.feature.todo.ui.home.TodoHomeScreen
import com.example.petu.feature.todo.ui.list.TodoListScreen
import com.example.petu.feature.todo.ui.list.TodoListViewModel
import com.example.petu.feature.todo.ui.navigation.*
import java.util.concurrent.TimeUnit
import javax.inject.Inject

class TodoMiniApp @Inject constructor(private val todoBackupContributor: TodoBackupContributor) : MiniApp {
    override val manifest = MiniAppManifest(
        id = "todo", displayName = "Todo", icon = Icons.Filled.CheckCircle,
        accentColor = AppTints.Todo.accent, entryRoute = TodoHomeRoute, order = 1, visibleInShell = false,
    )
    override val dashboardCard: (@Composable (onOpenApp: () -> Unit) -> Unit) = { TodoDashboardCard(onOpenApp = it) }
    override val settingsEntries: List<SettingsEntry> = emptyList()
    override val backupContributor: BackupContributor = todoBackupContributor
    override val workers = listOf(WorkerRegistration("todo.reminder-sync",
        { PeriodicWorkRequestBuilder<TodoReminderSyncWorker>(30, TimeUnit.MINUTES).build() }, ExistingPeriodicWorkPolicy.KEEP))
    override val notificationChannels = listOf(ChannelSpec(TodoNotifications.CHANNEL_ID, TodoNotifications.CHANNEL_NAME,
        TodoNotifications.CHANNEL_IMPORTANCE))

    override fun NavGraphBuilder.registerNavGraph(navController: NavHostController) {
        composable<TodoHomeRoute> {
            TodoHomeScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToList = { navController.navigate(TodoListRoute(it)) },
                onNavigateToTask = { navController.navigate(TodoEditorRoute(it)) },
                onNavigateToNewTask = { navController.navigate(TodoEditorRoute()) },
            )
        }
        composable<TodoListRoute> { entry ->
            val route = entry.toRoute<TodoListRoute>()
            val vm: TodoListViewModel = hiltViewModel()
            LaunchedEffect(route.listId) { vm.load(route.listId) }
            TodoListScreen(onNavigateBack = { navController.popBackStack() },
                onNavigateToTask = { navController.navigate(TodoEditorRoute(it)) },
                onNavigateToNewTask = { navController.navigate(TodoEditorRoute()) }, viewModel = vm)
        }
        composable<TodoEditorRoute>(
            deepLinks = listOf(navDeepLink<TodoEditorRoute>(basePath = "petu://todo/task")),
        ) { entry ->
            val route = entry.toRoute<TodoEditorRoute>()
            val vm: TodoEditorViewModel = hiltViewModel()
            LaunchedEffect(route.taskId) { vm.load(route.taskId) }
            TodoEditorScreen(onNavigateBack = { navController.popBackStack() }, viewModel = vm)
        }
    }
}
