package dev.eljurx.ui.marks

import dev.eljurx.ui.theme.appScaffoldColor
import dev.eljurx.ui.theme.appTopBarColors
import dev.eljurx.ui.theme.appCardBorder
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.eljurx.EljurApp
import dev.eljurx.data.EljurRepository
import dev.eljurx.data.MarkItem
import dev.eljurx.data.Period
import dev.eljurx.data.SubjectMarks
import dev.eljurx.data.FinalAssessment
import dev.eljurx.ui.DayPager
import dev.eljurx.ui.LoadableContent
import dev.eljurx.ui.MarkBadge
import dev.eljurx.ui.MarkDebtsCard
import dev.eljurx.ui.WeekStrip
import dev.eljurx.ui.displayAverage
import dev.eljurx.ui.loadData
import dev.eljurx.ui.markColor
import dev.eljurx.ui.rememberWeekCache
import dev.eljurx.ui.weekKeys
import dev.eljurx.ui.weekOffsetFor
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarksScreen() {
    val app = LocalContext.current.applicationContext as EljurApp
    val repo = app.repository

    var tab by rememberSaveable { mutableIntStateOf(0) }
    val statisticsState = rememberSaveableStateHolder()

    // ---------- периоды ----------
    val (periodsState, _) = loadData(dev.eljurx.ui.LocalRevision.current) { repo.periods() }
    val periods = (periodsState as? dev.eljurx.ui.Loadable.Ok)?.value ?: emptyList()
    val today = EljurRepository.todayKey()
    val currentPeriod = periods.firstOrNull {
        val s = EljurRepository.dateSortKey(it.start)
        val e = EljurRepository.dateSortKey(it.end)
        s != null && e != null && today >= s && today <= e
    } ?: periods.lastOrNull()
    var chosenPeriod by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedPeriod = periods.firstOrNull { it.name == chosenPeriod } ?: currentPeriod

    val (state, reload) = key(selectedPeriod) {
        loadData(dev.eljurx.ui.LocalRevision.current) { repo.marks(selectedPeriod) }
    }
    val (finalsState, reloadFinals) = loadData(dev.eljurx.ui.LocalRevision.current) { repo.finalAssessments() }

    // предзагрузка оценок по всем периодам параллельно —
    // переключение триместров не ждёт сеть (callCached дедуплицирует)
    LaunchedEffect(periods) {
        periods.filter { it.name != selectedPeriod?.name }.forEach { p ->
            launch { runCatching { repo.marks(p) } }
        }
    }

    // ---------- оценки по дням ----------
    var weekOffset by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val keys = weekKeys(weekOffset)

    // кэш по неделям: соседние недели предзагружаются — свайп бесшовный
    val (weekDays, weekError, reloadWeek) = rememberWeekCache(weekOffset) { f, t ->
        repo.marksRange(f, t)
    }
    var selectedKey by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(today) }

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
        TopAppBar(colors = appTopBarColors(), title = { Text("Оценки") })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SingleChoiceSegmentedButtonRow(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 8.dp),
            ) {
                val labels = listOf("По дням", "За период", "Статистика")
                labels.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = tab == index,
                        onClick = { tab = index },
                        shape = SegmentedButtonDefaults.itemShape(index, labels.size),
                        icon = {},
                    ) { Text(label) }
                }
            }

            if (tab == 0) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    WeekStrip(
                        weekOffset = weekOffset,
                        selectedKey = selectedKey,
                        onWeekChange = ::setWeekOffset,
                        onSelectDay = ::selectDay,
                    )
                }
                if (weekDays == null) {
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
                        MarksDayList(weekDays, sel)
                    }
                }
            } else {
                PeriodSelector(periods, selectedPeriod) { chosenPeriod = it.name }
                selectedPeriod?.let {
                    Text(
                        "${it.title.ifBlank { it.name }} · ${EljurRepository.fmtDate(it.start)} — ${EljurRepository.fmtDate(it.end)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                LoadableContent(state, reload) { subjects ->
                    if (tab == 2) {
                        statisticsState.SaveableStateProvider("gradeStatistics") {
                            GradeStatisticsContent(subjects)
                        }
                        return@LoadableContent
                    }
                    // ДЛГ-долги по всем предметам, отсортированные по сроку исправления
                    val dlgs = subjects.flatMap { s ->
                        s.marks.filter { it.isDebt }.map { s.name to it }
                    }.sortedBy {
                        EljurRepository.dateSortKey(it.second.fixUntil) ?: "99999999"
                    }
                    LazyColumn(
                        Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (dlgs.isNotEmpty()) {
                            item { MarkDebtsCard(dlgs) }
                        }
                        items(subjects) { s -> SubjectCard(s) }
                        item {
                            LoadableContent(finalsState, reloadFinals) { finals ->
                                if (finals.isNotEmpty()) {
                                    Spacer(Modifier.height(12.dp))
                                    FinalsTable(finals)
                                }
                            }
                        }
                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }
            }
        }
    }
}

