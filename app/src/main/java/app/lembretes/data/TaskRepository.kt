package app.lembretes.data

import app.lembretes.reminder.ReminderScheduler
import app.lembretes.util.shouldSchedule
import app.lembretes.util.sortCompleted
import app.lembretes.util.sortPending
import app.lembretes.widget.WidgetUpdater
import java.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Ponto único de alteração de tarefas (app, widget e notificação passam por aqui).
 * Cada operação grava no banco, acerta alarme e notificação e atualiza o widget.
 */
class TaskRepository(
    private val dao: TaskDao,
    private val scheduler: ReminderScheduler,
    private val widgetUpdater: WidgetUpdater,
    private val clock: Clock,
) {
    fun observePending(): Flow<List<Task>> = dao.observePending().map { sortPending(it) }

    fun observeCompleted(): Flow<List<Task>> = dao.observeCompleted().map { sortCompleted(it) }

    suspend fun getPending(): List<Task> = sortPending(dao.getPending())

    suspend fun get(id: Long): Task? = dao.get(id)

    /** Cria (id == 0) ou atualiza a tarefa e devolve o id dela. */
    suspend fun save(task: Task): Long {
        val clean = task.copy(title = task.title.trim(), notes = task.notes.trim())
        require(clean.title.isNotEmpty()) { "O título não pode ficar vazio" }
        val saved = if (clean.id == 0L) {
            val created = clean.copy(createdAt = now())
            created.copy(id = dao.insert(created))
        } else {
            dao.update(clean)
            clean
        }
        scheduler.dismissNotification(saved.id)
        syncAlarm(saved)
        widgetUpdater.update()
        return saved.id
    }

    suspend fun complete(id: Long) {
        val task = dao.get(id)
        if (task != null && !task.done) {
            dao.update(task.copy(done = true, completedAt = now()))
            scheduler.cancel(id)
            scheduler.dismissNotification(id)
        }
        widgetUpdater.update()
    }

    suspend fun reopen(id: Long) {
        val task = dao.get(id)
        if (task != null && task.done) {
            val reopened = task.copy(done = false, completedAt = null)
            dao.update(reopened)
            syncAlarm(reopened)
        }
        widgetUpdater.update()
    }

    suspend fun delete(id: Long) {
        dao.delete(id)
        scheduler.cancel(id)
        scheduler.dismissNotification(id)
        widgetUpdater.update()
    }

    /** Reagenda os alarmes de todas as pendentes (após reinício, atualização, mudança de hora). */
    suspend fun rescheduleAll() {
        dao.getPending().forEach { syncAlarm(it) }
        widgetUpdater.update()
    }

    /** Chamado quando o alarme dispara. Devolve a tarefa a notificar, ou null se não há mais o que avisar. */
    suspend fun onReminderFired(id: Long): Task? {
        val task = dao.get(id)?.takeIf { !it.done }
        widgetUpdater.update()
        return task
    }

    private fun syncAlarm(task: Task) {
        val dueAt = task.dueAt
        if (dueAt != null && shouldSchedule(task, now())) {
            scheduler.schedule(task.id, dueAt)
        } else {
            scheduler.cancel(task.id)
        }
    }

    private fun now(): Long = clock.millis()
}
