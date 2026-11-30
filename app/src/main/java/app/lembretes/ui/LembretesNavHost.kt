package app.lembretes.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.lembretes.AppContainer
import app.lembretes.ui.edit.TaskEditScreen
import app.lembretes.ui.edit.TaskEditViewModel
import app.lembretes.ui.list.TaskListScreen
import app.lembretes.ui.list.TaskListViewModel
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Lista → edição. [requestedRoute] recebe rotas vindas do widget e da notificação
 * (ver Routes.fromIntent) e é zerado depois de navegar.
 */
@Composable
fun LembretesNavHost(container: AppContainer, requestedRoute: MutableStateFlow<String?>) {
    val navController = rememberNavController()
    val route by requestedRoute.collectAsStateWithLifecycle()

    NavHost(navController = navController, startDestination = Routes.LIST) {
        composable(Routes.LIST) {
            val viewModel: TaskListViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { TaskListViewModel(container.repository, container.clock) }
                },
            )
            TaskListScreen(
                viewModel = viewModel,
                // Só navega a partir da lista: um segundo toque durante a transição é ignorado.
                onOpenTask = {
                    if (navController.currentDestination?.route == Routes.LIST) navController.navigate(Routes.edit(it))
                },
                onNewTask = {
                    if (navController.currentDestination?.route == Routes.LIST) {
                        navController.navigate(Routes.edit(Routes.NEW_TASK_ID))
                    }
                },
            )
        }
        composable(
            route = Routes.EDIT,
            arguments = listOf(navArgument(Routes.ARG_TASK_ID) { type = NavType.LongType }),
        ) { entry ->
            val taskId = entry.arguments?.getLong(Routes.ARG_TASK_ID) ?: Routes.NEW_TASK_ID
            val viewModel: TaskEditViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        TaskEditViewModel(container.repository, container.clock, taskId, createSavedStateHandle())
                    }
                },
            )
            // Volta para a lista; se ela já estiver no topo, não faz nada (evita esvaziar a pilha).
            TaskEditScreen(viewModel = viewModel, onClose = { navController.popBackStack(Routes.LIST, inclusive = false) })
        }
    }

    LaunchedEffect(route) {
        val target = route ?: return@LaunchedEffect
        navController.navigate(target) { popUpTo(Routes.LIST) }
        requestedRoute.value = null
    }
}
