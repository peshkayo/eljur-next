package dev.eljurx.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.eljurx.EljurApp
import dev.eljurx.data.Profile
import dev.eljurx.notify.SyncWorker
import dev.eljurx.ui.Loadable
import dev.eljurx.ui.loadData
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as EljurApp
    val session by app.sessionManager.session.collectAsState(initial = dev.eljurx.data.Session())
    val repo = app.repository
    val scope = rememberCoroutineScope()
    val btnShape = dev.eljurx.ui.theme.appButtonShape(session.buttonStyle)
    val (profileState, reloadProfile) = loadData { repo.profile.value ?: repo.refreshProfile().let { repo.profile.value } }

    Scaffold(topBar = {
        TopAppBar(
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
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Аккаунт", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    val p = repo.profile.collectAsState().value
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
                    OutlinedButton(onClick = { scope.launch { repo.refreshProfile() } }, shape = btnShape) {
                        Text("Обновить профиль")
                    }
                }
            }

            // оформление
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Оформление", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    Text("Стиль", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("material" to "Material", "expressive" to "Экспрессивный")
                            .forEach { (style, label) ->
                                val selected = session.styleId == style
                                if (selected) {
                                    Button(onClick = {}, shape = btnShape) { Text(label) }
                                } else {
                                    OutlinedButton(onClick = {
                                        scope.launch { app.sessionManager.setStyleId(style) }
                                    }, shape = btnShape) { Text(label) }
                                }
                            }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Тема", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    Text("Кнопки", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Уведомления", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    ToggleRow(
                        "Новые оценки",
                        session.notifyMarks,
                    ) { v -> scope.launch {
                        app.sessionManager.setNotifyMarks(v)
                        reschedule(app, v, session.notifyHomework, session.syncIntervalHours)
                    } }
                    ToggleRow(
                        "Новые домашние задания",
                        session.notifyHomework,
                    ) { v -> scope.launch {
                        app.sessionManager.setNotifyHomework(v)
                        reschedule(app, session.notifyMarks, v, session.syncIntervalHours)
                    } }
                    Spacer(Modifier.height(8.dp))
                    Text("Частота проверки", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 3, 6, 12).forEach { h ->
                            val selected = session.syncIntervalHours == h
                            if (selected) {
                                Button(onClick = {}, shape = btnShape) { Text("${h} ч") }
                            } else {
                                OutlinedButton(onClick = {
                                    scope.launch { app.sessionManager.setSyncIntervalHours(h) }
                                    SyncWorker.schedule(app, h)
                                }, shape = btnShape) { Text("${h} ч") }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        SyncWorker.schedule(app, session.syncIntervalHours)
                    }, shape = btnShape) { Text("Применить расписание синхронизации") }
                }
            }

            // действия
            Button(
                onClick = {
                    SyncWorker.schedule(app, session.syncIntervalHours)
                    SyncWorker.syncNow(app)
                },
                shape = btnShape,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Синхронизировать сейчас") }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        repo.logout()
                        onBack()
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
        }
    }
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

private fun reschedule(app: EljurApp, marks: Boolean, hw: Boolean, hours: Int) {
    // настройки применятся при следующем запуске воркера; принудительно перепланируем
    SyncWorker.schedule(app, hours)
}
