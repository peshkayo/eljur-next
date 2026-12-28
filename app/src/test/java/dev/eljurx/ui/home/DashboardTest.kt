package dev.eljurx.ui.home

import dev.eljurx.data.*
import dev.eljurx.ui.homeworkKey
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class DashboardTest {
    private val today = LocalDate.of(2026, 12, 31)
    private val math = Lesson(1, "Алгебра", "", "101", "", "08:30", "09:10", emptyList(), false)
    private val physics = math.copy(num = 2, name = "Физика", startTime = "09:20", endTime = "10:00")
    private val schedule = ScheduleDay(today.key(), "", null, listOf(physics, math))
    private val day = SchoolDay(listOf(schedule), today)
    private fun at(time: String) = day.at(LocalTime.parse(time))

    @Test fun countdownBeforeClass() {
        assertEquals(Bell(Phase.BEFORE, math, seconds = 3601), at("07:29:59"))
        assertEquals("1:00:01", countdown(3601))
        assertEquals("00:01", countdown(1))
    }

    @Test fun lessonBoundariesAndBreak() {
        assertEquals(Bell(Phase.LESSON, math, physics, 2400, 2400), at("08:30"))
        assertEquals(1, at("09:09:59").seconds)
        assertEquals(Bell(Phase.BREAK, physics, seconds = 600, duration = 600), at("09:10"))
        assertEquals(1, at("09:19:59").seconds)
        assertEquals(physics, at("09:20").lesson)
        assertEquals(Phase.FINISHED, at("10:00").phase)
    }

    @Test fun skipsFreeDaysAndFindsNextLesson() {
        val later = today.plusDays(3)
        val future = schedule.copy(date = later.key(), lessons = listOf(math))
        val free = SchoolDay(listOf(future), today)
        assertEquals(Phase.FREE, free.at(LocalTime.NOON).phase)
        assertEquals(later to math, free.upcoming)
        assertNull(free.at(LocalTime.NOON).seconds)
    }

    @Test fun incompleteRingsNeverInventEndOfSchool() {
        for (time in listOf(null, "25:00", "08:00")) {
            val incomplete = schedule.copy(lessons = listOf(math, physics.copy(endTime = time)))
            val partial = SchoolDay(listOf(incomplete), today)
            assertEquals(Phase.LESSON, partial.at(LocalTime.of(9, 0)).phase)
            assertEquals(Phase.UNKNOWN, partial.at(LocalTime.NOON).phase)
        }
    }

    @Test fun homeworkIsScopedByDueDate() {
        val task = HomeworkItem("История", "§ 3", false, id = "1")
        val next = today.plusDays(4)
        val hw = HomeworkDay(next.key(), "", listOf(task, task.copy(id = "2")))
        assertEquals(listOf(today, next), homeworkDates(today, listOf(hw), false, null).options)
        val done = setOf(homeworkKey(next.key(), task), homeworkKey(today.key(), task.copy(id = "2")))
        assertEquals(HomeworkProgress(1, 2), hw.progress(done))
        assertEquals(0.5f, hw.progress(done).fraction, 0f)
        assertEquals(1f, hw.progress(done + homeworkKey(next.key(), task.copy(id = "2"))).fraction, 0f)
        assertEquals(0f, hw.copy(items = emptyList()).progress(done).fraction, 0f)
    }

    @Test fun afterSchoolPrefersUpcomingWorkButKeepsExplicitChoice() {
        val task = HomeworkItem("Математика", "№ 1", false)
        val now = HomeworkDay(today.key(), "", listOf(task))
        val next = today.plusDays(3)
        val future = now.copy(date = next.key())
        val days = listOf(now, future)
        assertEquals(today, homeworkDates(today, days, false, null).selected)
        assertEquals(next, homeworkDates(today, days, true, null).selected)
        assertEquals(today, homeworkDates(today, days, true, today.key()).selected)
        assertEquals(next, homeworkDates(today, listOf(future), false, null).selected)
        assertEquals(today, homeworkDates(today, listOf(now), true, null).selected)
    }
}
