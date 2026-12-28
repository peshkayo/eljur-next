package dev.eljurx.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val rangePattern = Regex("[0-9]{8}-[0-9]{8}")

internal fun rangeName(method: String, params: Map<String, String>): String? {
    if (method !in setOf("getschedule", "gethomework", "getmarks")) return null
    return params["days"]?.takeIf(rangePattern::matches)
}

// Prefer the newest response for each day, including days cleared by the school.
internal fun readRange(
    directory: File,
    range: String,
    student: String,
    method: String,
    read: (File) -> JsonObject?,
    requiredDay: String? = null,
    minModified: Long = 0,
): JsonObject? {
    val format = DateTimeFormatter.BASIC_ISO_DATE
    val start = LocalDate.parse(range.take(8), format)
    val end = LocalDate.parse(range.takeLast(8), format)
    if (end < start || end > start.plusYears(2)) return null
    val remaining = generateSequence(start) { it.plusDays(1) }.takeWhile { it <= end }
        .map { it.format(format) }.toMutableSet()
    val files = directory.listFiles().orEmpty().filter {
        val name = it.nameWithoutExtension
        rangePattern.matches(name) && name.take(8) <= range.takeLast(8) &&
            name.takeLast(8) >= range.take(8) && it.lastModified() >= minModified
    }.sortedByDescending { it.lastModified() }
    val days = mutableMapOf<String, JsonElement>()
    val marks = mutableMapOf<String, MutableList<JsonObject>>()
    for (file in files) {
        val name = file.nameWithoutExtension
        val dates = remaining.filterTo(mutableSetOf()) { it in name.take(8)..name.takeLast(8) }
        if (dates.isEmpty()) continue
        val result = read(file) ?: continue
        val record = try {
            studentRecord(result, student)
        } catch (_: ApiException) {
            null
        } ?: continue
        if (method == "getmarks") {
            val lessons = record.arr("lessons") ?: continue
            for (lesson in lessons.filterIsInstance<JsonObject>()) {
                val subject = lesson.str("name") ?: continue
                val values = lesson.objs("marks").filter { EljurRepository.dateSortKey(it.str("date")) in dates }
                if (values.isNotEmpty()) marks.getOrPut(subject) { mutableListOf() }.addAll(values)
            }
        } else {
            val entries = record.obj("days") ?: continue
            for ((key, value) in entries) {
                val date = EljurRepository.dateSortKey(key) ?: continue
                if (date in dates) days[date] = value
            }
        }
        remaining.removeAll(dates)
        if (remaining.isEmpty()) break
    }
    if (remaining.isNotEmpty()) {
        if (requiredDay == null || requiredDay in remaining) return null
        if (requiredDay !in range.take(8)..range.takeLast(8)) return null
    }
    val record = buildJsonObject {
        if (method == "getmarks") {
            put("lessons", JsonArray(marks.map { (subject, values) ->
                buildJsonObject {
                    put("name", JsonPrimitive(subject))
                    put("marks", JsonArray(values))
                }
            }))
        } else put("days", JsonObject(days))
    }
    return buildJsonObject { put("students", JsonObject(mapOf(student to record))) }
}
