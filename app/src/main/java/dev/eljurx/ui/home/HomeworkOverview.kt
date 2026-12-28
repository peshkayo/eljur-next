package dev.eljurx.ui.home

import dev.eljurx.ui.theme.appCardBorder
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import dev.eljurx.data.EljurRepository
import dev.eljurx.data.HomeworkDay
import dev.eljurx.data.HomeworkItem
import dev.eljurx.ui.homeworkKey
import java.time.LocalDate

@Composable
internal fun HomeworkOverview(
    days: List<HomeworkDay>,
    today: LocalDate,
    finished: Boolean,
    chosen: String?,
    done: Set<String>,
    pinned: Set<String>,
    onChoose: (String) -> Unit,
    onUpdate: (key: String, checked: Boolean, pin: Boolean) -> Unit,
) {
    val (dates, selected) = homeworkDates(today, days, finished, chosen)
    val day = days.find { it.date == selected.key() } ?: HomeworkDay(selected.key(), "", emptyList())
    val progress = day.progress(done)
    val colors = MaterialTheme.colorScheme
    val others = days.filter { it.date != day.date }.flatMap { other ->
        other.items.filter { homeworkKey(other.date, it) in pinned }.map { other.date to it }
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        border = appCardBorder(),
        color = colors.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Домашка", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                if (progress.total > 0) {
                    Text(
                        if (progress.completed == progress.total) "Всё готово" else "${progress.completed} из ${progress.total}",
                        color = colors.primary, style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dates.forEach { date ->
                    FilterChip(
                        selected = date == selected,
                        onClick = { onChoose(date.key()) },
                        label = {
                            Text(when (date) {
                                today -> "На сегодня"
                                today.plusDays(1) -> "На завтра"
                                else -> "На ${date.format(shortDate)}"
                            })
                        },
                    )
                }
            }
            if (progress.total == 0) {
                Text("Заданий нет", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            } else {
                val fraction by animateFloatAsState(progress.fraction, label = "Выполнение домашки")
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.padding(vertical = 8.dp).fillMaxWidth().height(7.dp)
                        .semantics { contentDescription = "Выполнено ${progress.completed} из ${progress.total}" },
                    trackColor = colors.surfaceContainerHighest,
                    drawStopIndicator = {},
                )
                day.items.sortedByDescending { homeworkKey(day.date, it) in pinned }.forEachIndexed { i, task ->
                    if (i > 0) HorizontalDivider(color = colors.outlineVariant.copy(alpha = .5f))
                    TaskRow(day.date, task, done, pinned, false, onUpdate)
                }
            }
            if (others.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("Закреплено на другие дни", style = MaterialTheme.typography.titleSmall)
                others.forEach { (date, task) -> TaskRow(date, task, done, pinned, true, onUpdate) }
            }
        }
    }
}

@Composable
private fun TaskRow(
    date: String,
    task: HomeworkItem,
    done: Set<String>,
    pinned: Set<String>,
    showDate: Boolean,
    onUpdate: (String, Boolean, Boolean) -> Unit,
) {
    val key = homeworkKey(date, task)
    val checked = key in done
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Checkbox(
            checked = checked,
            onCheckedChange = { onUpdate(key, it, false) },
            modifier = Modifier.semantics { contentDescription = "${task.subject}, ${task.text}" },
        )
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(task.subject, style = MaterialTheme.typography.titleSmall)
            SelectionContainer {
                Text(
                    task.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (checked) colors.onSurfaceVariant else colors.onSurface,
                    textDecoration = if (checked) TextDecoration.LineThrough else null,
                )
            }
            val info = listOfNotNull(
                if (showDate) "Сдать ${EljurRepository.fmtDate(date)}" else null,
                task.timeMinutes?.takeIf { it > 0 }?.let { "≈ $it мин" },
            )
            if (info.isNotEmpty()) {
                Text(info.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
            }
        }
        if (key in pinned) {
            IconButton(onClick = { onUpdate(key, false, true) }) {
                Icon(Icons.Filled.PushPin, "Открепить", tint = colors.primary, modifier = Modifier.size(19.dp))
            }
        }
    }
}
