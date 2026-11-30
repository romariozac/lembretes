package app.lembretes.util

import app.lembretes.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskRulesTest {
    private fun task(
        id: Long,
        dueAt: Long? = null,
        createdAt: Long = 0,
        done: Boolean = false,
        completedAt: Long? = null,
    ) = Task(id = id, title = "t$id", dueAt = dueAt, createdAt = createdAt, done = done, completedAt = completedAt)

    @Test
    fun `pendentes com lembrete vêm antes, do mais cedo ao mais tarde`() {
        val sorted = sortPending(listOf(task(1, dueAt = 300), task(2), task(3, dueAt = 100)))
        assertEquals(listOf(3L, 1L, 2L), sorted.map { it.id })
    }

    @Test
    fun `empate no lembrete é resolvido pela criação`() {
        val sorted = sortPending(listOf(task(1, dueAt = 100, createdAt = 20), task(2, dueAt = 100, createdAt = 10)))
        assertEquals(listOf(2L, 1L), sorted.map { it.id })
    }

    @Test
    fun `pendentes sem lembrete ficam no fim na ordem de criação`() {
        val sorted = sortPending(listOf(task(1, createdAt = 20), task(2, createdAt = 10), task(3, dueAt = 5)))
        assertEquals(listOf(3L, 2L, 1L), sorted.map { it.id })
    }

    @Test
    fun `concluídas mais recentes vêm primeiro`() {
        val sorted = sortCompleted(
            listOf(
                task(1, done = true, completedAt = 10),
                task(2, done = true, completedAt = 30),
                task(3, done = true, completedAt = 20),
            ),
        )
        assertEquals(listOf(2L, 3L, 1L), sorted.map { it.id })
    }

    @Test
    fun `só agenda tarefa pendente com lembrete no futuro`() {
        assertTrue(shouldSchedule(task(1, dueAt = 1_001), now = 1_000))
        assertFalse(shouldSchedule(task(1, dueAt = 1_000), now = 1_000))
        assertFalse(shouldSchedule(task(1, dueAt = 999), now = 1_000))
        assertFalse(shouldSchedule(task(1), now = 1_000))
        assertFalse(shouldSchedule(task(1, dueAt = 2_000, done = true), now = 1_000))
    }

    @Test
    fun `atrasada é pendente com lembrete no passado`() {
        assertTrue(isOverdue(task(1, dueAt = 999), now = 1_000))
        assertFalse(isOverdue(task(1, dueAt = 1_001), now = 1_000))
        assertFalse(isOverdue(task(1), now = 1_000))
        assertFalse(isOverdue(task(1, dueAt = 999, done = true), now = 1_000))
    }
}
