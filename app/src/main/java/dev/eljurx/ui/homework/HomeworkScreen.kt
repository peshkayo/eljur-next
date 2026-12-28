package dev.eljurx.ui.homework

import dev.eljurx.ui.theme.appScaffoldColor
import dev.eljurx.ui.theme.appTopBarColors
import dev.eljurx.ui.theme.appCardBorder
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import android.content.ClipData
import android.widget.Toast
import dev.eljurx.EljurApp
import dev.eljurx.data.EljurRepository
import dev.eljurx.data.FileDownloads
import dev.eljurx.data.HomeworkDay
import dev.eljurx.data.HomeworkFile
import dev.eljurx.data.Session
import dev.eljurx.ui.DayPager
import dev.eljurx.ui.WeekStrip
import dev.eljurx.ui.homeworkKey
import dev.eljurx.ui.rememberWeekCache
import dev.eljurx.ui.weekKeys
import dev.eljurx.ui.weekOffsetFor
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeworkScreen() {
    val app = LocalContext.current.applicationContext as EljurApp
    val repo = app.repository
    val session by app.sessionManager.session.collectAsState(initial = Session())
    val scope = rememberCoroutineScope()

    var weekOffset by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val keys = weekKeys(weekOffset)

    // кэш по неделям: соседние недели предзагружаются — свайп бесшовный
    var planning by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val (days, weekError, reloadWeek) = androidx.compose.runtime.key(planning) {
        rememberWeekCache(weekOffset) { f, t ->
            repo.homework(dueDate(f, planning), dueDate(t, planning))
        }
    }
    var fileDialog by remember { mutableStateOf<HomeworkFile?>(null) }

    val todayKey = EljurRepository.todayKey()
    var selectedKey by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(todayKey) }

    fun setWeekOffset(newOffset: Int) {
        val newKeys = weekKeys(newOffset)
        if (selectedKey !in newKeys) {
            val idx = keys.indexOf(selectedKey).coerceIn(0, newKeys.lastIndex)
            selectedKey = newKeys[idx]
        }
        weekOffset = newOffset
    }

    fun selectDay(key: String) {
        selectedKey = key
        weekOffset = weekOffsetFor(key)
    }

    Scaffold(containerColor = appScaffoldColor(), contentColor = MaterialTheme.colorScheme.onBackground, topBar = {
        TopAppBar(colors = appTopBarColors(), title = { Text("Домашние задания") })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Планировать за день до сдачи", Modifier.weight(1f))
                androidx.compose.material3.Switch(checked = planning, onCheckedChange = { planning = it })
            }
            WeekStrip(
                weekOffset = weekOffset,
                selectedKey = selectedKey,
                onWeekChange = ::setWeekOffset,
                onSelectDay = ::selectDay,
            )
            Spacer(Modifier.height(4.dp))
            if (days == null) {
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (weekError != null) {
                        Text(
                            weekError,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        TextButton(onClick = reloadWeek) { Text("Повторить") }
                    } else {
                        CircularProgressIndicator()
                    }
                }
            } else {
                val done = session.doneHomework
                val pinned = session.pinnedHomework
                DayPager(selectedKey, onSelectDay = ::selectDay) { sel ->
                    val day = days.firstOrNull {
                        EljurRepository.dateSortKey(it.date) == dueDate(sel, planning)
                    }
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (day == null || day.items.isEmpty()) {
                            item {
                                Text(
                                    "Заданий нет",
                                    Modifier.padding(top = 24.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            item {
                                HomeworkCard(day, done, pinned, onFileClick = { fileDialog = it }, onToggle = { key, checked ->
                                    scope.launch { app.updateHomework(session.scopeId, key, checked, pin = false) }
                                }, onTogglePin = { key, pin ->
                                    scope.launch { app.sessionManager.updateHomework(session.scopeId, key, pin, pin = true) }
                                })
                            }
                        }
                        item { Spacer(Modifier.height(16.dp)) }
                    }
                }
            }
        }
    }

    fileDialog?.let { f ->
        AttachmentDialog(f, session.scopeId, onDismiss = { fileDialog = null })
    }
}

