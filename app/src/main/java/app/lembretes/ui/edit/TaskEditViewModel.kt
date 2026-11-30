package app.lembretes.ui.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.lembretes.data.Task
import app.lembretes.data.TaskRepository
import app.lembretes.ui.Routes
import java.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TaskEditState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val title: String = "",
    val notes: String = "",
    val dueAt: Long? = null,
    /** true quando a tela deve fechar (salvou, excluiu ou a tarefa não existe mais). */
    val finished: Boolean = false,
) {
    val canSave: Boolean get() = !loading && title.isNotBlank()
}

class TaskEditViewModel(
    private val repository: TaskRepository,
    private val clock: Clock,
    private val taskId: Long,
) : ViewModel() {
    private val _state = MutableStateFlow(TaskEditState())
    val state: StateFlow<TaskEditState> = _state.asStateFlow()

    private var original: Task? = null
    private var busy = false

    init {
        viewModelScope.launch {
            if (taskId == Routes.NEW_TASK_ID) {
                _state.value = TaskEditState(loading = false, isNew = true)
            } else {
                val task = repository.get(taskId)
                original = task
                _state.value = if (task == null) {
                    TaskEditState(loading = false, finished = true)
                } else {
                    TaskEditState(
                        loading = false,
                        isNew = false,
                        title = task.title,
                        notes = task.notes,
                        dueAt = task.dueAt,
                    )
                }
            }
        }
    }

    fun now(): Long = clock.millis()

    fun onTitleChange(title: String) = _state.update { it.copy(title = title) }

    fun onNotesChange(notes: String) = _state.update { it.copy(notes = notes) }

    fun onDueAtChange(dueAt: Long?) = _state.update { it.copy(dueAt = dueAt) }

    fun save() {
        val current = _state.value
        if (!current.canSave || busy) return
        busy = true
        viewModelScope.launch {
            val base = original ?: Task(title = current.title)
            repository.save(base.copy(title = current.title, notes = current.notes, dueAt = current.dueAt))
            _state.update { it.copy(finished = true) }
        }
    }

    fun delete() {
        val id = original?.id ?: return
        if (busy) return
        busy = true
        viewModelScope.launch {
            repository.delete(id)
            _state.update { it.copy(finished = true) }
        }
    }
}
