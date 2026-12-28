package dev.eljurx.ui.schedule

import dev.eljurx.ui.theme.appScaffoldColor
import dev.eljurx.ui.theme.appTopBarColors
import dev.eljurx.ui.theme.appCardBorder
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.eljurx.EljurApp
import dev.eljurx.data.EljurRepository
import dev.eljurx.data.ScheduleDay
import dev.eljurx.ui.DayPager
import dev.eljurx.ui.WeekStrip
import dev.eljurx.ui.rememberWeekCache
import dev.eljurx.ui.weekKeys
import dev.eljurx.ui.weekOffsetFor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleScreen() {
    val app = LocalContext.current.applicationContext as EljurApp
    val repo = app.repository

    var weekOffset by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val keys = weekKeys(weekOffset)

    // кэш по неделям: соседние недели предзагружаются — свайп бесшовный
    val (days, weekError, reloadWeek) = rememberWeekCache(weekOffset) { f, t ->
        repo.schedule(f, t)
    }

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
        TopAppBar(colors = appTopBarColors(), title = { Text("Расписание") })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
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
                DayPager(selectedKey, onSelectDay = ::selectDay) { sel ->
                    val day = days.firstOrNull {
                        EljurRepository.dateSortKey(it.date) == sel
                    }
                    if (day != null) {
                        LazyColumn(
                            Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            item { DayCard(day) }
                            item { Spacer(Modifier.height(16.dp)) }
                        }
                    } else {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight()
                                .padding(top = 48.dp),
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
}

@Composable
private fun DayCard(day: ScheduleDay) {
    Card(Modifier.fillMaxWidth(), border = appCardBorder()) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    day.title.ifBlank { EljurRepository.fmtDate(day.date) },
                    style = MaterialTheme.typography.titleSmall,
                )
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
