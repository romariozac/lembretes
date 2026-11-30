package app.lembretes.reminder

/** Alarmes e notificações de lembrete de cada tarefa. */
interface ReminderScheduler {
    /** Agenda (ou reagenda) o alarme da tarefa para [dueAt]. */
    fun schedule(taskId: Long, dueAt: Long)

    /** Cancela o alarme da tarefa, se houver. */
    fun cancel(taskId: Long)

    /** Fecha a notificação da tarefa, se estiver aparecendo. */
    fun dismissNotification(taskId: Long)
}
