package dev.eljurx.notify

import dev.eljurx.data.EljurRepository.Changes
import dev.eljurx.data.EljurRepository.Snapshot
import dev.eljurx.data.Lesson
import dev.eljurx.data.MarkItem
import dev.eljurx.data.ScheduleDay
import dev.eljurx.data.Session
import dev.eljurx.data.SubjectMarks
import dev.eljurx.data.decodeSnapshot
import dev.eljurx.data.encodeSnapshot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalTime

class NotificationChangesTest {
    private val date = "20261228"
    private val until = "20270104"
    private val math = Lesson(1, "Математика", "Учитель", "101", "", "08:30", "09:15", emptyList(), false)
    private fun snapshot(vararg days: ScheduleDay, from: String = date, to: String = until) =
        Snapshot(emptySet(), emptySet(), lessonKeys(days.toList(), from, to),
            scheduleFrom = from, scheduleTo = to)
    private fun day(date: String, vararg lessons: Lesson) = ScheduleDay(date, "", null, lessons.toList())

    @Test fun duplicateMarksCountSeparatelyAndKeepLegacyKey() {
        val mark = MarkItem("5", date, "", false)
        fun keys(vararg m: MarkItem) = markKeys(listOf(SubjectMarks("Математика", 5.0, "5", m.toList())))
        val old = Snapshot(keys(mark), emptySet(), emptySet())
        val next = old.copy(marks = keys(mark, mark))
        assertEquals(setOf("Математика|20261228|5"), old.marks)
        assertEquals(setOf("Математика|20261228#2|5"), notificationChanges(Session(), old, next).marks)
        assertEquals(emptySet<String>(), notificationChanges(Session(), next, next).marks)
    }

    @Test fun detectsRoomTimeTeacherReplacementAndCancellation() {
        val before = snapshot(day(date, math))
        val changed = snapshot(day(date, math.copy(room = "202", startTime = "09:00", teacher = "Другой учитель")))
        val text = notificationChanges(Session(), before, changed).scheduleLessons.single()
        assertTrue(text.contains("каб. 101"))
        assertTrue(text.contains("каб. 202"))
        assertTrue(text.contains("08:30"))
        assertTrue(text.contains("09:00"))
        assertTrue(text.contains("Другой учитель"))
        assertTrue(notificationChanges(Session(), before, snapshot(day(date))).scheduleLessons.single().contains("Отменён"))
        assertTrue(notificationChanges(Session(), snapshot(day(date)), before).scheduleLessons.single().contains("Добавлен"))
        assertTrue(notificationChanges(Session(), before, before).scheduleLessons.isEmpty())
    }

    @Test fun movingWindowAndUpgradeDoNotInventScheduleChanges() {
        val old = snapshot(day(date, math), day("20270104", math))
        val new = snapshot(day("20270104", math), day("20270105", math), from = "20261229", to = "20270105")
        assertTrue(notificationChanges(Session(), old, new).scheduleLessons.isEmpty())
        val legacy = Snapshot(emptySet(), emptySet(), setOf("$date|1|Математика"))
        assertTrue(notificationChanges(Session(), legacy, old).scheduleLessons.isEmpty())
    }

    @Test fun quietQueueSurvivesRestartAndDeliversOnlyOnce() {
        val session = Session(quietHoursEnabled = true, notifyMessages = true)
        val before = snapshot(day(date, math)).copy(messages = emptySet())
        val during = snapshot(day(date, math.copy(room = "202"))).copy(
            marks = setOf("Математика|$date|5"), homework = setOf("ДЗ"), messages = setOf("m1"),
        )
        assertTrue(session.notificationsPaused(LocalTime.MIDNIGHT))
        val queued = pendingChanges(session, before.pending, notificationChanges(session, before, during))
        val restored = decodeSnapshot(Json.parseToJsonElement(encodeSnapshot(during.copy(pending = queued)).toString()).jsonObject)
        assertEquals(queued, restored.pending)
        assertFalse(session.notificationsPaused(LocalTime.of(8, 0)))
        val toDeliver = pendingChanges(session, restored.pending, notificationChanges(session, restored, during))
        assertEquals(queued, toDeliver)
        assertEquals(setOf("m1"), toDeliver.messages)
        val cleared = during.copy(pending = Changes())
        val next = pendingChanges(session, cleared.pending, notificationChanges(session, cleared, during))
        assertTrue(next.marks.isEmpty())
        assertTrue(next.homework.isEmpty())
        assertTrue(next.scheduleLessons.isEmpty())
        assertTrue(next.messages.orEmpty().isEmpty())
    }

    @Test fun disabledCategoriesDropPreviouslyQueuedEventsAndLegacyReads() {
        val old = decodeSnapshot(Json.parseToJsonElement("""{"marks":["old"],"homework":[],"schedule":[]}""").jsonObject)
        assertEquals(setOf("old"), old.marks)
        assertEquals(Changes(), old.pending)
        assertNull(old.scheduleFrom)
        val queued = Changes(setOf("5"), setOf("hw"), setOf("schedule"), setOf("message"))
        assertEquals(Changes(), pendingChanges(Session(notifyMarks = false, notifyHomework = false,
            notifySchedule = false, notifyMessages = false), queued, Changes()))
    }
}
