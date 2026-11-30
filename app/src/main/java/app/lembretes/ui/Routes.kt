package app.lembretes.ui

import app.lembretes.AppIntents

/** Rotas do Navigation Compose. */
object Routes {
    const val LIST = "list"
    const val ARG_TASK_ID = "taskId"
    const val EDIT = "edit/{$ARG_TASK_ID}"

    /** Id usado na rota de edição para "nova tarefa". */
    const val NEW_TASK_ID = 0L

    fun edit(taskId: Long): String = "edit/$taskId"

    /** Rota a abrir a partir de uma intent do widget ou da notificação; null = só abrir o app. */
    fun fromIntent(action: String?, taskId: Long): String? = when (action) {
        AppIntents.ACTION_NEW_TASK -> edit(NEW_TASK_ID)
        AppIntents.ACTION_OPEN_TASK -> if (taskId > 0L) edit(taskId) else null
        else -> null
    }
}
