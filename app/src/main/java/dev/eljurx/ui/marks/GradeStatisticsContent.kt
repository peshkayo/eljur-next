package dev.eljurx.ui.marks

import dev.eljurx.ui.theme.appCardBorder
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.eljurx.data.SubjectMarks
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.format.DateTimeFormatter
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GradeStatisticsContent(subjects: List<SubjectMarks>) {
    if (subjects.isEmpty()) {
        Text(
            "За этот период оценок нет",
            Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    var chosenSubject by rememberSaveable { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    val subject = subjects.firstOrNull { it.name == chosenSubject }
        ?: subjects.firstOrNull { it.marks.isNotEmpty() } ?: subjects.first()
    val stats = remember(subject.marks) { GradeStatistics(subject.marks) }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item("subject") {
            ExposedDropdownMenuBox(expanded = menuOpen, onExpandedChange = { menuOpen = it }) {
                OutlinedTextField(
                    value = subject.name,
                    onValueChange = {},
                    modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                    readOnly = true,
                    label = { Text("Предмет") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(menuOpen) },
                )
                ExposedDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    subjects.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option.name) },
                            onClick = {
                                chosenSubject = option.name
                                menuOpen = false
                            },
                        )
                    }
                }
            }
        }
        item("history") {
            StatisticsCard("Средневзвешенный балл") {
                Text(
                    stats.average?.displayScore() ?: "—",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (stats.count == 0) {
                    Detail("За этот период нет числовых оценок по пятибалльной шкале.")
                } else if (stats.average == null) {
                    Detail("Для расчёта нужна хотя бы одна оценка с положительным весом.")
                }
                if (stats.history.isNotEmpty()) {
                    key(subject.name) { GradeHistory(stats.history) }
                }
            }
        }
        if (stats.count > 0) {
            item("distribution") {
                StatisticsCard("Распределение оценок") {
                    Text("Всего ${stats.count}", style = MaterialTheme.typography.bodyMedium)
                    for (grade in 5 downTo 1) {
                        val count = stats.distribution[grade] ?: 0
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(grade.toString(), style = MaterialTheme.typography.labelLarge)
                            LinearProgressIndicator(
                                progress = { count.toFloat() / stats.count },
                                modifier = Modifier.weight(1f),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                gapSize = 0.dp,
                                drawStopIndicator = {},
                            )
                            Text("$count шт.", Modifier.widthIn(min = 40.dp),
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        item("calculator") {
            key(subject.name) { GradeCalculator(stats) }
        }
    }
}

private val historyDateFormat = DateTimeFormatter.ofPattern("dd.MM.yyyy")
private val axisDateFormat = DateTimeFormatter.ofPattern("dd.MM")

@Composable
private fun GradeHistory(points: List<GradePoint>) {
    var selectedDate by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = points.indexOfFirst { it.date.toString() == selectedDate }
        .takeIf { it >= 0 } ?: points.lastIndex
    val first = points.first().date
    val last = points.last().date
    val daySpan = last.toEpochDay() - first.toEpochDay()
    val fractions = remember(points) {
        points.map { point ->
            if (daySpan == 0L) 0.5f else (point.date.toEpochDay() - first.toEpochDay()).toFloat() / daySpan
        }
    }
    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val pointColor = MaterialTheme.colorScheme.surfaceContainerLow

    Text("Динамика по датам", style = MaterialTheme.typography.titleSmall)
    Row(Modifier.fillMaxWidth().height(144.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.height(144.dp), verticalArrangement = Arrangement.SpaceBetween) {
            for (grade in 5 downTo 1) {
                Text("$grade", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Canvas(
            Modifier.weight(1f).height(144.dp).pointerInput(points) {
                detectTapGestures { tap ->
                    val inset = 6.dp.toPx()
                    val width = (size.width - 2 * inset).coerceAtLeast(1f)
                    val position = (tap.x - inset) / width
                    val nearest = fractions.indices.minBy { abs(fractions[it] - position) }
                    selectedDate = points[nearest].date.toString()
                }
            },
        ) {
            val inset = 6.dp.toPx()
            val width = (size.width - 2 * inset).coerceAtLeast(1f)
            val height = (size.height - 2 * inset).coerceAtLeast(1f)
            for (grade in 0..4) {
                val y = inset + height * grade / 4
                drawLine(gridColor, Offset(inset, y), Offset(inset + width, y), 1.dp.toPx())
            }
            val offsets = points.mapIndexed { index, point ->
                Offset(
                    inset + fractions[index] * width,
                    inset + (5f - point.average.toFloat()) / 4f * height,
                )
            }
            offsets.zipWithNext().forEach { (start, end) ->
                drawLine(lineColor, start, end, strokeWidth = 2.dp.toPx())
            }
            offsets.forEach { drawCircle(lineColor, radius = 2.dp.toPx(), center = it) }
            drawCircle(lineColor, radius = 6.dp.toPx(), center = offsets[selected])
            drawCircle(pointColor, radius = 3.dp.toPx(), center = offsets[selected])
        }
    }
    if (points.size > 1) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Detail(first.format(axisDateFormat))
            Detail(last.format(axisDateFormat))
        }
    }

    val point = points[selected]
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (points.size > 1) {
            IconButton(
                enabled = selected > 0,
                onClick = { selectedDate = points[selected - 1].date.toString() },
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Предыдущая дата")
            }
        }
        Text(
            "${point.date.format(historyDateFormat)} · ${point.average.displayScore()}",
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
        )
        if (points.size > 1) {
            IconButton(
                enabled = selected < points.lastIndex,
                onClick = { selectedDate = points[selected + 1].date.toString() },
            ) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Следующая дата")
            }
        }
    }
    if (points.size > 1) {
        val change = (points.last().average - points.first().average).setScale(2, RoundingMode.HALF_UP)
        val sign = if (change.signum() > 0) "+" else ""
        Detail("Изменение с первой даты · $sign${change.displayScore()}")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GradeCalculator(stats: GradeStatistics) {
    var nextGrade by rememberSaveable { mutableIntStateOf(5) }
    var weightInput by rememberSaveable { mutableStateOf("1") }
    var countInput by rememberSaveable { mutableStateOf("1") }
    var targetInput by rememberSaveable { mutableStateOf("4,5") }

    val weight = weightInput.decimalOrNull()?.takeIf { it.signum() > 0 }
    val count = countInput.toIntOrNull()?.takeIf { it > 0 }
    val target = targetInput.decimalOrNull()?.takeIf { it in BigDecimal.ONE..BigDecimal.valueOf(5L) }

    StatisticsCard("Калькулятор оценок") {
        Text("Будущая оценка", style = MaterialTheme.typography.bodyMedium)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            for (grade in 1..5) {
                SegmentedButton(
                    selected = nextGrade == grade,
                    onClick = { nextGrade = grade },
                    shape = SegmentedButtonDefaults.itemShape(grade - 1, 5),
                    icon = {},
                ) { Text("$grade") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = weightInput,
                onValueChange = { if (it.length <= 12) weightInput = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("Вес оценки") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = weight == null && weightInput.isNotEmpty(),
            )
            OutlinedTextField(
                value = countInput,
                onValueChange = { if (it.length <= 9 && it.all(Char::isDigit)) countInput = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("Количество") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = count == null && countInput.isNotEmpty(),
            )
        }
        if (weight != null && count != null) {
            Text("Прогноз среднего · ${stats.projectedAverage(nextGrade, weight, count).displayScore()}",
                style = MaterialTheme.typography.titleMedium)
        } else {
            Detail("Укажи вес больше нуля и целое количество оценок.")
        }
        OutlinedTextField(
            value = targetInput,
            onValueChange = { if (it.length <= 12) targetInput = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Желаемый средний балл") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            isError = target == null && targetInput.isNotEmpty(),
        )
        if (weight != null && target != null) {
            val needed = stats.gradesNeeded(nextGrade, weight, target)
            Text(
                when {
                    needed == null -> "С выбранной оценкой достичь цели не получится."
                    needed.signum() == 0 -> "Средний балл уже достиг цели."
                    else -> "Оценок «$nextGrade» с таким весом нужно $needed."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Detail("Цель проверяется по среднему без округления. Если вес текущей оценки не указан, используется 1.")
    }
}

@Composable
private fun StatisticsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        border = appCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Detail(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private val decimalInput = Regex("(?:[0-9]+(?:[.,][0-9]*)?|[.,][0-9]+)")

private fun String.decimalOrNull(): BigDecimal? =
    takeIf(decimalInput::matches)?.replace(',', '.')?.toBigDecimalOrNull()

private fun BigDecimal.displayScore(): String =
    setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',')
