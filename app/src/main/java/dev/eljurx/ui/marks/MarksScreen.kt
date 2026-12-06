package dev.eljurx.ui.marks

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import dev.eljurx.data.MarkItem
import dev.eljurx.data.SubjectMarks
import dev.eljurx.data.FinalAssessment
import dev.eljurx.ui.LoadableContent
import dev.eljurx.ui.MarkDebtsCard
import dev.eljurx.ui.displayAverage
import dev.eljurx.ui.loadData

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarksScreen() {
    val app = LocalContext.current.applicationContext as EljurApp
    val repo = app.repository
    val (periodState, _) = loadData { repo.currentPeriod() }
    val currentPeriod = (periodState as? dev.eljurx.ui.Loadable.Ok<*>)?.value as? dev.eljurx.data.Period

    val (state, reload) = loadData(currentPeriod?.name) { repo.marks(currentPeriod) }
    val (finalsState, _) = loadData { repo.finalAssessments() }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Оценки") })
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            currentPeriod?.let {
                Text(
                    it.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            LoadableContent(state, reload) { subjects ->
                // ДЛГ-долги по всем предметам, отсортированные по сроку исправления
                val dlgs = subjects.flatMap { s ->
                    s.marks.filter { it.isDebt }.map { s.name to it }
                }.sortedBy {
                    EljurRepository.dateSortKey(it.second.fixUntil) ?: "99999999"
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (dlgs.isNotEmpty()) {
                        item { MarkDebtsCard(dlgs) }
                    }
                    items(subjects) { s -> SubjectCard(s) }
                    item {
                        LoadableContent(finalsState, { }) { finals ->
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

@Composable
private fun SubjectCard(s: SubjectMarks) {
    var expanded by remember { mutableStateOf(false) }
    Card(
        Modifier.fillMaxWidth().clickable { expanded = !expanded },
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
                        Box(
                            Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(markColor(m)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(m.value, color = Color.White,
                                style = MaterialTheme.typography.labelSmall)
                        }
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

private fun markColor(m: MarkItem): Color {
    if (m.isDebt) return Color(0xFFD32F2F)
    if (m.absent) return Color(0xFF9E9E9E)
    // value может быть "5", "5-", "4+" и т.п. — берём первую цифру
    return when (m.value.firstOrNull { it.isDigit() }) {
        '5' -> Color(0xFF43A047)
        '4' -> Color(0xFF7CB342)
        '3' -> Color(0xFFFFA726)
        '2' -> Color(0xFFEF5350)
        '1' -> Color(0xFFEF5350)
        else -> Color(0xFF90A4AE)
    }
}
