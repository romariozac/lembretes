package app.lembretes.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.CheckBox
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.lembretes.AppIntents
import app.lembretes.LembretesApp
import app.lembretes.R
import app.lembretes.data.Task
import app.lembretes.util.formatDue
import app.lembretes.util.isOverdue
import java.time.ZoneId
import kotlinx.coroutines.delay

/**
 * Widget "Tarefas": cabeçalho com "+", lista rolável das pendentes com caixinha para concluir.
 * A lista vem de um Flow do Room e o horário é relido a cada minuto, então o widget se atualiza mesmo com a sessão do Glance aberta.
 */
class TasksWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = (context.applicationContext as LembretesApp).container.repository
        val initial = repository.getPending()
        provideContent {
            val pendingFlow = remember { repository.observePending() }
            val tasks by pendingFlow.collectAsState(initial)
            // Relógio que vira a cada minuto cheio: com a sessão do Glance aberta, o lembrete que vence
            // fica vermelho na hora (os lembretes são sempre em minutos cheios).
            val now by produceState(System.currentTimeMillis()) {
                while (true) {
                    delay(60_000 - System.currentTimeMillis() % 60_000 + 50)
                    value = System.currentTimeMillis()
                }
            }
            GlanceTheme {
                TasksWidgetContent(tasks = tasks, now = now, zone = ZoneId.systemDefault())
            }
        }
    }
}

@Composable
private fun TasksWidgetContent(tasks: List<Task>, now: Long, zone: ZoneId) {
    val context = LocalContext.current
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(16.dp)
            .padding(12.dp),
    ) {
        Header(pendingCount = tasks.size)
        Spacer(modifier = GlanceModifier.height(8.dp))
        if (tasks.isEmpty()) {
            Text(
                text = context.getString(R.string.widget_empty),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp),
            )
        } else {
            LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
                items(tasks, itemId = { it.id }) { task ->
                    TaskRow(task = task, now = now, zone = zone)
                }
            }
        }
    }
}

@Composable
private fun Header(pendingCount: Int) {
    val context = LocalContext.current
    val title = if (pendingCount == 0) {
        context.getString(R.string.widget_title)
    } else {
        context.resources.getQuantityString(R.plurals.widget_header, pendingCount, pendingCount)
    }
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(
                color = GlanceTheme.colors.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            ),
        )
        Image(
            provider = ImageProvider(R.drawable.ic_add),
            contentDescription = context.getString(R.string.new_task),
            colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
            modifier = GlanceModifier
                .size(32.dp)
                .clickable(actionStartActivity(AppIntents.newTask(context))),
        )
    }
}

@Composable
private fun TaskRow(task: Task, now: Long, zone: ZoneId) {
    val context = LocalContext.current
    Row(
        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckBox(
            checked = false,
            modifier = GlanceModifier.semantics {
                contentDescription = context.getString(R.string.widget_complete, task.title)
            },
            onCheckedChange = actionRunCallback<CompleteTaskAction>(
                actionParametersOf(CompleteTaskAction.TaskIdKey to task.id),
            ),
        )
        Column(
            modifier = GlanceModifier
                .defaultWeight()
                .clickable(actionStartActivity(AppIntents.openTask(context, task.id))),
        ) {
            Text(
                text = task.title,
                maxLines = 1,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp),
            )
            val dueAt = task.dueAt
            if (dueAt != null) {
                Text(
                    text = formatDue(dueAt, now, zone),
                    maxLines = 1,
                    style = TextStyle(
                        color = if (isOverdue(task, now)) GlanceTheme.colors.error else GlanceTheme.colors.onSurfaceVariant,
                        fontSize = 12.sp,
                    ),
                )
            }
        }
    }
}
