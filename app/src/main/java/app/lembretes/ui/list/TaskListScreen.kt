package app.lembretes.ui.list

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lembretes.R
import app.lembretes.data.Task
import app.lembretes.reminder.Notifications
import app.lembretes.reminder.canScheduleExactAlarms
import app.lembretes.util.Banner
import app.lembretes.util.bannerFor
import app.lembretes.util.formatDue
import app.lembretes.util.isOverdue
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskListScreen(
    viewModel: TaskListViewModel,
    onOpenTask: (Long) -> Unit,
    onNewTask: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var notificationsEnabled by remember { mutableStateOf(Notifications.areEnabled(context)) }
    var exactAlarmsAllowed by remember { mutableStateOf(canScheduleExactAlarms(context)) }
    // Relê as permissões ao voltar para o app (o usuário pode tê-las mudado nas configurações).
    LifecycleResumeEffect(Unit) {
        notificationsEnabled = Notifications.areEnabled(context)
        exactAlarmsAllowed = canScheduleExactAlarms(context)
        onPauseOrDispose { }
    }
    val banner = bannerFor(state.pending, state.now, notificationsEnabled, exactAlarmsAllowed)
    var showCompleted by rememberSaveable { mutableStateOf(false) }
    val zone = ZoneId.systemDefault()

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) },
        floatingActionButton = {
            FloatingActionButton(onClick = onNewTask) {
                Icon(painterResource(R.drawable.ic_add), contentDescription = stringResource(R.string.new_task))
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 88.dp),
        ) {
            if (banner != null) {
                item(key = "banner") { PermissionBanner(banner) }
            }
            if (!state.loading && state.pending.isEmpty() && state.completed.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.empty_list),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
            items(state.pending, key = { "p${it.id}" }) { task ->
                TaskItem(
                    task = task,
                    now = state.now,
                    zone = zone,
                    onToggle = { viewModel.setDone(task, it) },
                    onClick = { onOpenTask(task.id) },
                )
            }
            if (state.completed.isNotEmpty()) {
                item(key = "completed-header") {
                    TextButton(
                        onClick = { showCompleted = !showCompleted },
                        modifier = Modifier.padding(horizontal = 8.dp),
                    ) {
                        val arrow = if (showCompleted) "▾ " else "▸ "
                        Text(arrow + stringResource(R.string.completed_header, state.completed.size))
                    }
                }
                if (showCompleted) {
                    items(state.completed, key = { "c${it.id}" }) { task ->
                        TaskItem(
                            task = task,
                            now = state.now,
                            zone = zone,
                            onToggle = { viewModel.setDone(task, it) },
                            onClick = { onOpenTask(task.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskItem(
    task: Task,
    now: Long,
    zone: ZoneId,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = task.done,
            onCheckedChange = onToggle,
            modifier = Modifier.semantics { contentDescription = task.title },
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (task.done) TextDecoration.LineThrough else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val firstLine = task.notes.lineSequence().firstOrNull().orEmpty()
            if (firstLine.isNotBlank()) {
                Text(
                    text = firstLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val dueAt = task.dueAt
            if (dueAt != null) {
                Text(
                    text = formatDue(dueAt, now, zone),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isOverdue(task, now)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PermissionBanner(banner: Banner) {
    val context = LocalContext.current
    val (message, action) = when (banner) {
        Banner.NOTIFICATIONS -> R.string.banner_notifications to R.string.banner_notifications_action
        Banner.EXACT_ALARM -> R.string.banner_exact to R.string.banner_exact_action
    }
    Card(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(message),
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { openSettings(context, banner) }) {
                Text(stringResource(action))
            }
        }
    }
}

/** Abre a tela de configuração do aviso; se ela não existir no aparelho, abre os detalhes do app. */
private fun openSettings(context: Context, banner: Banner) {
    try {
        context.startActivity(settingsIntent(context, banner))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()),
        )
    }
}

/** O aviso de alarme exato só aparece no Android 12+, onde essa tela de configuração existe. */
@SuppressLint("InlinedApi")
private fun settingsIntent(context: Context, banner: Banner): Intent = when (banner) {
    Banner.NOTIFICATIONS ->
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    Banner.EXACT_ALARM ->
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:${context.packageName}".toUri())
}
