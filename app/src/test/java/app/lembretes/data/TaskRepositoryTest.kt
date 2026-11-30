package app.lembretes.data

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskRepositoryTest {
    private val now = 1_000_000L
    private val dao = FakeTaskDao()
    private val scheduler = FakeReminderScheduler()
    private val widget = FakeWidgetUpdater()
    private val repository = TaskRepository(
        dao = dao,
        scheduler = scheduler,
        widgetUpdater = widget,
        clock = Clock.fixed(Instant.ofEpochMilli(now), ZoneOffset.UTC),
    )

    @Test
    fun `criar tarefa com lembrete no futuro agenda o alarme`() = runTest {
        val id = repository.save(Task(title = "  Comprar pão  ", notes = " na padaria ", dueAt = now + 60_000))

        val saved = dao.get(id)!!
        assertEquals("Comprar pão", saved.title)
        assertEquals("na padaria", saved.notes)
        assertEquals(now, saved.createdAt)
        assertEquals(listOf("dismiss $id", "schedule $id at ${now + 60_000}"), scheduler.calls)
        assertEquals(1, widget.updates)
    }

    @Test
    fun `criar tarefa com lembrete no passado não agenda`() = runTest {
        val id = repository.save(Task(title = "Antiga", dueAt = now - 1))
        assertEquals(listOf("dismiss $id", "cancel $id"), scheduler.calls)
    }

    @Test
    fun `criar tarefa sem lembrete não agenda`() = runTest {
        val id = repository.save(Task(title = "Sem hora"))
        assertEquals(listOf("dismiss $id", "cancel $id"), scheduler.calls)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `título em branco é recusado`() = runTest {
        repository.save(Task(title = "   "))
    }

    @Test
    fun `editar o horário reagenda o alarme`() = runTest {
        val id = repository.save(Task(title = "Reunião", dueAt = now + 60_000))
        scheduler.calls.clear()

        repository.save(dao.get(id)!!.copy(dueAt = now + 120_000))

        assertEquals(listOf("dismiss $id", "schedule $id at ${now + 120_000}"), scheduler.calls)
        assertEquals(1, dao.tasks.value.size)
    }

    @Test
    fun `remover o lembrete cancela o alarme`() = runTest {
        val id = repository.save(Task(title = "Reunião", dueAt = now + 60_000))
        scheduler.calls.clear()

        repository.save(dao.get(id)!!.copy(dueAt = null))

        assertEquals(listOf("dismiss $id", "cancel $id"), scheduler.calls)
    }

    @Test
    fun `concluir marca a data e cancela alarme e notificação`() = runTest {
        val id = repository.save(Task(title = "Pagar conta", dueAt = now + 60_000))
        scheduler.calls.clear()
        widget.updates = 0

        repository.complete(id)

        val task = dao.get(id)!!
        assertTrue(task.done)
        assertEquals(now, task.completedAt)
        assertEquals(listOf("cancel $id", "dismiss $id"), scheduler.calls)
        assertEquals(1, widget.updates)
    }

    @Test
    fun `concluir de novo ou tarefa inexistente só fecha alarme e notificação`() = runTest {
        val id = repository.save(Task(title = "Feita"))
        repository.complete(id)
        val completedAt = dao.get(id)!!.completedAt
        scheduler.calls.clear()
        widget.updates = 0

        repository.complete(id)
        repository.complete(999)

        assertEquals(listOf("cancel $id", "dismiss $id", "cancel 999", "dismiss 999"), scheduler.calls)
        assertEquals(2, widget.updates)
        assertEquals(completedAt, dao.get(id)!!.completedAt)
    }

    @Test
    fun `reabrir com lembrete no futuro agenda de novo`() = runTest {
        val id = repository.save(Task(title = "Ligar", dueAt = now + 60_000))
        repository.complete(id)
        scheduler.calls.clear()

        repository.reopen(id)

        val task = dao.get(id)!!
        assertFalse(task.done)
        assertNull(task.completedAt)
        assertEquals(listOf("schedule $id at ${now + 60_000}"), scheduler.calls)
    }

    @Test
    fun `reabrir com lembrete no passado volta como atrasada sem alarme`() = runTest {
        val id = repository.save(Task(title = "Ligar", dueAt = now - 60_000))
        repository.complete(id)
        scheduler.calls.clear()

        repository.reopen(id)

        assertFalse(dao.get(id)!!.done)
        assertEquals(listOf("cancel $id"), scheduler.calls)
    }

    @Test
    fun `editar tarefa concluída mantém concluída e sem alarme`() = runTest {
        val id = repository.save(Task(title = "Velha", dueAt = now + 60_000))
        repository.complete(id)
        scheduler.calls.clear()

        repository.save(dao.get(id)!!.copy(title = "Velha editada"))

        assertTrue(dao.get(id)!!.done)
        assertEquals(listOf("dismiss $id", "cancel $id"), scheduler.calls)
    }

    @Test
    fun `excluir remove e cancela alarme e notificação`() = runTest {
        val id = repository.save(Task(title = "Lixo", dueAt = now + 60_000))
        scheduler.calls.clear()
        widget.updates = 0

        repository.delete(id)

        assertNull(dao.get(id))
        assertEquals(listOf("cancel $id", "dismiss $id"), scheduler.calls)
        assertEquals(1, widget.updates)
    }

    @Test
    fun `reagendar tudo só agenda pendentes com lembrete no futuro e não cancela nada`() = runTest {
        val future = repository.save(Task(title = "Futura", dueAt = now + 60_000))
        val past = repository.save(Task(title = "Passada", dueAt = now - 60_000))
        val noReminder = repository.save(Task(title = "Sem hora"))
        val done = repository.save(Task(title = "Feita", dueAt = now + 60_000))
        repository.complete(done)
        scheduler.calls.clear()
        widget.updates = 0

        repository.rescheduleAll()

        assertEquals(listOf("schedule $future at ${now + 60_000}"), scheduler.calls)
        assertEquals(1, widget.updates)
    }

    @Test
    fun `alarme de tarefa pendente devolve a tarefa para notificar`() = runTest {
        val id = repository.save(Task(title = "Remédio", dueAt = now))
        widget.updates = 0

        val notified = mutableListOf<Task>()
        repository.onReminderFired(id) { notified += it }

        assertEquals(listOf("Remédio"), notified.map { it.title })
        assertEquals(1, widget.updates)
    }

    @Test
    fun `alarme de tarefa concluída ou excluída é ignorado`() = runTest {
        val id = repository.save(Task(title = "Remédio", dueAt = now + 60_000))
        repository.complete(id)

        val notified = mutableListOf<Task>()
        repository.onReminderFired(id) { notified += it }
        repository.onReminderFired(999) { notified += it }

        assertTrue(notified.isEmpty())
    }

    @Test
    fun `alarme de lembrete mudado para mais tarde é ignorado`() = runTest {
        val id = repository.save(Task(title = "Remédio", dueAt = now + 60_000))

        val notified = mutableListOf<Task>()
        repository.onReminderFired(id) { notified += it }

        assertTrue(notified.isEmpty())
    }

    @Test
    fun `aviso sai antes da atualização do widget`() = runTest {
        val events = mutableListOf<String>()
        val recordingWidget = object : app.lembretes.widget.WidgetUpdater {
            override suspend fun update() {
                events += "widget"
            }
        }
        val repo = TaskRepository(
            dao = dao,
            scheduler = scheduler,
            widgetUpdater = recordingWidget,
            clock = Clock.fixed(Instant.ofEpochMilli(now), ZoneOffset.UTC),
        )
        val id = repo.save(Task(title = "Remédio", dueAt = now))
        events.clear()

        repo.onReminderFired(id) { events += "notify" }

        assertEquals(listOf("notify", "widget"), events)
    }

    @Test
    fun `salvar cópia antiga de tarefa concluída não a reabre`() = runTest {
        val id = repository.save(Task(title = "Reunião", dueAt = now + 60_000))
        val stale = dao.get(id)!!
        repository.complete(id)
        scheduler.calls.clear()

        repository.save(stale.copy(title = "Reunião editada"))

        val task = dao.get(id)!!
        assertTrue(task.done)
        assertEquals(now, task.completedAt)
        assertEquals("Reunião editada", task.title)
        assertEquals(listOf("dismiss $id", "cancel $id"), scheduler.calls)
    }

    @Test
    fun `salvar tarefa já excluída não recria nem agenda`() = runTest {
        val id = repository.save(Task(title = "Lixo", dueAt = now + 60_000))
        val stale = dao.get(id)!!
        repository.delete(id)
        scheduler.calls.clear()
        widget.updates = 0

        assertEquals(id, repository.save(stale.copy(title = "Editada")))

        assertNull(dao.get(id))
        assertEquals(emptyList<String>(), scheduler.calls)
        assertEquals(1, widget.updates)
    }

    @Test
    fun `listas de pendentes vêm ordenadas`() = runTest {
        val late = repository.save(Task(title = "Tarde", dueAt = now + 120_000))
        val early = repository.save(Task(title = "Cedo", dueAt = now + 60_000))
        val noReminder = repository.save(Task(title = "Sem hora"))

        assertEquals(listOf(early, late, noReminder), repository.observePending().first().map { it.id })
        assertEquals(listOf(early, late, noReminder), repository.getPending().map { it.id })
    }

    @Test
    fun `lista de concluídas vem da mais recente para a mais antiga`() = runTest {
        val first = repository.save(Task(title = "Primeira"))
        val second = repository.save(Task(title = "Segunda"))
        repository.complete(first)
        dao.update(dao.get(first)!!.copy(completedAt = now - 10))
        repository.complete(second)

        assertEquals(listOf(second, first), repository.observeCompleted().first().map { it.id })
    }

    @Test
    fun `observar tudo traz pendentes e concluídas numa lista só`() = runTest {
        val pending = repository.save(Task(title = "Pendente"))
        val done = repository.save(Task(title = "Feita"))
        repository.complete(done)

        val all = repository.observeAll().first()

        assertEquals(setOf(pending, done), all.map { it.id }.toSet())
        assertEquals(listOf(done), all.filter { it.done }.map { it.id })
    }
}
