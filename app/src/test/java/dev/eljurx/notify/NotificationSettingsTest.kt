package dev.eljurx.notify

import dev.eljurx.data.EljurRepository.Snapshot
import dev.eljurx.data.EljurRepository.Changes
import dev.eljurx.data.QuietHours
import dev.eljurx.data.Session
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationSettingsTest {
    @Test
    fun quietHoursCrossMidnightAndEndAtTheSelectedMinute() {
        val session = Session(quietHoursEnabled = true)
        assertFalse(session.notificationsPaused(LocalTime.of(21, 59)))
        assertTrue(session.notificationsPaused(LocalTime.of(22, 0)))
        assertTrue(session.notificationsPaused(LocalTime.MIDNIGHT))
        assertTrue(session.notificationsPaused(LocalTime.of(6, 59)))
        assertFalse(session.notificationsPaused(LocalTime.of(7, 0)))
        assertFalse(session.copy(quietHoursEnabled = false).notificationsPaused(LocalTime.MIDNIGHT))
    }

    @Test
    fun acceptsDaytimeQuietHoursAndAnEmptyTimeRange() {
        val hours = QuietHours(9 * 60, 12 * 60)
        assertFalse(hours.contains(8 * 60))
        assertTrue(hours.contains(9 * 60))
        assertFalse(hours.contains(12 * 60))
        assertFalse(QuietHours(0, 0).contains(0))
    }

    @Test
    fun scheduleAndMessagesHaveIndependentSettingsAndInboxNeedsABaseline() {
        val before = Snapshot(emptySet(), emptySet(), emptySet(), scheduleFrom = "20261228", scheduleTo = "20270104")
        val next = before.copy(marks = setOf("5"), homework = setOf("hw"), scheduleLessons = setOf("20261228|1|Математика"), messages = setOf("old", "new"))
        val session = Session(
            notifyMarks = false, notifyHomework = false, notifySchedule = true, notifyMessages = true,
        )
        assertEquals(Changes(scheduleLessons = setOf("28.12.2026, урок 1: Добавлен: Математика")), notificationChanges(session, before, next))
        assertEquals(
            setOf("new"),
            notificationChanges(session, before.copy(messages = setOf("old")), next).messages,
        )
        val updated = notificationChanges(
            session.copy(notifySchedule = false, notifyMessages = false),
            before.copy(messages = emptySet()), next,
        )
        assertTrue(updated.scheduleLessons.isEmpty())
        assertNull(updated.messages)
    }
}
