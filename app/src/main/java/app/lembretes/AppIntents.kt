package app.lembretes

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import app.lembretes.ui.MainActivity

/** Intents usadas pelo widget e pela notificação para abrir o app. */
object AppIntents {
    const val ACTION_NEW_TASK = "app.lembretes.action.NEW_TASK"
    const val ACTION_OPEN_TASK = "app.lembretes.action.OPEN_TASK"
    const val EXTRA_TASK_ID = "app.lembretes.extra.TASK_ID"

    fun newTask(context: Context): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION_NEW_TASK)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    fun openTask(context: Context, taskId: Long): Intent =
        Intent(context, MainActivity::class.java)
            .setAction(ACTION_OPEN_TASK)
            // O endereço único impede o Android de confundir as intents de tarefas diferentes.
            .setData("lembretes://task/$taskId".toUri())
            .putExtra(EXTRA_TASK_ID, taskId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
}
