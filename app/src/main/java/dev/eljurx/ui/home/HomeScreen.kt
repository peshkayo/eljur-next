package dev.eljurx.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.eljurx.EljurApp
import dev.eljurx.data.EljurRepository
import dev.eljurx.data.ScheduleDay
import dev.eljurx.ui.LoadableContent
import dev.eljurx.ui.MarkDebtsCard
import dev.eljurx.ui.displayAverage
import dev.eljurx.ui.homeworkKey
import dev.eljurx.ui.loadData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(onOpenSettings: () -> Unit) {
    val app = LocalContext.current.applicationContext as EljurApp
    val repo = app.repository
    val session by app.sessionManager.session.collectAsState(initial = dev.eljurx.data.Session())

    val today = EljurRepository.todayKey()
    val weekLater = EljurRepository.dateKey(EljurRepository.addDays(Date(), 7))

    val (schedState, reloadSched) = loadData(today) {
        repo.schedule(today, weekLater)
    }
    val (hwState, reloadHw) = loadData(today) {
        repo.homework(today, weekLater)
    }
    val (marksState, _) = loadData(today) {
        repo.marks(repo.currentPeriod())
    }

    Scaffold(topBar = {
        TopAppBar(
            title = {
                Column {
                    Text(session.userTitle.ifBlank { "ЭлЖур" })
                    Text(
                        SimpleDateFormat("EEEE, d MMMM", Locale.forLanguageTag("ru")).format(Date()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            actions = { IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, "Настройки") } },
        )
    }) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Spacer(Modifier.height(4.dp)) }
            item {
                LoadableContent(schedState, reloadSched) { days ->
                    val todayDay = days.firstOrNull { it.date == today }
                    TodayCard(todayDay)
                }
            }
            item {
                LoadableContent(marksState, { }) { subjects ->
                    // ДЛГ-долги — приоритетный блок сразу под расписанием
                    val dlgs = subjects.flatMap { s ->
                        s.marks.filter { it.isDebt }.map { s.name to it }
                    }.sortedBy {
                        EljurRepository.dateSortKey(it.second.fixUntil) ?: "99999999"
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (dlgs.isNotEmpty()) MarkDebtsCard(dlgs)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            subjects.take(4).forEach { s ->
                                Card(Modifier.weight(1f)) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text(s.name, style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1)
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            s.displayAverage(),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = averageColor(s.averageText),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                LoadableContent(hwState, reloadHw) { days ->
                    HomeworkPreview(days, today, session.doneHomework, session.pinnedHomework)
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

private fun averageColor(text: String): Color {
    val avg = text.trim().replace(',', '.').toDoubleOrNull() ?: return Color.Unspecified
    if (avg <= 0.0) return Color.Unspecified
    return when {
        avg >= 4.5 -> Color(0xFF2E7D32)
        avg >= 3.5 -> Color(0xFF558B2F)
        avg >= 2.5 -> Color(0xFFF9A825)
        else -> Color(0xFFC62828)
    }
}

@Composable
private fun TodayCard(day: ScheduleDay?) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            when {
                day == null -> Text("Нет данных о расписании")
                day.holiday != null -> Text("\uD83C\uDF89 ${day.holiday}")
                day.lessons.isEmpty() -> Text("Сегодня уроков нет")
                else -> day.lessons.forEach { l ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    if (l.num > 0) "${l.num}" else "•",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                            if (l.startTime != null) {
                                Text(
                                    buildString {
                                        append(l.startTime)
                                        l.endTime?.let { append("–$it") }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(l.name, style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f))
                                if (l.isControl) {
                                    Text(
                                        "контрольная  ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                                if (l.room.isNotBlank()) {
                                    Text(
                                        l.room,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            val meta = listOfNotNull(
                                l.teacher.takeIf { it.isNotBlank() },
                                l.topic.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            if (meta.isNotBlank()) {
                                Text(meta, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (l.homework.isNotEmpty()) {
                                Text(
                                    "ДЗ: ${l.homework.joinToString("; ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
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
private fun HomeworkPreview(
    days: List<dev.eljurx.data.HomeworkDay>,
    today: String,
    done: Set<String>,
    pinned: Set<String>,
) {
    // закреплённые задания со всех дней недели — в приоритете
    val pinnedItems = days.flatMap { day ->
        day.items.filter { homeworkKey(day.date, it) in pinned }
            .map { Triple(day.date, day.title.ifBlank { EljurRepository.fmtDate(day.date) }, it) }
    }.sortedBy { it.first }
    val todayDay = days.firstOrNull { it.date == today }
    val todayItems = todayDay?.items.orEmpty()

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            if (pinnedItems.isEmpty() && todayItems.isEmpty()) {
                Text("Заданий нет")
            } else {
            if (pinnedItems.isNotEmpty()) {
                Text(
                    "Закреплённые",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(6.dp))
                pinnedItems.forEach { (date, dayTitle, h) ->
                    val key = homeworkKey(date, h)
                    val isDone = done.contains(key)
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Icon(
                            Icons.Filled.PushPin, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 2.dp).height(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Text(
                                    h.subject,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                h.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.onSurface,
                                textDecoration = if (isDone)
                                    androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                            )
                            Text(
                                "сдать: $dayTitle" +
                                    (h.timeMinutes?.let { " · ≈$it мин" } ?: ""),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (todayItems.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(10.dp))
                }
            }
            if (todayItems.isEmpty()) {
                Text(
                    "На сегодня заданий нет",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                todayItems.forEach { h ->
                    val isDone = done.contains(homeworkKey(today, h))
                    Column(Modifier.padding(vertical = 5.dp)) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                h.subject,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            h.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface,
                        )
                        h.timeMinutes?.let {
                            Text(
                                "≈ $it мин",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            }
        }
    }
}