@Composable
private fun HomeworkCard(
    day: HomeworkDay,
    done: Set<String>,
    pinned: Set<String>,
    onFileClick: (HomeworkFile) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
) {
    Card(Modifier.fillMaxWidth(), border = appCardBorder()) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Сдать ${EljurRepository.fmtDate(day.date)}",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            // группируем по предмету: файлы показываем один раз на группу
            day.items.groupBy { it.subject }.forEach { (subject, items) ->
                Column(Modifier.padding(top = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                subject,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        if (items.any { it.individual }) {
                            Text(" · индивидуальное", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary)
                        }
                    }
                    items.first().files.forEach { f ->
                        Spacer(Modifier.height(4.dp))
                        FileRow(f, onClick = { onFileClick(f) })
                    }
                    items.forEach { h ->
                        val key = homeworkKey(day.date, h)
                        val isDone = done.contains(key)
                        val isPinned = pinned.contains(key)
                        Row(verticalAlignment = Alignment.Top) {
                            Checkbox(
                                checked = isDone,
                                onCheckedChange = { onToggle(key, it) },
                            )
                            Column(Modifier.weight(1f)) {
                                SelectionContainer {
                                    Text(
                                        h.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(top = 12.dp),
                                        color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant
                                        else MaterialTheme.colorScheme.onSurface,
                                        textDecoration = if (isDone) TextDecoration.LineThrough else null,
                                    )
                                }
                                h.timeMinutes?.let {
                                    Text(
                                        "≈ $it мин",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onTogglePin(key, !isPinned) },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                    contentDescription = if (isPinned) "Открепить" else "Закрепить",
                                    tint = if (isPinned) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FileRow(f: HomeworkFile, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
    ) {
        Icon(
            Icons.Filled.AttachFile, contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.height(18.dp),
        )
        Spacer(Modifier.padding(2.dp))
        Text(
            f.name,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            textDecoration = TextDecoration.Underline,
        )
    }
}

@Composable
internal fun AttachmentDialog(f: HomeworkFile, accountScope: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    val app = context.applicationContext as EljurApp
    val online by app.connectivity.online.collectAsState()
    var saved by remember(f, accountScope) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(f, accountScope) {
        saved = FileDownloads.isSaved(context, accountScope, f)
    }

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()

    fun download(openAfter: Boolean) {
        scope.launch {
            busy = true
            try {
                val file = FileDownloads.download(context, accountScope, f.url, f.name)
                saved = true
                toast(if (openAfter) "Открываю ${file.name}" else "Сохранено: ${file.name}")
                if (openAfter) {
                    runCatching { FileDownloads.open(context, file) }
                        .onFailure { toast("Не удалось открыть файл") }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("Ошибка загрузки: ${e.message ?: "нет сети"}")
            } finally {
                busy = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(f.name, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                FileAction(
                    icon = { Icon(Icons.Filled.Download, null) },
                    label = when {
                        saved -> "Сохранено на устройстве"
                        !online -> "Для скачивания нужен интернет"
                        else -> "Скачать для офлайн-доступа"
                    },
                    enabled = online && !saved && !busy,
                ) { download(openAfter = false) }
                FileAction(
                    icon = {
                        if (busy) CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        ) else Icon(Icons.Filled.OpenInBrowser, null)
                    },
                    label = when {
                        busy -> "Загрузка…"
                        saved -> "Открыть файл"
                        else -> "Скачать и открыть"
                    },
                    enabled = !busy && (online || saved),
                ) { download(openAfter = true) }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                FileAction(
                    icon = { Icon(Icons.Filled.Share, null) },
                    label = "Скопировать ссылку",
                    enabled = !busy,
                ) {
                    scope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("link", f.url)))
                        toast("Ссылка скопирована")
                    }
                }
                FileAction(
                    icon = { Icon(Icons.Filled.OpenInBrowser, null) },
                    label = "Открыть в браузере",
                    enabled = !busy && online,
                ) {
                    openUrl(context, f.url)
                    onDismiss()
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Отмена") }
        },
    )
}

@Composable
private fun FileAction(
    icon: @Composable () -> Unit,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 12.dp),
    ) {
        androidx.compose.foundation.layout.Box(
            Modifier.padding(end = 16.dp),
            contentAlignment = Alignment.Center,
        ) { icon() }
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun openUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
        )
    }
}


internal fun dueDate(key: String, planning: Boolean): String {
    if (!planning) return key
    val format = java.time.format.DateTimeFormatter.BASIC_ISO_DATE
    return java.time.LocalDate.parse(key, format).plusDays(1).format(format)
}
