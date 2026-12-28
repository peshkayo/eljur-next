package dev.eljurx.ui.home

import dev.eljurx.data.EljurRepository
import dev.eljurx.data.HomeworkDay
import dev.eljurx.data.Lesson
import dev.eljurx.data.ScheduleDay
import dev.eljurx.ui.homeworkKey
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val russian = Locale.forLanguageTag("ru")
internal val shortDate = DateTimeFormatter.ofPattern("d MMMM", russian)
internal fun LocalDate.key(): String = format(DateTimeFormatter.BASIC_ISO_DATE)

internal enum class Phase { BEFORE, LESSON, BREAK, FINISHED, FREE, UNKNOWN }

internal data class Bell(
    val phase: Phase,
    val lesson: Lesson? = null,
    val next: Lesson? = null,
    val seconds: Int? = null,
    val duration: Int? = null,
)

private data class Slot(val lesson: Lesson, val start: Int, val end: Int)

internal class SchoolDay(days: List<ScheduleDay>, today: LocalDate) {
    private val day = days.firstOrNull { EljurRepository.dateSortKey(it.date) == today.key() }
    val holiday = day?.holiday?.takeIf { it.isNotBlank() }
    private val lessons = day?.lessons.orEmpty()
    private val slots = lessons.mapNotNull { lesson ->
        val start = lesson.startTime?.seconds() ?: return@mapNotNull null
        val end = lesson.endTime?.seconds() ?: return@mapNotNull null
        if (start < end) Slot(lesson, start, end) else null
    }.sortedBy { it.start }

    val upcoming = days.mapNotNull { d ->
        val key = EljurRepository.dateSortKey(d.date) ?: return@mapNotNull null
        if (key <= today.key() || d.lessons.isEmpty() || !d.holiday.isNullOrBlank()) return@mapNotNull null
        val date = runCatching { LocalDate.parse(key, DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull()
            ?: return@mapNotNull null
        date to d.lessons.minBy { it.num }
    }.minByOrNull { it.first }

    fun at(time: LocalTime): Bell {
        if (holiday != null || lessons.isEmpty()) return Bell(Phase.FREE)
        val now = time.toSecondOfDay()
        val current = slots.firstOrNull { now >= it.start && now < it.end }
        val next = slots.firstOrNull { it.start > now }
        if (current != null) {
            return Bell(Phase.LESSON, current.lesson, next?.lesson, current.end - now, current.end - current.start)
        }
        // Не объявляем перемену или конец дня, если часть звонков неизвестна.
        if (slots.size != lessons.size) return Bell(Phase.UNKNOWN)
        if (next == null) return Bell(Phase.FINISHED)
        val last = slots.filter { it.end <= now }.maxOfOrNull { it.end }
        return if (last == null) Bell(Phase.BEFORE, next.lesson, seconds = next.start - now)
        else Bell(Phase.BREAK, next.lesson, seconds = next.start - now, duration = next.start - last)
    }

    private fun String.seconds() = runCatching { LocalTime.parse(this).toSecondOfDay() }.getOrNull()
}

internal fun countdown(seconds: Int): String = if (seconds >= 3600) {
    String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
} else {
    String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60)
}

internal data class HomeworkProgress(val completed: Int, val total: Int) {
    val fraction get() = if (total == 0) 0f else completed.toFloat() / total
}

internal fun HomeworkDay.progress(done: Set<String>) =
    HomeworkProgress(items.count { homeworkKey(date, it) in done }, items.size)

internal data class HomeworkDates(val options: List<LocalDate>, val selected: LocalDate)

internal fun homeworkDates(
    today: LocalDate,
    days: List<HomeworkDay>,
    finished: Boolean,
    chosen: String?,
): HomeworkDates {
    val dates = days.filter { it.items.isNotEmpty() }.map { it.date }.toSet()
    val tomorrow = today.plusDays(1)
    val next = (1L..14L).map { today.plusDays(it) }.firstOrNull { it.key() in dates }
    val options = listOf(today, next ?: tomorrow)
    val selected = options.find { it.key() == chosen }
        ?: if (next != null && (finished || today.key() !in dates)) next else today
    return HomeworkDates(options, selected)
}
