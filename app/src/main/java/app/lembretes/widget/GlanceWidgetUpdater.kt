package app.lembretes.widget

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CancellationException

class GlanceWidgetUpdater(private val context: Context) : WidgetUpdater {
    override suspend fun update() {
        try {
            TasksWidget().updateAll(context)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // O widget é um extra: uma falha ao redesenhá-lo não pode derrubar a alteração já gravada.
            Log.w("Lembretes", "Falha ao atualizar o widget", e)
        }
    }
}
