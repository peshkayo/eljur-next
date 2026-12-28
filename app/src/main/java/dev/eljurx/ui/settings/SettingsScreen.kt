package dev.eljurx.ui.settings

import dev.eljurx.ui.theme.appScaffoldColor
import dev.eljurx.ui.theme.appTopBarColors
import dev.eljurx.ui.theme.appCardBorder
import dev.eljurx.ui.theme.AppStyle
import android.app.TimePickerDialog
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.eljurx.EljurApp
import dev.eljurx.BuildConfig
import dev.eljurx.data.Profile
import dev.eljurx.notify.SyncWorker
import dev.eljurx.data.parseProfile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import dev.eljurx.ui.Loadable
import dev.eljurx.ui.loadData
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as EljurApp
    val session by app.sessionManager.session.collectAsState(initial = dev.eljurx.data.Session())
    val repo = app.repository
    val online by app.connectivity.online.collectAsState()
    val scope = rememberCoroutineScope()
    val btnShape = dev.eljurx.ui.theme.appButtonShape(session.buttonStyle)
    val (profileState, _) = loadData(session.profileJson, session.studentId) {
        if (session.profileJson.isEmpty()) null
        else parseProfile(Json.parseToJsonElement(session.profileJson).jsonObject, session.studentId)
    }
    var error by remember { mutableStateOf<String?>(null) }
    var syncRequest by remember { mutableStateOf<java.util.UUID?>(null) }

    Scaffold(containerColor = appScaffoldColor(), contentColor = MaterialTheme.colorScheme.onBackground, topBar = {
        TopAppBar(colors = appTopBarColors(), 
            title = { Text("Настройки") },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
            },
        )
    }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // профиль
            Card(Modifier.fillMaxWidth(), border = appCardBorder()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Аккаунт", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    val p = (profileState as? Loadable.Ok)?.value
                    if (p != null) {
                        ProfileRows(p)
                    } else {
                        Text(session.userTitle.ifBlank { session.login },
                            style = MaterialTheme.typography.bodyMedium)
                        Text("vendor: ${session.vendor} · токен до ${session.expires}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(8.dp))
                    if (session.students.size > 1) {
                        Text("Ученик", style = MaterialTheme.typography.labelLarge)
                        session.students.forEach { student ->
                            OutlinedButton(
                                enabled = student.id != session.studentId,
                                onClick = { scope.launch {
                                    app.sessionManager.selectStudent(session.accountId, student.id)
                                } },
                                shape = btnShape,
                            ) { Text(if (student.id == session.studentId) "✓ ${student.label}" else student.label) }
                        }
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    OutlinedButton(onClick = { scope.launch {
                        error = null
                        runCatching { repo.refreshProfile() }.onFailure { error = it.message ?: "Ошибка профиля" }
                    } }, shape = btnShape) {
                        Text("Обновить профиль")
                    }
                }
            }

            // оформление
            Card(Modifier.fillMaxWidth(), border = appCardBorder()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Оформление", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text("Стиль", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppStyle.entries.forEach { style ->
                            val selected = AppStyle.fromId(session.styleId) == style
                            if (selected) {
                                Button(onClick = {}, shape = btnShape) { Text(style.title) }
                            } else {
                                OutlinedButton(onClick = {
                                    scope.launch { app.sessionManager.setStyleId(style.id) }
                                }, shape = btnShape) { Text(style.title) }
                            }
                        }
                    }
                    Text(
                        AppStyle.fromId(session.styleId).description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Тема", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("system" to "Системная", "light" to "Светлая", "dark" to "Тёмная")
                            .forEach { (mode, label) ->
                                val selected = session.themeMode == mode
                                if (selected) {
                                    Button(onClick = {}, shape = btnShape) { Text(label) }
                                } else {
                                    OutlinedButton(onClick = {
                                        scope.launch { app.sessionManager.setThemeMode(mode) }
                                    }, shape = btnShape) { Text(label) }
                                }
                            }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Акцентный цвет", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        // «От обоев» — Material You dynamic color (Android 12+)
                        run {
                            val selected = session.accentId == "dynamic"
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        androidx.compose.ui.graphics.Brush.sweepGradient(
                                            listOf(
                                                Color(0xFF6750A4), Color(0xFF7D5260),
                                                Color(0xFFB3261E), Color(0xFF7D5260),
                                            )
                                        )
                                    )
                                    .then(
                                        if (selected) Modifier.border(
                                            3.dp, MaterialTheme.colorScheme.onSurface, CircleShape,
                                        ) else Modifier
                                    )
                                    .clickable {
                                        scope.launch { app.sessionManager.setAccentId("dynamic") }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(Icons.Filled.Check, "От обоев",
                                        tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                        dev.eljurx.ui.theme.Accents.forEach { accent ->
                            val selected = session.accentId == accent.id
                            androidx.compose.foundation.layout.Box(
                                Modifier
                                    .size(40.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(accent.swatch)
                                    .then(
                                        if (selected) Modifier.border(
                                            3.dp,
                                            MaterialTheme.colorScheme.onSurface,
                                            androidx.compose.foundation.shape.CircleShape,
                                        ) else Modifier
                                    )
                                    .clickable {
                                        scope.launch { app.sessionManager.setAccentId(accent.id) }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        Icons.Filled.Check, accent.title,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    LauncherIconPicker()
                    Spacer(Modifier.height(12.dp))
                    Text("Кнопки", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("round" to "Скруглённые", "rect" to "Обычные")
                            .forEach { (style, label) ->
                                val selected = session.buttonStyle == style
                                if (selected) {
                                    Button(onClick = {}, shape = btnShape) { Text(label) }
                                } else {
                                    OutlinedButton(onClick = {
                                        scope.launch { app.sessionManager.setButtonStyle(style) }
                                    }, shape = btnShape) { Text(label) }
                                }
                            }
                    }
                    Spacer(Modifier.height(8.dp))
                    ToggleRow("Чёрный фон (AMOLED)", session.amoled) { v ->
                        scope.launch { app.sessionManager.setAmoled(v) }
                    }
                }
            }

            // уведомления
            Card(Modifier.fillMaxWidth(), border = appCardBorder()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Уведомления", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    ToggleRow(
                        "Новые оценки",
                        session.notifyMarks,
                    ) { v -> scope.launch {
                        app.sessionManager.setNotifyMarks(v)
                    } }
                    ToggleRow(
                        "Новые домашние задания",
                        session.notifyHomework,
                    ) { v -> scope.launch {
                        app.sessionManager.setNotifyHomework(v)
                    } }
                    ToggleRow("Новые уроки в расписании", session.notifySchedule) { enabled ->
                        scope.launch { app.sessionManager.setNotifySchedule(enabled) }
                    }
                    ToggleRow("Новые сообщения", session.notifyMessages) { enabled ->
                        scope.launch { app.sessionManager.setNotifyMessages(enabled) }
                    }
                    Spacer(Modifier.height(8.dp))
                    ToggleRow("Тихие часы", session.quietHoursEnabled) { enabled ->
                        scope.launch { app.sessionManager.setQuietHoursEnabled(enabled) }
                    }
                    if (session.quietHoursEnabled) {
                        val quiet = session.quietHours
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QuietTimeButton("С", quiet.start) { minute ->
                                scope.launch { app.sessionManager.setQuietTime(start = true, minute = minute) }
                            }
                            QuietTimeButton("До", quiet.end) { minute ->
                                scope.launch { app.sessionManager.setQuietTime(start = false, minute = minute) }
                            }
                        }
                        Text(
                            if (quiet.start == quiet.end) "Укажите разное время начала и окончания."
                            else "В это время данные обновляются, а уведомления пропускаются.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, app.packageName)
                        })
                    }) { Text("Уведомления в настройках Android") }
                    Spacer(Modifier.height(8.dp))
                    Text("Частота проверки", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 3, 6, 12).forEach { h ->
                            val selected = session.syncIntervalHours == h
                            if (selected) {
                                Button(onClick = {}, shape = btnShape) { Text("${h} ч") }
                            } else {
                                OutlinedButton(onClick = {
                                    scope.launch { app.sessionManager.setSyncIntervalHours(h) }
                                }, shape = btnShape) { Text("${h} ч") }
                            }
                        }
                    }

                }
            }

            Text(dev.eljurx.ui.syncTime(session.lastSync), style = MaterialTheme.typography.bodySmall)
            // действия
            Button(
                onClick = {
                    syncRequest = SyncWorker.syncNow(app)
                },
                shape = btnShape,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Синхронизировать сейчас") }
            syncRequest?.let { request ->
                val info by remember(request) {
                    WorkManager.getInstance(app).getWorkInfoByIdFlow(request)
                }.collectAsState(initial = null)
                Text(
                    when (info?.state) {
                        WorkInfo.State.SUCCEEDED -> "Данные обновлены"
                        WorkInfo.State.FAILED -> "Не удалось обновить данные"
                        WorkInfo.State.CANCELLED -> "Синхронизация отменена"
                        WorkInfo.State.ENQUEUED -> if (!online) "Обновим при подключении к интернету"
                        else if ((info?.runAttemptCount ?: 0) > 0) {
                            "Не удалось обновить данные. Повторим позже"
                        } else "Ожидаем запуска…"
                        else -> "Обновляем данные…"
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        app.logout()
                    }
                },
                shape = btnShape,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Выйти из аккаунта") }

            Spacer(Modifier.height(24.dp))
            Text(
                "Неофициальный клиент. Данные запрашиваются у API ЭлЖур " +
                    "от имени вашего аккаунта. Токен хранится локально на устройстве.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Версия ${BuildConfig.VERSION_NAME}",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun QuietTimeButton(label: String, minute: Int, onTime: (Int) -> Unit) {
    val context = LocalContext.current
    val display = String.format(Locale.ROOT, "%02d:%02d", minute / 60, minute % 60)
    OutlinedButton(onClick = {
        TimePickerDialog(context, { _, hour, minuteOfHour -> onTime(hour * 60 + minuteOfHour) },
            minute / 60, minute % 60, true).show()
    }) { Text("$label $display") }
}

@Composable
private fun ProfileRows(p: Profile) {
    Text(p.title.ifBlank { "${p.firstName} ${p.lastName}" }, style = MaterialTheme.typography.bodyLarge)
    if (p.klass.isNotBlank()) Text("Класс: ${p.klass}", style = MaterialTheme.typography.bodyMedium)
    if (p.school.isNotBlank()) Text(p.school, style = MaterialTheme.typography.bodyMedium)
    if (p.email.isNotBlank()) Text(p.email, style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
