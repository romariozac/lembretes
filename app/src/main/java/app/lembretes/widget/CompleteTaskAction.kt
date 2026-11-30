package app.lembretes.widget

import android.content.Context
import android.util.Log
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import app.lembretes.LembretesApp
import kotlinx.coroutines.CancellationException

/** Caixinha do widget: conclui a tarefa sem abrir o app. */
class CompleteTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val taskId = parameters[TaskIdKey] ?: return
        try {
            (context.applicationContext as LembretesApp).container.repository.complete(taskId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Redesenha o widget para a caixinha voltar a ficar desmarcada.
            Log.e("Lembretes", "Falha ao concluir pelo widget", e)
            TasksWidget().update(context, glanceId)
        }
    }

    companion object {
        val TaskIdKey = ActionParameters.Key<Long>("taskId")
    }
}
