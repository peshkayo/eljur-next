package dev.eljurx.data

import java.io.IOException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OfflineTest {
    @get:Rule val folder = TemporaryFolder()
    private var online = true
    private val root by lazy { folder.root.resolve("diary") }
    private val cache by lazy { ResponseCache(root, connected = { online }) }
    private fun json(text: String) = Json.parseToJsonElement(text).jsonObject

    private suspend fun days(range: String, response: String? = null, student: String = "a",
                             requiredDay: String? = null): JsonObject =
        cache.get("account", "gethomework", mapOf("days" to range), response != null, { true },
            student = student, requiredDay = requiredDay) {
            json(response ?: error("Unexpected network request"))
        }

    @Test fun combinesAdjacentRangesAndChecksCoverage() = runBlocking {
        days("20261228-20261231", """{"students":{"a":{"days":{"20261231":{"title":"A"}}}}}""")
        days("20270101-20270103", """{"students":{"a":{"days":{"20270101":{"title":"B"}}}}}""")
        online = false
        assertEquals(listOf("A", "B"), parseHomeworkDays(days("20261230-20270102"), "a").map { it.title })
        assertTrue(runCatching { days("20261227-20270102") }.exceptionOrNull() is OfflineMiss)
        assertEquals(2, parseHomeworkDays(days("20261227-20270102", requiredDay = "20270101"), "a").size)
        assertTrue(runCatching { days("20261227-20270102", requiredDay = "20261227") }.isFailure)
    }

    @Test fun newerEmptyDayReplacesOldHomeworkAndKeepsSiblingsSeparate() = runBlocking {
        days("20260901-20260907", """{"students":{"a":{"days":{"20260901":{},"20260902":{}}},"b":{"days":{"20260903":{}}}}}""")
        root.walk().filter { it.extension == "json" }.forEach { it.setLastModified(1) }
        days("20260902-20260902", """{"students":{"a":{"days":{}},"b":{"days":{}}}}""")
        online = false
        assertEquals("20260901", parseHomeworkDays(days("20260901-20260907"), "a").single().date)
        assertEquals("20260903", parseHomeworkDays(days("20260901-20260905", student = "b"), "b").single().date)
        assertTrue(runCatching { days("20260901-20260905", student = "c") }.isFailure)
    }

    @Test fun periodProvidesWeeklyMarksWithoutLosingWeights() = runBlocking {
        cache.get("account", "getmarks", mapOf("days" to "20260901-20261130"), true, { true }) {
            json("""{"students":[{"id":"a","lessons":[{"name":"Физика","average":"4.5","marks":[
                {"date":"02.09.2026","value":"5","weight_float":"1.5"},{"date":"20261002","value":"4"}
            ]}]}]}""")
        }
        online = false
        val week = cache.get("account", "getmarks", mapOf("days" to "20260901-20260907"), false,
            { true }, student = "a") { error("network") }
        val subject = parseMarks(week, "a").single()
        assertEquals(1.5, subject.marks.single().weight)
        assertTrue(subject.averageText.isEmpty())
    }

    @Test fun migratesLegacyMessagesAndClearsOnLogout() = runBlocking {
        val legacy = folder.newFolder("legacy")
        val saved = json("""{"message":{"id":"1","text":"Текст"}}""")
        val params = mapOf("id" to "1")
        ResponseCache(legacy).get("a", "getmessageinfo", params, false, { true }) { saved }
        val upgraded = ResponseCache(root, legacy) { false }
        assertEquals(saved, upgraded.get("a", "getmessageinfo", params, false, { true }) { error("network") })
        assertFalse(legacy.resolve("a").exists())
        upgraded.clear("a")
        assertFalse(root.resolve("a").exists())
    }

    @Test fun savedValueIsPublishedBeforeRefreshAndNotFetchedAgainWhenFresh() = runBlocking {
        var calls = 0
        suspend fun request() = cache.get("account", "getperiods", emptyMap(), false, { true }) {
            json("""{"version":${++calls}}""")
        }
        request()
        root.walk().filter { it.extension == "json" }.forEach { it.setLastModified(1) }
        val versions = mutableListOf<String?>()
        repeat(2) { loadSavedFirst({ request() }) { versions.add(it.str("version")) } }
        assertEquals(listOf("1", "2", "2"), versions)
        assertEquals(2, calls)
    }

    @Test fun offlineRefreshCannotReportSuccessOrRemoveTheSavedCopy() = runBlocking {
        val range = "20260201-20260207"
        val data = days(range, """{"students":{"a":{"days":{}}}}""")
        online = false
        assertTrue(runCatching { days(range, "{}") }.exceptionOrNull() is IOException)
        assertEquals(data, days(range))
    }
}
