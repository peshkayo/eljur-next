package dev.eljurx.ui.home

import dev.eljurx.ui.theme.appScaffoldColor
import dev.eljurx.ui.theme.appTopBarColors
import dev.eljurx.ui.theme.appCardBorder
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Refresh
import androidx.work.WorkManager
import dev.eljurx.notify.SyncWorker
import dev.eljurx.ui.syncTime
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.eljurx.EljurApp
import dev.eljurx.data.EljurRepository
import dev.eljurx.data.MarkItem
import dev.eljurx.data.Session
import dev.eljurx.ui.*
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

private val headerDate = DateTimeFormatter.ofPattern("EEEE, d MMMM", russian)

// Читаем системное время заново после паузы, не накапливая погрешность таймера.
private val clock = flow {
    while (true) {
        val now = LocalDateTime.now()
        emit(now)
        delay(1000L - now.nano / 1_000_000)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onOpenSettings: () -> Unit, onOpenSchedule: () -> Unit) {
    val app = LocalContext.current.applicationContext as EljurApp
    val repo = app.repository
    val session by app.sessionManager.session.collectAsStateWithLifecycle(initialValue = Session())
    val scope = rememberCoroutineScope()
    val time = clock.collectAsStateWithLifecycle(initialValue = remember { LocalDateTime.now() })
    val today by remember { derivedStateOf { time.value.toLocalDate() } }
    val revision = LocalRevision.current
    val online by app.connectivity.online.collectAsStateWithLifecycle()
    var request by rememberSaveable { mutableStateOf<java.util.UUID?>(null) }
    val work = request?.let { id ->
        val info by remember(id) { WorkManager.getInstance(app).getWorkInfoByIdFlow(id) }
            .collectAsStateWithLifecycle(initialValue = null)
        info
    }
    val syncing = request != null && work?.state?.isFinished != true
    val (scheduleState, reloadSchedule) = loadData(today, revision) {
        val days = repo.schedule(today.key(), today.plusDays(7).key(), requiredDay = today.key())
        SchoolDay(days, today)
    }
    val (hwState, reloadHw) = loadData(today, revision) {
        repo.homework(today.minusDays(14).key(), today.plusDays(14).key(), requiredDay = today.key())
    }
    val (marksState, reloadMarks) = loadData(today, revision) {
        repo.marks(repo.currentPeriod())
    }
    val day = (scheduleState as? Loadable.Ok)?.value
    val bell = remember(day) { derivedStateOf { day?.at(time.value.toLocalTime()) } }
    val finished by remember(bell) { derivedStateOf { bell.value?.phase == Phase.FINISHED } }
    var chosenDate by rememberSaveable(today) { mutableStateOf<String?>(null) }

    Scaffold(containerColor = appScaffoldColor(), contentColor = MaterialTheme.colorScheme.onBackground, contentWindowInsets = WindowInsets(0, 0, 0, 0), topBar = {
        TopAppBar(colors = appTopBarColors(), 
            windowInsets = WindowInsets(0, 0, 0, 0),
            title = {
                Column {
                    Text(
                        session.students.firstOrNull { it.id == session.studentId }?.label
                            ?: session.userTitle.ifBlank { "ЭлЖур" },
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        today.format(headerDate).replaceFirstChar { it.titlecase(russian) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            actions = {
                IconButton(
                    enabled = online && !syncing,
                    onClick = { request = SyncWorker.syncNow(app) },
                ) {
                    if (syncing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Filled.Refresh, "Обновить дневник")
                }
                IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, "Настройки") }
            },
        )
    }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (online) {
                item("sync") {
                    val failed = work?.state == androidx.work.WorkInfo.State.FAILED
                    val label = when {
                        failed -> "Не удалось обновить дневник"
                        syncing -> "Обновляем дневник…"
                        else -> syncTime(session.lastSync)
                    }
                    Text(label, style = MaterialTheme.typography.labelMedium,
                        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item("schedule") {
                LoadableContent(scheduleState, reloadSchedule) { schoolDay ->
                    bell.value?.let { LessonCard(schoolDay, it, today, onOpenSchedule) }
                }
            }
            item("homework") {
                LoadableContent(hwState, reloadHw) { days ->
                    HomeworkOverview(
                        days, today, finished, chosenDate, session.doneHomework, session.pinnedHomework,
                        onChoose = { chosenDate = it },
                        onUpdate = { key, checked, pin ->
                            val id = session.scopeId
                            scope.launch { app.updateHomework(id, key, checked, pin) }
                        },
                    )
                }
            }
            item("marks") {
                LoadableContent(marksState, reloadMarks) { subjects ->
                    val marks = subjects.flatMap { subject -> subject.marks.map { subject.name to it } }
                    val debts = marks.filter { it.second.isDebt }.sortedBy {
                        EljurRepository.dateSortKey(it.second.fixUntil) ?: "99999999"
                    }
                    val latest = marks.sortedByDescending {
                        EljurRepository.dateSortKey(it.second.date) ?: ""
                    }.take(3)
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (debts.isNotEmpty()) MarkDebtsCard(debts)
                        if (latest.isNotEmpty()) LatestMarksCard(latest)
                    }
                }
            }
        }
    }
}

@Composable
private fun LatestMarksCard(marks: List<Pair<String, MarkItem>>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        border = appCardBorder(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(18.dp)) {
            Text("Последние оценки", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            marks.forEach { (subject, m) ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MarkBadge(m, 26.dp)
                    Column(Modifier.padding(start = 10.dp).weight(1f)) {
                        Text(subject, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        if (m.comment.isNotBlank()) {
                            Text(
                                m.comment,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                    Text(
                        EljurRepository.fmtDate(m.date),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
