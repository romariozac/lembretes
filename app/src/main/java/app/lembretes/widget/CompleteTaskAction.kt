package app.lembretes.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import app.lembretes.LembretesApp

/** Caixinha do widget: conclui a tarefa sem abrir o app. */
class CompleteTaskAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val taskId = parameters[TaskIdKey] ?: return
        (context.applicationContext as LembretesApp).container.repository.complete(taskId)
    }

    companion object {
        val TaskIdKey = ActionParameters.Key<Long>("taskId")
    }
}
