package app.lembretes.widget

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.Text
import app.lembretes.LembretesApp

/** Widget "Tarefas". Primeira versão: só os títulos das pendentes (a Task 7 completa o visual). */
class TasksWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = (context.applicationContext as LembretesApp).container.repository
        val initial = repository.getPending()
        provideContent {
            val pendingFlow = remember { repository.observePending() }
            val tasks by pendingFlow.collectAsState(initial)
            GlanceTheme {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(GlanceTheme.colors.widgetBackground)
                        .padding(12.dp),
                ) {
                    tasks.take(10).forEach { Text(it.title) }
                }
            }
        }
    }
}
