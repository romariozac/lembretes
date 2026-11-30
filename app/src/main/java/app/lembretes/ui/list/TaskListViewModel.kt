package app.lembretes.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lembretes.data.Task
import app.lembretes.data.TaskRepository
import java.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TaskListState(
    val loading: Boolean = true,
    val pending: List<Task> = emptyList(),
    val completed: List<Task> = emptyList(),
    val now: Long = 0L,
)

class TaskListViewModel(
    private val repository: TaskRepository,
    private val clock: Clock,
) : ViewModel() {
    /** "Agora" recalculado a cada minuto, para a tarefa ficar vermelha sem sair da tela. */
    private val ticker = flow {
        while (true) {
            emit(clock.millis())
            delay(60_000)
        }
    }

    val state: StateFlow<TaskListState> =
        combine(repository.observePending(), repository.observeCompleted(), ticker) { pending, completed, now ->
            TaskListState(loading = false, pending = pending, completed = completed, now = now)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TaskListState(now = clock.millis()))

    fun setDone(task: Task, done: Boolean) {
        viewModelScope.launch {
            if (done) repository.complete(task.id) else repository.reopen(task.id)
        }
    }
}
