package app.lembretes.ui.edit

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.lembretes.R
import app.lembretes.util.combineDateAndTime
import app.lembretes.util.formatDue
import app.lembretes.util.hourAndMinute
import app.lembretes.util.suggestedDueAt
import app.lembretes.util.toPickerDateMillis
import java.time.ZoneId
import kotlinx.coroutines.delay

private enum class PickerStep { NONE, DATE, TIME }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskEditScreen(viewModel: TaskEditViewModel, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    var pickerStep by rememberSaveable { mutableStateOf(PickerStep.NONE) }
    var pickedDate by rememberSaveable { mutableStateOf<Long?>(null) }
    val now by produceState(viewModel.now()) {
        while (true) {
            delay(60_000 - value % 60_000)
            value = viewModel.now()
        }
    }

    LaunchedEffect(state.finished) {
        if (state.finished) onClose()
    }

    // Salva com ou sem a permissão: negar a notificação não impede de guardar a tarefa.
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.save()
    }
    val onSave: () -> Unit = {
        val dueAt = state.dueAt
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            dueAt != null && dueAt > viewModel.now() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.save()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isNew) R.string.new_task else R.string.edit_task)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    if (!state.isNew) {
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = stringResource(R.string.delete))
                        }
                    }
                    TextButton(onClick = onSave, enabled = state.canSave) {
                        Text(stringResource(R.string.save))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = state.title,
                onValueChange = viewModel::onTitleChange,
                label = { Text(stringResource(R.string.title_label)) },
                singleLine = true,
                enabled = !state.loading,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.notes,
                onValueChange = viewModel::onNotesChange,
                label = { Text(stringResource(R.string.notes_label)) },
                minLines = 3,
                enabled = !state.loading,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            ReminderRow(
                dueAt = state.dueAt,
                now = now,
                enabled = !state.loading,
                onPick = { pickerStep = PickerStep.DATE },
                onClear = { viewModel.onDueAtChange(null) },
            )
        }
    }

    val zone = ZoneId.systemDefault()
    val initialDueAt = state.dueAt ?: suggestedDueAt(now, zone)

    if (pickerStep == PickerStep.DATE) {
        val dateState = rememberDatePickerState(initialSelectedDateMillis = toPickerDateMillis(initialDueAt, zone))
        DatePickerDialog(
            onDismissRequest = { pickerStep = PickerStep.NONE },
            confirmButton = {
                TextButton(
                    enabled = dateState.selectedDateMillis != null,
                    onClick = {
                        pickedDate = dateState.selectedDateMillis
                        pickerStep = if (pickedDate != null) PickerStep.TIME else PickerStep.NONE
                    },
                ) { Text(stringResource(R.string.next)) }
            },
            dismissButton = {
                TextButton(onClick = { pickerStep = PickerStep.NONE }) { Text(stringResource(R.string.cancel)) }
            },
        ) {
            DatePicker(state = dateState)
        }
    }

    if (pickerStep == PickerStep.TIME) {
        val (hour, minute) = hourAndMinute(initialDueAt, zone)
        val timeState = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
        TimePickerDialog(
            onDismissRequest = { pickerStep = PickerStep.NONE },
            title = { Text(stringResource(R.string.reminder_label)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickedDate?.let { date ->
                            viewModel.onDueAtChange(combineDateAndTime(date, timeState.hour, timeState.minute, zone))
                        }
                        pickerStep = PickerStep.NONE
                    },
                ) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { pickerStep = PickerStep.NONE }) { Text(stringResource(R.string.cancel)) }
            },
        ) {
            TimePicker(state = timeState)
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        viewModel.delete()
                    },
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun ReminderRow(dueAt: Long?, now: Long, enabled: Boolean, onPick: () -> Unit, onClear: () -> Unit) {
    Column {
        Text(stringResource(R.string.reminder_label), style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onPick, enabled = enabled) {
                Text(
                    if (dueAt == null) {
                        stringResource(R.string.no_reminder)
                    } else {
                        formatDue(dueAt, now, ZoneId.systemDefault())
                    },
                )
            }
            if (dueAt != null) {
                IconButton(onClick = onClear, enabled = enabled) {
                    Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.remove_reminder))
                }
            }
        }
        if (dueAt != null && dueAt <= now) {
            Text(
                text = stringResource(R.string.reminder_in_past),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
