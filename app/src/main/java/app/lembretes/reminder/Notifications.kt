package app.lembretes.reminder

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.lembretes.AppIntents
import app.lembretes.R
import app.lembretes.data.Task

/** Canal "Lembretes" e as notificações de cada tarefa (id da notificação = id da tarefa). */
object Notifications {
    private const val CHANNEL_ID = "lembretes"

    private fun notificationId(taskId: Long): Int = taskId.toInt()

    fun createChannel(context: Context) {
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName(context.getString(R.string.channel_name))
            .build()
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
    }

    fun areEnabled(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun show(context: Context, task: Task) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val open = PendingIntent.getActivity(
            context,
            notificationId(task.id),
            AppIntents.openTask(context, task.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(task.title)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(
                R.drawable.ic_check,
                context.getString(R.string.action_complete),
                ReminderReceiver.completeIntent(context, task.id),
            )
        if (task.notes.isNotBlank()) {
            builder
                .setContentText(task.notes)
                .setStyle(NotificationCompat.BigTextStyle().bigText(task.notes))
        }
        NotificationManagerCompat.from(context).notify(notificationId(task.id), builder.build())
    }

    fun dismiss(context: Context, taskId: Long) {
        NotificationManagerCompat.from(context).cancel(notificationId(taskId))
    }
}
