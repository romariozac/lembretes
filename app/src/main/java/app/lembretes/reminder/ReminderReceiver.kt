package app.lembretes.reminder

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.lembretes.LembretesApp

/** Recebe o alarme do lembrete e o botão "Concluir" da notificação. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return
        val container = (context.applicationContext as LembretesApp).container
        launchAsync(container.appScope) {
            when (intent.action) {
                ACTION_REMIND -> container.repository.onReminderFired(taskId)?.let { Notifications.show(context, it) }
                ACTION_COMPLETE -> container.repository.complete(taskId)
            }
        }
    }

    companion object {
        private const val ACTION_REMIND = "app.lembretes.action.REMIND"
        private const val ACTION_COMPLETE = "app.lembretes.action.COMPLETE"
        private const val EXTRA_TASK_ID = "app.lembretes.extra.TASK_ID"

        fun remindIntent(context: Context, taskId: Long): PendingIntent = broadcast(context, taskId, ACTION_REMIND)

        fun completeIntent(context: Context, taskId: Long): PendingIntent = broadcast(context, taskId, ACTION_COMPLETE)

        private fun broadcast(context: Context, taskId: Long, action: String): PendingIntent {
            val intent = Intent(context, ReminderReceiver::class.java)
                .setAction(action)
                .putExtra(EXTRA_TASK_ID, taskId)
            return PendingIntent.getBroadcast(
                context,
                taskId.toInt(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
