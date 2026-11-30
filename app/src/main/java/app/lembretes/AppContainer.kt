package app.lembretes

import android.content.Context
import android.util.Log
import app.lembretes.data.AppDatabase
import app.lembretes.data.TaskRepository
import app.lembretes.reminder.AlarmReminderScheduler
import app.lembretes.widget.GlanceWidgetUpdater
import java.time.Clock
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Dependências compartilhadas do app (injeção de dependências manual). */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** Só os milissegundos importam; o fuso é lido na hora de mostrar, com ZoneId.systemDefault(). */
    val clock: Clock = Clock.systemUTC()

    /** Escopo para trabalho que não pertence a uma tela (receivers, widget). Erros vão para o log em vez de derrubar o app. */
    val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default +
            CoroutineExceptionHandler { _, e -> Log.e("Lembretes", "Falha em trabalho em segundo plano", e) },
    )

    val repository = TaskRepository(
        dao = AppDatabase.build(appContext).taskDao(),
        scheduler = AlarmReminderScheduler(appContext),
        widgetUpdater = GlanceWidgetUpdater(appContext),
        clock = clock,
    )
}
