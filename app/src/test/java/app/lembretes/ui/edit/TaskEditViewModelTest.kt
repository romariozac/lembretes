package app.lembretes.ui.edit

import androidx.lifecycle.SavedStateHandle
import app.lembretes.data.FakeReminderScheduler
import app.lembretes.data.FakeTaskDao
import app.lembretes.data.FakeWidgetUpdater
import app.lembretes.data.Task
import app.lembretes.data.TaskRepository
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TaskEditViewModelTest {
    private val now = 1_000_000L
    private val clock = Clock.fixed(Instant.ofEpochMilli(now), ZoneOffset.UTC)
    private val dao = FakeTaskDao()
    private val repository = TaskRepository(dao, FakeReminderScheduler(), FakeWidgetUpdater(), clock)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(taskId: Long, savedState: SavedStateHandle = SavedStateHandle()) =
        TaskEditViewModel(repository, clock, taskId, savedState)

    private suspend fun existingTask(): Long =
        repository.save(Task(title = "Do banco", notes = "notas", dueAt = now + 60_000))

    @Test
    fun `tarefa inexistente fecha a tela`() = runTest {
        val vm = viewModel(99L)
        assertTrue(vm.state.value.finished)
        assertFalse(vm.state.value.loading)
    }

    @Test
    fun `editar carrega os dados da tarefa`() = runTest {
        val vm = viewModel(existingTask())
        val state = vm.state.value
        assertFalse(state.isNew)
        assertFalse(state.loading)
        assertEquals("Do banco", state.title)
        assertEquals("notas", state.notes)
        assertEquals(now + 60_000, state.dueAt)
    }

    @Test
    fun `texto digitado sobrevive à recriação`() = runTest {
        val id = existingTask()
        val saved = SavedStateHandle()
        viewModel(id, saved).onTitleChange("Digitado")
        assertEquals("Digitado", viewModel(id, saved).state.value.title)
    }

    @Test
    fun `lembrete removido sobrevive à recriação`() = runTest {
        val id = existingTask()
        val saved = SavedStateHandle()
        viewModel(id, saved).onDueAtChange(null)
        assertNull(viewModel(id, saved).state.value.dueAt)
    }

    @Test
    fun `título em branco não salva`() = runTest {
        val vm = viewModel(0L)
        vm.onTitleChange("   ")
        vm.save()
        assertTrue(dao.tasks.value.isEmpty())
        assertFalse(vm.state.value.finished)
    }

    @Test
    fun `salvar duas vezes cria uma tarefa só`() = runTest {
        val vm = viewModel(0L)
        vm.onTitleChange("Nova")
        vm.save()
        vm.save()
        assertEquals(1, dao.tasks.value.size)
    }

    @Test
    fun `quebra de linha no título vira espaço`() = runTest {
        val vm = viewModel(0L)
        vm.onTitleChange("a\nb")
        assertEquals("a b", vm.state.value.title)
    }
}
