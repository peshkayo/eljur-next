package dev.eljurx.data

import dev.eljurx.data.EljurRepository.Changes
import dev.eljurx.data.EljurRepository.Snapshot
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private fun JsonObject.strSet(key: String): Set<String> =
    (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }?.toSet().orEmpty()

private fun Set<String>.jsonArray() = JsonArray(map { JsonPrimitive(it) })

internal fun decodeSnapshot(o: JsonObject): Snapshot {
    val pending = o["pending"] as? JsonObject
    return Snapshot(
        marks = o.strSet("marks"),
        homework = o.strSet("homework"),
        scheduleLessons = o.strSet("schedule"),
        messages = o["messages"]?.let { o.strSet("messages") },
        scheduleFrom = o.str("scheduleFrom"),
        scheduleTo = o.str("scheduleTo"),
        pending = Changes(
            marks = pending?.strSet("marks").orEmpty(),
            homework = pending?.strSet("homework").orEmpty(),
            scheduleLessons = pending?.strSet("schedule").orEmpty(),
            messages = pending?.let { if ("messages" in it) it.strSet("messages") else null },
        ),
    )
}

internal fun encodeSnapshot(s: Snapshot): JsonObject = buildJsonObject {
    put("marks", s.marks.jsonArray())
    put("homework", s.homework.jsonArray())
    put("schedule", s.scheduleLessons.jsonArray())
    s.messages?.let { put("messages", it.jsonArray()) }
    s.scheduleFrom?.let { put("scheduleFrom", it) }
    s.scheduleTo?.let { put("scheduleTo", it) }
    put("pending", buildJsonObject {
        put("marks", s.pending.marks.jsonArray())
        put("homework", s.pending.homework.jsonArray())
        put("schedule", s.pending.scheduleLessons.jsonArray())
        s.pending.messages?.let { put("messages", it.jsonArray()) }
    })
}
