package com.mori.admin.wear

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AlertDialog
import androidx.wear.compose.material3.AlertDialogDefaults
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.DatePicker
import androidx.wear.compose.material3.DatePickerType
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimePicker
import androidx.wear.compose.material3.TimePickerType
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

private enum class MaintenanceAction { Plan, Extend, End }
private enum class SchedulePicker { StartDate, StartTime, EndDate, EndTime }
private const val DefaultDurationMillis = 30 * 60_000L
private fun formatScheduleTime(value: Long) =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(value))

@Composable
internal fun maintenanceStatus(control: Control?, now: Long): String {
    val window = control?.maintenanceWindow
    return stringResource(when {
        control == null -> R.string.control_none
        control.maintenance -> R.string.maintenance_manual
        window?.active(now) == true && window.upgrade -> R.string.maintenance_upgrading
        window?.active(now) == true -> R.string.home_maintenance_on
        window != null && now < window.startsAt -> R.string.maintenance_scheduled
        else -> R.string.home_maintenance_off
    })
}

@Composable
internal fun MaintenanceScreen(state: AdminUiState, onSave: (MaintenanceWindow?, Boolean) -> Unit) {
    val control = state.summary?.control
    val window = control?.maintenanceWindow
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(window) {
        now = System.currentTimeMillis()
        while (window != null && now < window.endsAt) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    val active = window?.active(now) == true && control?.maintenance != true
    val pending = window != null && now < window.startsAt && control?.maintenance != true
    var startAt by rememberSaveable { mutableStateOf<Long?>(null) }
    var endAt by rememberSaveable { mutableStateOf<Long?>(null) }
    var upgrade by rememberSaveable { mutableStateOf(false) }
    var picker by rememberSaveable { mutableStateOf<SchedulePicker?>(null) }
    var previewAt by rememberSaveable { mutableLongStateOf(0) }
    var minimumAt by rememberSaveable { mutableLongStateOf(0) }
    var chosenDay by rememberSaveable { mutableLongStateOf(0) }
    var inputError by rememberSaveable { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf<MaintenanceAction?>(null) }
    val scroll = rememberTransformingLazyColumnState()
    val zone = ZoneId.systemDefault()

    fun edit(start: Boolean) {
        val current = System.currentTimeMillis()
        minimumAt = if (start) current else maxOf(current, startAt ?: current) + 1
        val default = if (start) current + 10 * 60_000L else (startAt ?: current) + DefaultDurationMillis
        previewAt = maxOf((minimumAt + 59_999) / 60_000 * 60_000, (if (start) startAt else endAt) ?: default)
        picker = if (start) SchedulePicker.StartDate else SchedulePicker.EndDate
    }

    fun draft(): MaintenanceWindow? {
        val current = System.currentTimeMillis()
        val starts = startAt ?: current
        val ends = endAt ?: starts + DefaultDurationMillis
        return MaintenanceWindow(starts, ends, upgrade).takeIf { starts >= current && ends > starts }
    }

    BackHandler(enabled = picker != null) {
        picker = when (picker) {
            SchedulePicker.StartTime -> SchedulePicker.StartDate
            SchedulePicker.EndTime -> SchedulePicker.EndDate
            else -> null
        }
    }
    AnimatedContent(picker, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "Maintenance picker") { step ->
        val initial = Instant.ofEpochMilli(previewAt).atZone(zone)
        when (step) {
            SchedulePicker.StartDate, SchedulePicker.EndDate -> DatePicker(
                initialDate = initial.toLocalDate(),
                minValidDate = Instant.ofEpochMilli(minimumAt).atZone(zone).toLocalDate(),
                datePickerType = DatePickerType.DayMonthYear,
                modifier = Modifier.fillMaxSize(),
                onDatePicked = { day ->
                    chosenDay = day.toEpochDay()
                    picker = if (step == SchedulePicker.StartDate) SchedulePicker.StartTime else SchedulePicker.EndTime
                },
            )
            SchedulePicker.StartTime, SchedulePicker.EndTime -> TimePicker(
                initialTime = initial.toLocalTime().withSecond(0).withNano(0),
                timePickerType = TimePickerType.HoursMinutes24H,
                modifier = Modifier.fillMaxSize(),
                onTimePicked = { time ->
                    val local = LocalDate.ofEpochDay(chosenDay).atTime(time)
                    val zoned = local.atZone(zone)
                    val picked = zoned.toInstant().toEpochMilli()
                    inputError = local != zoned.toLocalDateTime() || picked < maxOf(minimumAt, System.currentTimeMillis())
                    if (!inputError) {
                        if (step == SchedulePicker.StartTime) startAt = picked else endAt = picked
                    }
                    picker = null
                },
            )
            null -> {
                ScreenScaffold(scrollState = scroll, timeText = { TopTime(scroll) }) { padding ->
                    TransformingLazyColumn(state = scroll, contentPadding = padding,
                        verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        item {
                            Column(Modifier.fillMaxWidth().padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(stringResource(R.string.maintenance_schedule), textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.titleSmall)
                                Text(maintenanceStatus(control, now), color = Gold.light, textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (window != null && (active || pending)) item {
                            val remaining = (((if (active) window.endsAt else window.startsAt) - now).coerceAtLeast(0) + 999) / 1_000
                            Column(Modifier.fillMaxWidth().background(Gold.container, RoundedCornerShape(20.dp)).padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(stringResource(if (active) R.string.maintenance_remaining else R.string.maintenance_starts_in),
                                    style = MaterialTheme.typography.labelSmall, color = Gold.light)
                                Text(String.format(Locale.ROOT, "%02d:%02d:%02d", remaining / 3600, remaining / 60 % 60, remaining % 60),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"), color = Gold.light)
                                Text(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                    .format(Date(if (active) window.endsAt else window.startsAt)),
                                    style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                            }
                        }
                        if (active) item {
                            FilledTonalButton(onClick = { confirm = MaintenanceAction.Extend }, enabled = !state.acting,
                                modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.maintenance_extend)) })
                        }
                        if (active || pending || control?.maintenance == true) item {
                            FilledTonalButton(onClick = { confirm = MaintenanceAction.End }, enabled = !state.acting,
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(if (pending) R.string.maintenance_cancel else R.string.maintenance_end)) })
                        }
                        item {
                            FilledTonalButton(onClick = { upgrade = !upgrade }, enabled = !state.acting, modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(if (upgrade) R.string.maintenance_mode_upgrade else R.string.maintenance_mode_standard)) })
                        }
                        item {
                            FilledTonalButton(onClick = { edit(true) }, enabled = !state.acting, modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.maintenance_start_label)) },
                                secondaryLabel = { Text(startAt?.let(::formatScheduleTime) ?: stringResource(R.string.maintenance_begin_now)) })
                        }
                        item {
                            FilledTonalButton(onClick = { edit(false) }, enabled = !state.acting, modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.maintenance_end_label)) },
                                secondaryLabel = { Text(endAt?.let(::formatScheduleTime) ?: stringResource(R.string.maintenance_duration, 30)) })
                        }
                        if (startAt != null || endAt != null) item {
                            FilledTonalButton(onClick = { startAt = null; endAt = null; inputError = false }, enabled = !state.acting,
                                modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.maintenance_reset_times)) })
                        }
                        item {
                            Button(onClick = {
                                inputError = draft() == null
                                if (!inputError) confirm = MaintenanceAction.Plan
                            }, enabled = control != null && !state.acting,
                                modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.maintenance_apply)) })
                        }
                        val error = if (inputError) R.string.maintenance_invalid else state.error
                        if (error != null) item {
                            Text(stringResource(error), Modifier.fillMaxWidth().padding(6.dp), color = MaterialTheme.colorScheme.error,
                                textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }

    val action = confirm
    AlertDialog(visible = action != null, onDismissRequest = { confirm = null },
        title = { Text(stringResource(when (action) {
            MaintenanceAction.Extend -> R.string.maintenance_extend
            MaintenanceAction.End -> if (pending) R.string.maintenance_cancel else R.string.maintenance_end
            else -> R.string.maintenance_apply
        })) },
        text = {
            val plan = if (action == MaintenanceAction.Plan) draft() else null
            Text(when {
                plan != null -> stringResource(R.string.maintenance_confirm, formatScheduleTime(plan.startsAt),
                    formatScheduleTime(plan.endsAt))
                action == MaintenanceAction.Plan -> stringResource(R.string.maintenance_invalid)
                else -> stringResource(R.string.maintenance_confirm_change)
            })
        },
        confirmButton = {
            AlertDialogDefaults.ConfirmButton(onClick = {
                when (action) {
                    MaintenanceAction.Plan -> {
                        val plan = draft()
                        if (plan != null) onSave(plan, false) else inputError = true
                    }
                    MaintenanceAction.Extend -> onSave(null, true)
                    MaintenanceAction.End -> onSave(null, false)
                    null -> Unit
                }
                confirm = null
            })
        },
        dismissButton = { AlertDialogDefaults.DismissButton(onClick = { confirm = null }) },
    )
}
