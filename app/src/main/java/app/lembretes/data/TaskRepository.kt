package app.lembretes.data

import app.lembretes.reminder.ReminderScheduler
import app.lembretes.util.shouldSchedule
import app.lembretes.util.sortCompleted
import app.lembretes.util.sortPending
import app.lembretes.widget.WidgetUpdater
import java.time.Clock
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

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
    /** Serializa as alterações: leitura, gravação e alarme de uma operação não se misturam com os de outra. */
    private val mutex = Mutex()

    fun observePending(): Flow<List<Task>> = dao.observePending().map { sortPending(it) }

    fun observeCompleted(): Flow<List<Task>> = dao.observeCompleted().map { sortCompleted(it) }

    /** Todas as tarefas numa leitura só (a lista do app separa pendentes e concluídas a partir dela). */
    fun observeAll(): Flow<List<Task>> = dao.observeAll()

    suspend fun getPending(): List<Task> = sortPending(dao.getPending())

    suspend fun get(id: Long): Task? = dao.get(id)

    /**
     * Cria (id == 0) ou atualiza a tarefa e devolve o id dela.
     * Ao atualizar, só título, nota e lembrete vêm de [task]; o resto é lido do banco, para uma tela
     * aberta há tempo não desfazer uma conclusão feita pelo widget ou pela notificação.
     * Se a tarefa foi excluída nesse meio-tempo, nada é gravado.
     */
    suspend fun save(task: Task): Long {
        val title = task.title.trim()
        require(title.isNotEmpty()) { "O título não pode ficar vazio" }
        val notes = task.notes.trim()
        val id = mutate {
            val saved = if (task.id == 0L) {
                val created = task.copy(title = title, notes = notes, createdAt = now())
                created.copy(id = dao.insert(created))
            } else {
                val current = dao.get(task.id) ?: return@mutate task.id
                current.copy(title = title, notes = notes, dueAt = task.dueAt).also { dao.update(it) }
            }
            scheduler.dismissNotification(saved.id)
            syncAlarm(saved)
            saved.id
        }
        return id
    }

    suspend fun complete(id: Long) {
        mutate {
            val task = dao.get(id)
            if (task != null && !task.done) {
                dao.update(task.copy(done = true, completedAt = now()))
            }
            // Mesmo se já estava concluída: fecha alarme ou notificação que tenham sobrado.
            scheduler.cancel(id)
            scheduler.dismissNotification(id)
        }
    }

    suspend fun reopen(id: Long) {
        mutate {
            val task = dao.get(id)
            if (task != null && task.done) {
                val reopened = task.copy(done = false, completedAt = null)
                dao.update(reopened)
                syncAlarm(reopened)
            }
        }
    }

    suspend fun delete(id: Long) {
        mutate {
            dao.delete(id)
            scheduler.cancel(id)
            scheduler.dismissNotification(id)
        }
    }

    /**
     * Agenda de novo os alarmes das pendentes com lembrete no futuro (após reinício, atualização,
     * mudança de hora). Não cancela nada: o alarme aproximado de um lembrete que acabou de vencer
     * ainda pode estar a caminho.
     */
    suspend fun rescheduleAll() {
        mutate {
            val now = now()
            dao.getPending().forEach { task ->
                val dueAt = task.dueAt
                if (dueAt != null && shouldSchedule(task, now)) scheduler.schedule(task.id, dueAt)
            }
        }
    }

    /**
     * Chamado quando o alarme dispara. Se a tarefa ainda merece aviso (pendente, com lembrete vencido),
     * chama [notify] com ela; depois atualiza o widget. Tarefa excluída, concluída, sem lembrete ou
     * com o lembrete mudado para mais tarde não gera aviso.
     * [notify] roda com o mutex travado: ele não pode chamar o repositório (o mutex não é reentrante).
     */
    suspend fun onReminderFired(id: Long, notify: (Task) -> Unit) {
        mutate {
            dao.get(id)?.takeIf { !it.done && it.dueAt != null && it.dueAt <= now() }?.let(notify)
        }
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

    /**
     * Alterações rodam uma por vez e vão até o fim, atualização do widget incluída, mesmo se quem
     * pediu for cancelado (ex.: tela fechada). O widget é atualizado fora do mutex.
     */
    private suspend fun <T> mutate(block: suspend () -> T): T =
        withContext(NonCancellable) {
            val result = mutex.withLock { block() }
            widgetUpdater.update()
            result
        }
}
