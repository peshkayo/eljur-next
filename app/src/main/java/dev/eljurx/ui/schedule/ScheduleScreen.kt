package dev.eljurx.ui.schedule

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.eljurx.EljurApp
import dev.eljurx.data.EljurRepository
import dev.eljurx.data.ScheduleDay
import dev.eljurx.ui.LoadableContent
import dev.eljurx.ui.loadData
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private val WEEKDAYS = listOf("ПН", "ВТ", "СР", "ЧТ", "ПТ", "СБ", "ВС")
private val dayFmt = SimpleDateFormat("d", Locale.US)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen() {
    val app = LocalContext.current.applicationContext as EljurApp
    val repo = app.repository

    var weekOffset by remember { mutableIntStateOf(0) }

    // даты пн–вс отображаемой недели
    val weekDates = remember(weekOffset) {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, weekOffset * 7)
        cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        (0..6).map {
            val d = cal.time
            cal.add(Calendar.DAY_OF_YEAR, 1)
            d
        }
    }
    val keys = weekDates.map { EljurRepository.dateKey(it) }
    val from = keys.first()
    val to = keys.last()

    val (state, reload) = loadData(from) { repo.schedule(from, to) }

    val todayKey = EljurRepository.todayKey()
    var selectedKey by remember(weekOffset) {
        mutableStateOf(todayKey.takeIf { it in keys } ?: from)
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Расписание") })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            // лента недели: стрелки + 7 дней
            Row(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { weekOffset-- }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Назад")
                }
                Row(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    weekDates.forEachIndexed { i, d ->
                        WeekDayCell(
                            modifier = Modifier.weight(1f),
                            weekday = WEEKDAYS[i],
                            dayNum = dayFmt.format(d),
                            selected = keys[i] == selectedKey,
                            isToday = keys[i] == todayKey,
                            onClick = { selectedKey = keys[i] },
                        )
                    }
                }
                IconButton(onClick = { weekOffset++ }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Вперёд")
                }
            }
            Text(
                "${EljurRepository.fmtDate(from)} — ${EljurRepository.fmtDate(to)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (weekOffset != 0) {
                androidx.compose.material3.TextButton(
                    onClick = { weekOffset = 0 },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) { Text("Текущая неделя") }
            }
            Spacer(Modifier.height(4.dp))
            LoadableContent(state, reload) { days ->
                val day = days.firstOrNull { it.date == selectedKey }
                if (day != null) {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item { DayCard(day) }
                        item { Spacer(Modifier.height(16.dp)) }
                    }
                } else {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            "Нет данных за этот день",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeekDayCell(
    modifier: Modifier = Modifier,
    weekday: String,
    dayNum: String,
    selected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 1.dp, vertical = 4.dp),
    ) {
        Text(
            weekday,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Surface(
            shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
            color = when {
                selected -> MaterialTheme.colorScheme.primary
                isToday -> MaterialTheme.colorScheme.primaryContainer
                else -> Color.Transparent
            },
        ) {
            Text(
                dayNum,
                style = MaterialTheme.typography.titleSmall,
                color = when {
                    selected -> MaterialTheme.colorScheme.onPrimary
                    isToday -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DayCard(day: ScheduleDay) {
    val isToday = day.date == EljurRepository.todayKey()
    Card(
        Modifier.fillMaxWidth(),
        colors = if (isToday) CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ) else CardDefaults.cardColors(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    day.title.ifBlank { EljurRepository.fmtDate(day.date) },
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isToday) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
                )
                if (isToday) Text("сегодня", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary)
            }
            if (day.holiday != null) {
                Text(day.holiday, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.tertiary)
            } else if (day.lessons.isEmpty()) {
                Text("Нет уроков", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                day.lessons.forEach { l ->
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        // бейдж с номером урока и временем (ширина по контенту — время не режется)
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
                                SelectionContainer {
                                    Text("ДЗ: ${l.homework.joinToString("; ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
