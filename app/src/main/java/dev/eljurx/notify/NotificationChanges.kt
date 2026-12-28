package dev.eljurx.notify

import dev.eljurx.data.EljurRepository.Changes
import dev.eljurx.data.EljurRepository.Snapshot
import dev.eljurx.data.ScheduleDay
import dev.eljurx.data.Session
import dev.eljurx.data.SubjectMarks
import dev.eljurx.data.EljurRepository
import java.time.LocalTime

// The first occurrence keeps the v1.0 key so upgrades do not announce every old mark.
internal fun markKeys(subjects: List<SubjectMarks>): Set<String> {
    val counts = mutableMapOf<Triple<String, String, String>, Int>()
    return subjects.flatMap { subject ->
        subject.marks.map { mark ->
            val key = Triple(subject.name, mark.date, mark.value)
            val count = (counts[key] ?: 0) + 1
            counts[key] = count
            val occurrence = if (count == 1) "" else "#$count"
            "${subject.name}|${mark.date}$occurrence|${mark.value}"
        }
    }.toSet()
}

internal fun lessonKeys(days: List<ScheduleDay>, from: String, to: String): Set<String> =
    days.filter { it.date in from..to }.flatMap { day ->
        day.lessons.map { lesson ->
            val details = listOfNotNull(
                lesson.name,
                lesson.room.takeIf { it.isNotBlank() }?.let { "каб. $it" },
                listOfNotNull(lesson.startTime, lesson.endTime).joinToString("–").takeIf { it.isNotBlank() },
                lesson.teacher.takeIf { it.isNotBlank() },
            ).joinToString(", ")
            "${day.date}|${lesson.num}|$details"
        }
    }.toSet()

private fun scheduleChanges(previous: Snapshot, next: Snapshot): Set<String> {
    // Первый sync после обновления формирует новый baseline без ложных замен.
    val from = maxOf(previous.scheduleFrom ?: return emptySet(), next.scheduleFrom ?: return emptySet())
    val to = minOf(previous.scheduleTo ?: return emptySet(), next.scheduleTo ?: return emptySet())
    if (from > to) return emptySet()
    // A subject/teacher can contain "|"; split only the date and lesson number.
    fun grouped(keys: Set<String>) = keys.filter { it.substringBefore('|') in from..to }
        .groupBy(
            { it.split('|', limit = 3).take(2).joinToString("|") },
            { it.split('|', limit = 3).getOrElse(2) { "" } },
        ).mapValues { (_, details) -> details.sorted() }
    val before = grouped(previous.scheduleLessons)
    val after = grouped(next.scheduleLessons)
    return (before.keys + after.keys).sorted().mapNotNull { key ->
        val old = before[key].orEmpty()
        val new = after[key].orEmpty()
        if (old == new) return@mapNotNull null
        val date = EljurRepository.fmtDate(key.substringBefore('|'))
        val header = "$date, урок ${key.substringAfter('|')}"
        val change = when {
            old.isEmpty() -> "Добавлен: ${new.joinToString(" / ")}"
            new.isEmpty() -> "Отменён: ${old.joinToString(" / ")}"
            else -> "${old.joinToString(" / ")} → ${new.joinToString(" / ")}"
        }
        "$header: $change"
    }.toSet()
}

internal fun notificationChanges(session: Session, previous: Snapshot, next: Snapshot) = Changes(
    marks = if (session.notifyMarks) next.marks - previous.marks else emptySet(),
    homework = if (session.notifyHomework) next.homework - previous.homework else emptySet(),
    scheduleLessons = if (session.notifySchedule) scheduleChanges(previous, next) else emptySet(),
    messages = if (session.notifyMessages && previous.messages != null) next.messages?.minus(previous.messages) else null,
)

internal fun pendingChanges(session: Session, old: Changes, fresh: Changes) = Changes(
    marks = if (session.notifyMarks) old.marks + fresh.marks else emptySet(),
    homework = if (session.notifyHomework) old.homework + fresh.homework else emptySet(),
    scheduleLessons = if (session.notifySchedule) old.scheduleLessons + fresh.scheduleLessons else emptySet(),
    messages = if (session.notifyMessages && (old.messages != null || fresh.messages != null))
        old.messages.orEmpty() + fresh.messages.orEmpty() else null,
)

internal fun Session.notificationsPaused(now: LocalTime) =
    quietHoursEnabled && quietHours.contains(now.hour * 60 + now.minute)
