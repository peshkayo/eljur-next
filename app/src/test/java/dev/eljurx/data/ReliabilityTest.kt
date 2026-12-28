package dev.eljurx.data

import dev.eljurx.data.EljurRepository.Snapshot
import dev.eljurx.data.EljurRepository.Changes
import dev.eljurx.notify.notificationChanges
import dev.eljurx.ui.homework.dueDate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class ReliabilityTest {
    @get:Rule val folder = TemporaryFolder()
    private val cache by lazy { ResponseCache(folder.root) }
    private fun json(raw: String) = Json.parseToJsonElement(raw).jsonObject
    private val first = json("""{"name":"first"}""")
    private val second = json("""{"name":"second"}""")

    @Test fun isolatedAccountsAndLogout() = runBlocking {
        cache.get("a", "getrules", emptyMap(), false, { true }) { first }
        assertEquals(second, cache.get("b", "getrules", emptyMap(), false, { true }) { second })
        cache.clear("a")
        assertFalse(folder.root.resolve("a").exists())
        assertEquals(second, cache.get("b", "getrules", emptyMap(), false, { true }) { error("miss") })
    }

    @Test fun lateResponseCannotRecreateAccount() = runBlocking {
        var active = true
        val result = runCatching {
            cache.get("a", "getrules", emptyMap(), false, { active }) {
                active = false
                cache.clear("a")
                first
            }
        }
        assertTrue(result.isFailure)
        assertFalse(folder.root.resolve("a").exists())
    }

    @Test fun refreshPreservesOfflineCopyAndPropagatesApiErrors() = runBlocking {
        suspend fun request(force: Boolean, load: suspend () -> kotlinx.serialization.json.JsonObject) =
            cache.get("a", "getmarks", emptyMap(), force, { true }, fetch = load)
        request(false) { first }
        assertTrue(runCatching { request(true) { throw IOException() } }.isFailure)
        folder.root.walk().filter { it.extension == "json" }.forEach { it.setLastModified(1) }
        assertEquals(first, request(false) { throw IOException() })
        assertTrue(runCatching { request(false) { throw ApiException("expired") } }.exceptionOrNull() is ApiException)
        assertEquals(second, request(true) { second })
        assertEquals(second, request(false) { error("miss") })
    }

    @Test fun concurrentReadsShareSuccessfulFetch() = runBlocking {
        val calls = AtomicInteger()
        List(8) {
            async {
                cache.get("a", "getmarks", emptyMap(), false, { true }) {
                    calls.incrementAndGet()
                    delay(20)
                    first
                }
            }
        }.awaitAll()
        assertEquals(1, calls.get())
    }

    @Test fun datesAndExistingFlagsSurviveYearAndLeapBoundaries() {
        assertEquals("20270101|Math|id", migrateHomeworkKey("20261231|Math|id"))
        assertEquals("20240229|Math|a|b", migrateHomeworkKey("20240228|Math|a|b"))
        assertEquals("20261231", dueDate("20261231", false))
        assertEquals("20270101", dueDate("20261231", true))
    }

    @Test fun familyUsesSelectedStudentAcrossResponseShapes() {
        val rules = json("""{"relations":{"students":{"a":{"title":"A"},"b":{"title":"B","class":"7"}}}}""")
        assertEquals(listOf("a", "b"), parseStudents(rules).map { it.id })
        assertEquals("7", parseProfile(rules, "b").klass)
        val hw = json("""{"students":{"a":{"days":{}},"b":{"days":{"20261231":{"items":[]}}}}}""")
        assertEquals("20261231", parseHomeworkDays(hw, "b").single().date)
        assertTrue(parseHomeworkDays(hw, "a").isEmpty())
        assertThrows(ApiException::class.java) { parseHomeworkDays(hw, "c") }
        val periods = json("""{"students":[{"id":"a","periods":[]},{"id":"b","periods":[{"name":"P"}]}]}""")
        assertEquals("P", parsePeriods(periods, "b").single().name)
    }

    @Test fun paginationHandlesMissingTotals() {
        assertTrue(hasNextPage(1, 50, 51))
        assertFalse(hasNextPage(2, 1, 51))
        assertTrue(hasNextPage(2, 50, -1))
        assertFalse(hasNextPage(3, 0, -1))
        assertFalse(hasNextPage(1, 50, 50))
    }

    @Test fun mutedSyncStillAdvancesBaseline() {
        val empty = Snapshot(emptySet(), emptySet(), emptySet())
        val next = Snapshot(setOf("5"), setOf("hw"), setOf("math"))
        val muted = Session(notifyMarks = false, notifyHomework = false)
        assertEquals(Changes(), notificationChanges(muted, empty, next))
        assertEquals(Changes(), notificationChanges(Session(), next, next))
        assertEquals(Changes(homework = setOf("hw")), notificationChanges(Session(notifyMarks = false), empty, next))
    }

    @Test fun ambiguousFamilyResponseDoesNotShowAnotherChild() {
        val anonymous = json("""{"students":[{"days":{"20261231":{"items":[]}}}]}""")
        assertThrows(ApiException::class.java) { parseHomeworkDays(anonymous, "b") }
        assertEquals("20261231", parseHomeworkDays(anonymous).single().date)
    }

    @Test fun refreshingOneRangeKeepsOtherRangesAvailableOffline() = runBlocking {
        suspend fun load(days: String, force: Boolean, response: () -> kotlinx.serialization.json.JsonObject) =
            cache.get("a", "getschedule", mapOf("days" to days), force, { true }) { response() }
        load("week", false) { first }
        folder.root.walk().filter { it.extension == "json" }.forEach { it.setLastModified(1) }
        load("today", true) { second }
        assertEquals(first, load("week", false) { throw IOException() })
        assertEquals(second, load("week", false) { second })
    }
}
