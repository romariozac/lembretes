package app.lembretes.data

import app.lembretes.reminder.ReminderScheduler
import app.lembretes.widget.WidgetUpdater
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** TaskDao em memória. */
class FakeTaskDao : TaskDao {
    val tasks = MutableStateFlow<List<Task>>(emptyList())
    private var nextId = 1L

    override fun observePending(): Flow<List<Task>> = tasks.map { list -> list.filter { !it.done } }

    override fun observeCompleted(): Flow<List<Task>> = tasks.map { list -> list.filter { it.done } }

    override fun observeAll(): Flow<List<Task>> = tasks

    override suspend fun getPending(): List<Task> = tasks.value.filter { !it.done }

    override suspend fun get(id: Long): Task? = tasks.value.firstOrNull { it.id == id }

    override suspend fun insert(task: Task): Long {
        val id = nextId++
        tasks.value = tasks.value + task.copy(id = id)
        return id
    }

    override suspend fun update(task: Task) {
        tasks.value = tasks.value.map { if (it.id == task.id) task else it }
    }

    override suspend fun delete(id: Long) {
        tasks.value = tasks.value.filterNot { it.id == id }
    }
}

/** Registra as chamadas, na ordem, como texto. */
class FakeReminderScheduler : ReminderScheduler {
    val calls = mutableListOf<String>()

    override fun schedule(taskId: Long, dueAt: Long) {
        calls += "schedule $taskId at $dueAt"
    }

    override fun cancel(taskId: Long) {
        calls += "cancel $taskId"
    }

    override fun dismissNotification(taskId: Long) {
        calls += "dismiss $taskId"
    }
}

/** Conta quantas vezes o widget foi atualizado. */
class FakeWidgetUpdater : WidgetUpdater {
    var updates = 0

    override suspend fun update() {
        updates++
    }
}
