package app.lembretes.reminder

import android.app.AlarmManager
import android.content.Context
import android.os.Build

/** Um alarme por tarefa no AlarmManager; exato quando permitido, aproximado senão. */
class AlarmReminderScheduler(private val context: Context) : ReminderScheduler {
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)

    override fun schedule(taskId: Long, dueAt: Long) {
        val intent = ReminderReceiver.remindIntent(context, taskId)
        if (canScheduleExactAlarms(context)) {
            try {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAt, intent)
                return
            } catch (e: SecurityException) {
                // A permissão foi retirada entre a checagem e o agendamento: usa o alarme aproximado.
            }
        }
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, dueAt, intent)
    }

    override fun cancel(taskId: Long) {
        alarmManager.cancel(ReminderReceiver.remindIntent(context, taskId))
    }

    override fun dismissNotification(taskId: Long) {
        Notifications.dismiss(context, taskId)
    }
}

/** No Android 12+ o usuário pode negar alarmes exatos; antes disso eles sempre são permitidos. */
fun canScheduleExactAlarms(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