/** Список предметов с оценками за выбранный день. */
@Composable
private fun MarksDayList(subjects: List<SubjectMarks>, sel: String) {
    val daySubjects = subjects.mapNotNull { s ->
        val ms = s.marks.filter { EljurRepository.dateSortKey(it.date) == sel }
        if (ms.isEmpty()) null else s.name to ms
    }
    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (daySubjects.isEmpty()) {
            item {
                Text(
                    "Оценок нет",
                    Modifier.padding(top = 24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(daySubjects) { (name, ms) -> DaySubjectMarksCard(name, ms) }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun DaySubjectMarksCard(subject: String, marks: List<MarkItem>) {
    Card(
        Modifier.fillMaxWidth(),
        border = appCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(subject, style = MaterialTheme.typography.titleSmall)
            marks.sortedByDescending { EljurRepository.dateSortKey(it.date) ?: "" }
                .forEach { m ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MarkBadge(m, 30.dp)
                        Column(Modifier.padding(start = 10.dp).weight(1f)) {
                            if (m.comment.isNotBlank()) {
                                Text(
                                    m.comment,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            if (m.isDebt) {
                                Text(
                                    m.fixUntil?.let { "долг, исправить до ${EljurRepository.fmtDate(it)}" }
                                        ?: "долг — срок исправления не указан",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
        }
    }
}

/** Горизонтальная лента чипов периодов/триместров. */
@Composable
private fun PeriodSelector(
    periods: List<Period>,
    selected: Period?,
    onSelect: (Period) -> Unit,
) {
    if (periods.isEmpty()) return
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        periods.forEach { p ->
            FilterChip(
                selected = p.name == selected?.name,
                onClick = { onSelect(p) },
                label = {
                    Text(
                        p.title.ifBlank {
                            "${EljurRepository.fmtDate(p.start)} — ${EljurRepository.fmtDate(p.end)}"
                        },
                        maxLines = 1,
                    )
                },
            )
        }
    }
}

@Composable
private fun SubjectCard(s: SubjectMarks) {
    var expanded by remember { mutableStateOf(false) }
    Card(
        Modifier.fillMaxWidth().clickable { expanded = !expanded },
        border = appCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(14.dp).animateContentSize()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${s.marks.size} оценок",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AverageBadge(s.displayAverage())
                Spacer(Modifier.size(8.dp))
                MarkDots(s.marks.takeLast(10))
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (expanded) {
                Spacer(Modifier.height(10.dp))
                s.marks.sortedByDescending { it.date }.forEach { m ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        MarkBadge(m, 26.dp)
                        Column(Modifier.padding(start = 10.dp)) {
                            Text(
                                EljurRepository.fmtDate(m.date),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (m.comment.isNotBlank()) {
                                Text(m.comment, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (m.isDebt) {
                                Text(
                                    m.fixUntil?.let { "исправить до ${EljurRepository.fmtDate(it)}" }
                                        ?: "долг — срок исправления не указан",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error,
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
private fun FinalsTable(finals: List<FinalAssessment>) {
    // колонки — периоды в порядке появления, строки — предметы
    val periods = finals.map { it.period.ifBlank { "Итог" } }.distinct()
    val bySubject = finals.groupBy { it.subject }

    Card(
        Modifier.fillMaxWidth(),
        border = appCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text("Итоговые оценки", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            // шапка
            Row(Modifier.fillMaxWidth()) {
                Text(
                    "Предмет",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1.5f).padding(end = 8.dp),
                )
                periods.forEach { p ->
                    Text(
                        p,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            HorizontalDivider()
            bySubject.forEach { (subject, list) ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        subject,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1.5f).padding(end = 8.dp),
                        maxLines = 3,
                    )
                    periods.forEach { p ->
                        val f = list.firstOrNull { it.period.ifBlank { "Итог" } == p }
                        Box(
                            Modifier.weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (f != null) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Surface(
                                        shape = CircleShape,
                                        color = assessmentColor(f.value).copy(alpha = 0.15f),
                                    ) {
                                        Text(
                                            f.value.ifBlank { "—" },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = assessmentColor(f.value),
                                        )
                                    }
                                    if (f.comment.isNotBlank()) {
                                        Text(
                                            f.comment,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            modifier = Modifier.padding(top = 2.dp),
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    "—",
                                    style = MaterialTheme.typography.bodySmall,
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

private fun assessmentColor(value: String): Color {
    return when (value.trim().firstOrNull { it.isDigit() }) {
        '5' -> Color(0xFF2E7D32)
        '4' -> Color(0xFF558B2F)
        '3' -> Color(0xFFF9A825)
        '2', '1' -> Color(0xFFC62828)
        else -> Color(0xFF9E9E9E)
    }
}

@Composable
private fun AverageBadge(average: String) {
    val text = average.ifBlank { "—" }
    val color = averageValue(text)?.let { avg ->
        when {
            avg >= 4.5 -> Color(0xFF2E7D32)
            avg >= 3.5 -> Color(0xFF558B2F)
            avg >= 2.5 -> Color(0xFFF9A825)
            else -> Color(0xFFC62828)
        }
    } ?: MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = CircleShape,
        color = color.copy(alpha = 0.15f),
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.titleSmall,
            color = color,
        )
    }
}

private fun averageValue(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()

@Composable
private fun MarkDots(marks: List<MarkItem>) {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        marks.forEach { m ->
            Box(
                Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(markColor(m)),
            )
        }
    }
}
