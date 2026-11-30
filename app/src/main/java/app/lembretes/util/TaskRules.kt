package app.lembretes.util

import app.lembretes.data.Task

/** Pendentes: com lembrete primeiro (do mais cedo ao mais tarde), sem lembrete no fim; empate pela criação. */
fun sortPending(tasks: List<Task>): List<Task> =
    tasks.sortedWith(compareBy<Task>({ it.dueAt == null }, { it.dueAt }, { it.createdAt }, { it.id }))

/** Concluídas: a concluída mais recentemente primeiro. */
fun sortCompleted(tasks: List<Task>): List<Task> =
    tasks.sortedWith(compareByDescending<Task> { it.completedAt ?: 0L }.thenByDescending { it.id })

/** Só existe alarme para tarefa pendente com lembrete no futuro. */
fun shouldSchedule(task: Task, now: Long): Boolean =
    !task.done && task.dueAt != null && task.dueAt > now

/** Tarefa pendente cujo lembrete já passou. */
fun isOverdue(task: Task, now: Long): Boolean =
    !task.done && task.dueAt != null && task.dueAt < now
