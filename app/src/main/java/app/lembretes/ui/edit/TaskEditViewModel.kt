package app.lembretes.ui.edit

import androidx.lifecycle.SavedStateHandle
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
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val _state = MutableStateFlow(
        TaskEditState(loading = taskId != Routes.NEW_TASK_ID, isNew = taskId == Routes.NEW_TASK_ID),
    )
    val state: StateFlow<TaskEditState> = _state.asStateFlow()

    private var original: Task? = null
    private var busy = false

    init {
        viewModelScope.launch {
            if (taskId == Routes.NEW_TASK_ID) {
                _state.value = TaskEditState(
                    loading = false,
                    isNew = true,
                    title = savedState[KEY_TITLE] ?: "",
                    notes = savedState[KEY_NOTES] ?: "",
                    dueAt = if (savedState.contains(KEY_DUE_AT)) savedState.get<Long?>(KEY_DUE_AT) else null,
                )
            } else {
                val task = repository.get(taskId)
                original = task
                _state.value = if (task == null) {
                    TaskEditState(loading = false, isNew = false, finished = true)
                } else {
                    TaskEditState(
                        loading = false,
                        isNew = false,
                        title = savedState[KEY_TITLE] ?: task.title,
                        notes = savedState[KEY_NOTES] ?: task.notes,
                        dueAt = if (savedState.contains(KEY_DUE_AT)) savedState.get<Long?>(KEY_DUE_AT) else task.dueAt,
                    )
                }
            }
        }
    }

    fun now(): Long = clock.millis()

    fun onTitleChange(title: String) {
        val clean = title.replace('\n', ' ')
        savedState[KEY_TITLE] = clean
        _state.update { it.copy(title = clean) }
    }

    fun onNotesChange(notes: String) {
        savedState[KEY_NOTES] = notes
        _state.update { it.copy(notes = notes) }
    }

    fun onDueAtChange(dueAt: Long?) {
        savedState[KEY_DUE_AT] = dueAt
        _state.update { it.copy(dueAt = dueAt) }
    }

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

    private companion object {
        const val KEY_TITLE = "title"
        const val KEY_NOTES = "notes"
        const val KEY_DUE_AT = "dueAt"
    }
}
