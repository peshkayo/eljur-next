package dev.eljurx.ui.home

import dev.eljurx.ui.theme.appHeroShape
import dev.eljurx.ui.theme.appCardBorder
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.eljurx.data.Lesson
import java.time.LocalDate

@Composable
internal fun LessonCard(day: SchoolDay, bell: Bell, today: LocalDate, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val lesson = bell.lesson
    val active = bell.phase == Phase.LESSON
    val label = when (bell.phase) {
        Phase.BEFORE -> "Первый урок"
        Phase.LESSON -> lesson?.num?.takeIf { it > 0 }?.let { "Сейчас · $it-й урок" } ?: "Сейчас"
        Phase.BREAK -> "Перемена · следующий урок"
        else -> "Расписание"
    }
    val title = when (bell.phase) {
        Phase.FINISHED -> "Уроки закончились"
        Phase.FREE -> day.holiday ?: "Сегодня без уроков"
        Phase.UNKNOWN -> "Нет времени звонков"
        else -> lesson?.name.orEmpty()
    }
    Surface(
        onClick = onOpen,
        shape = appHeroShape(),
        border = appCardBorder(),
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (lesson == null) Icons.Outlined.CalendarMonth else Icons.Outlined.Schedule,
                    null, Modifier.size(18.dp),
                )
                Text(label, Modifier.weight(1f).padding(start = 7.dp), style = MaterialTheme.typography.labelLarge)
                Icon(Icons.AutoMirrored.Filled.ArrowForward, "Открыть расписание", Modifier.size(19.dp))
            }
            Spacer(Modifier.height(12.dp))
            val largeText = LocalDensity.current.fontScale > 1.25f
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    if (lesson != null) {
                        Text("${lesson.startTime}–${lesson.endTime}", style = MaterialTheme.typography.bodyLarge)
                        if (lesson.room.isNotBlank()) {
                            Text(roomLabel(lesson.room), style = MaterialTheme.typography.bodyMedium)
                        }
                    } else if (bell.phase == Phase.UNKNOWN) {
                        Text("Время уроков не указано в дневнике", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (bell.seconds != null && !largeText) {
                    Spacer(Modifier.width(8.dp))
                    CountdownDial(bell.seconds, bell.duration, active)
                }
            }
            if (bell.seconds != null && largeText) {
                val until = if (active) "До звонка" else "До начала"
                Text("$until  ${countdown(bell.seconds)}", style = MaterialTheme.typography.titleMedium)
            }
            val next = when (bell.phase) {
                Phase.LESSON -> bell.next?.let { lessonSummary("Далее", it) }
                Phase.FREE, Phase.FINISHED -> day.upcoming?.let { (date, first) ->
                    lessonSummary(if (date == today.plusDays(1)) "Завтра" else date.format(shortDate), first)
                }
                else -> null
            }
            if (next != null) {
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = colors.onPrimaryContainer.copy(alpha = .14f))
                Text(next, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun roomLabel(room: String) = if (room.firstOrNull()?.isDigit() == true) "Каб.\u00a0$room" else room

private fun lessonSummary(prefix: String, lesson: Lesson) =
    listOfNotNull(prefix, lesson.startTime, lesson.name, lesson.room.takeIf { it.isNotBlank() }?.let(::roomLabel))
        .joinToString(" · ")

@Composable
private fun CountdownDial(seconds: Int, duration: Int?, active: Boolean) {
    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    val colors = MaterialTheme.colorScheme
    val accent = dialAccent(colors.primary, colors.primaryContainer, ink)
    val scale = LocalDensity.current.fontScale.coerceIn(1f, 1.25f)
    Box(Modifier.size(104.dp * scale), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val width = 5.dp.toPx()
            val radius = (size.minDimension - width) / 2
            drawCircle(ink.copy(alpha = .12f), radius, style = Stroke(width))
            if (duration != null) {
                drawArc(
                    accent, -90f, 360f * seconds / duration, false,
                    Offset(width / 2, width / 2), Size(2 * radius, 2 * radius),
                    style = Stroke(width, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                countdown(seconds),
                style = (if (seconds >= 3600) MaterialTheme.typography.titleMedium
                    else MaterialTheme.typography.headlineSmall).copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
            )
            Text(if (active) "до звонка" else "до начала", style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Draw the active arc in the ink color when the theme accent matches its backdrop. */
internal fun dialAccent(accent: Color, container: Color, ink: Color): Color {
    val a = accent.luminance()
    val b = container.luminance()
    val contrast = (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
    return if (contrast < 3f) ink else accent
}
