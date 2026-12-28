package dev.eljurx.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

// ---------- helpers ----------

internal fun JsonElement?.str(): String? =
    (this as? JsonPrimitive)?.contentOrNull?.takeIf { it != "null" }

internal fun JsonObject.str(key: String): String? = this[key].str()
internal fun JsonObject.num(key: String): Double? =
    (this[key] as? JsonPrimitive)?.doubleOrNull
internal fun JsonObject.dbl(key: String): Double? =
    (this[key] as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()
internal fun JsonObject.bool(key: String): Boolean =
    (this[key] as? JsonPrimitive)?.booleanOrNull ?: false
internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
internal fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray
internal fun JsonObject.objs(key: String): List<JsonObject> =
    arr(key)?.mapNotNull { it as? JsonObject } ?: emptyList()

data class Student(val id: String, val label: String)

private fun JsonObject.studentRecords(): List<Pair<String, JsonObject>> {
    val entries = when (val students = get("students")) {
        is JsonObject -> students.entries.map { it.key to it.value }
        is JsonArray -> students.mapIndexed { i, item -> "@$i" to item }
        else -> emptyList()
    }
    return entries.mapNotNull { (key, value) ->
        val record = value as? JsonObject ?: return@mapNotNull null
        (record.str("student_id") ?: record.str("id") ?: key) to record
    }
}

fun parseStudents(rules: JsonObject): List<Student> =
    (rules.obj("relations") ?: rules).studentRecords().map { (id, record) ->
        val fullName = listOfNotNull(record.str("lastname"), record.str("firstname")).joinToString(" ")
        Student(id, record.str("title") ?: record.str("name") ?: fullName.ifBlank { "Ученик $id" })
    }

internal fun studentRecord(result: JsonObject, studentId: String): JsonObject? {
    val records = result.studentRecords()
    if (studentId.isBlank() || records.isEmpty()) return records.firstOrNull()?.second
    return records.firstOrNull { it.first == studentId }?.second
        ?: throw ApiException("Нет данных выбранного ученика. Обновите профиль в настройках.")
}

// ---------- models ----------

data class Profile(
    val userId: String,
    val title: String,
    val firstName: String,
    val lastName: String,
    val email: String,
    val city: String,
    val school: String,
    val klass: String,
)

data class Period(
    val name: String,
    val title: String,
    val start: String,
    val end: String,
)

data class Lesson(
    val num: Int,
    val name: String,
    val teacher: String,
    val room: String,
    val topic: String,
    val startTime: String?,
    val endTime: String?,
    val homework: List<String>,
    val isControl: Boolean,
)

data class ScheduleDay(
    val date: String,       // yyyyMMdd
    val title: String,      // "Понедельник, 1 сентября"
    val holiday: String?,
    val lessons: List<Lesson>,
)

data class HomeworkFile(
    val name: String,
    val url: String,
)

data class HomeworkItem(
    val subject: String,
    val text: String,
    val individual: Boolean,
    val files: List<HomeworkFile> = emptyList(),
    val id: String = "",
    val timeMinutes: Int? = null,   // примерное время выполнения, мин
)

data class HomeworkDay(
    val date: String,
    val title: String,
    val items: List<HomeworkItem>,
)

data class MarkItem(
    val value: String,
    val date: String,
    val comment: String,
    val absent: Boolean,
    val isDebt: Boolean = false,       // ДЛГ — долг, можно исправить
    val fixUntil: String? = null,      // «исправить до» — дедлайн
    val weight: Double? = null,        // коэффициент веса оценки (weight/weight_float)
)

data class SubjectMarks(
    val name: String,
    val average: Double?,
    val averageText: String,
    val marks: List<MarkItem>,
)

data class FinalAssessment(
    val subject: String,
    val value: String,
    val period: String,
    val comment: String,
)

data class MessagePreview(
    val id: String,
    val date: String,
    val subject: String,
    val shortText: String,
    val unread: Boolean,
    val sender: String,
    val withFiles: Boolean,
)

data class Message(
    val id: String,
    val date: String,
    val subject: String,
    val text: String,
    val sender: String,
    val recipients: List<String>,
    val files: List<Pair<String, String>>, // filename -> url
)

internal fun stripHtml(s: String): String =
    s.replace(Regex("<br\\s*/?>"), "\n")
        .replace(Regex("</p>"), "\n\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .trim()

// ---------- parsers ----------

fun parseProfile(result: JsonObject, studentId: String = ""): Profile {
    val rel = result.obj("relations")
    val student = rel?.let { studentRecord(it, studentId) }
    val school = rel?.arr("schools")?.firstOrNull() as? JsonObject
    return Profile(
        userId = result.str("name") ?: result.str("id") ?: "",
        title = result.str("title") ?: "",
        firstName = result.str("firstname") ?: "",
        lastName = result.str("lastname") ?: "",
        email = result.str("email") ?: "",
        city = result.str("city") ?: "",
        school = school?.str("title") ?: "",
        klass = student?.str("class") ?: "",
    )
}

fun parsePeriods(result: JsonObject, studentId: String = ""): List<Period> {
    // result может быть {students:[{periods:[...]}]} или {periods:[...]}
    val arr = studentRecord(result, studentId)?.arr("periods") ?: result.arr("periods") ?: return emptyList()
    return arr.mapNotNull { el ->
        val o = el as? JsonObject ?: return@mapNotNull null
        Period(
            name = o.str("name") ?: "",
            title = o.str("title") ?: o.str("fullname") ?: "",
            start = o.str("start") ?: "",
            end = o.str("end") ?: "",
        )
    }
}

fun parseScheduleDays(result: JsonObject, studentId: String = ""): List<ScheduleDay> {
    val record = studentRecord(result, studentId) ?: return emptyList()
    val days = record.obj("days") ?: return emptyList()
    return days.map { (dateKey, dayEl) ->
        val day = dayEl as? JsonObject ?: return@map ScheduleDay(dateKey, "", null, emptyList())
        val items = day.obj("items")
        val lessons = mutableListOf<Lesson>()
        // items — record<num, Lesson>; items_extday — массив дополнительных уроков
        val itemList: List<JsonObject> = if (items != null) {
            items.values.mapNotNull { it as? JsonObject }
        } else {
            day.arr("items_extday")?.mapNotNull { it as? JsonObject } ?: emptyList()
        }
        for (item in itemList) {
            val hwObj = item.obj("homework")
            val hw = when (hwObj) {
                is JsonObject -> hwObj.values.mapNotNull {
                    (it as? JsonObject)?.str("value")
                }
                else -> item.arr("homework")?.mapNotNull {
                    (it as? JsonObject)?.str("value")
                } ?: emptyList()
            }
            lessons += Lesson(
                num = item.num("num")?.toInt() ?: 0,
                name = item.str("name") ?: "",
                teacher = item.str("teacher") ?: "",
                room = item.str("room") ?: "",
                topic = item.str("topic") ?: "",
                startTime = normTime(item.str("starttime") ?: item.str("start_time")),
                endTime = normTime(item.str("endtime") ?: item.str("end_time")),
                homework = hw.filter { it.isNotBlank() },
                isControl = item.bool("is_control"),
            )
        }
        lessons.sortBy { it.num }
        ScheduleDay(
            date = dateKey,
            title = day.str("title") ?: "",
            holiday = day.str("holiday_name"),
            lessons = lessons,
        )
    }.sortedBy { it.date }
}

/** "08:30:00" / "8:30" -> "08:30"; мусор -> null. */
private fun normTime(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val m = Regex("""(\d{1,2}):(\d{2})""").find(raw.trim()) ?: return null
    return "%02d:%s".format(m.groupValues[1].toInt(), m.groupValues[2])
}

fun parseHomeworkDays(result: JsonObject, studentId: String = ""): List<HomeworkDay> {
    val record = studentRecord(result, studentId) ?: return emptyList()
    val days = record.obj("days") ?: return emptyList()
    return days.map { (dateKey, dayEl) ->
        val day = dayEl as? JsonObject ?: return@map HomeworkDay(dateKey, "", emptyList())
        val itemsObj = day.obj("items")
        val items = mutableListOf<HomeworkItem>()
        if (itemsObj != null) {
            for ((subject, subEl) in itemsObj) {
                val sub = subEl as? JsonObject ?: continue
                val files = parseHomeworkFiles(sub)
                val hw = sub.obj("homework")
                if (hw != null) {
                    for (hwEl in hw.values) {
                        val h = hwEl as? JsonObject ?: continue
                        val text = h.str("value") ?: continue
                        items += HomeworkItem(
                            subject = sub.str("name") ?: subject,
                            text = text,
                            individual = h.bool("individual"),
                            files = files,
                            id = h.str("id") ?: "",
                            timeMinutes = h.str("time")?.toIntOrNull()
                                ?: h.num("time")?.toInt(),
                        )
                    }
                }
            }
        } else {
            // items может быть массивом LessonExtraItem-подобных записей
            day.arr("items")?.forEach { el ->
                val o = el as? JsonObject ?: return@forEach
                val files = parseHomeworkFiles(o)
                val hwArr = o.arr("homework") ?: return@forEach
                for (hEl in hwArr) {
                    val h = hEl as? JsonObject ?: continue
                    items += HomeworkItem(
                        subject = o.str("name") ?: "",
                        text = h.str("value") ?: continue,
                        individual = h.bool("individual"),
                        files = files,
                        id = h.str("id") ?: "",
                        timeMinutes = h.str("time")?.toIntOrNull()
                            ?: h.num("time")?.toInt(),
                    )
                }
            }
        }
        HomeworkDay(dateKey, day.str("title") ?: "", items)
    }.sortedBy { it.date }
}

private val DEBT_DATE_KEYS = listOf(
    "fix_date", "fixuntil", "fix_until", "correct_until", "correctuntil",
    "until", "deadline", "do_date", "ispravlenie_do",
)

private val COMMENT_TEXT_KEYS = listOf("text", "comment", "value", "title")

/** Текст комментария: строка, объект с текстовым полем или массив таких значений. */
private fun commentText(el: JsonElement?): String = when (el) {
    is JsonPrimitive -> el.contentOrNull?.takeIf { it != "null" }?.trim() ?: ""
    is JsonObject -> COMMENT_TEXT_KEYS
        .firstNotNullOfOrNull { commentText(el[it]).takeIf(String::isNotBlank) } ?: ""
    is JsonArray -> el.map { commentText(it) }
        .filter { it.isNotBlank() }
        .joinToString("\n")
    else -> ""
}

private val DATE_IN_TEXT = Regex("""\d{2}[.\-/]\d{2}[.\-/]\d{2,4}|\d{4}-\d{2}-\d{2}|\d{8}""")

/** Первая дата в свободном тексте (для «исправить до …» из комментария). */
private fun extractFirstDate(text: String): String? =
    DATE_IN_TEXT.find(text)?.value

/** Прикреплённые файлы лежат на уровне предмета: items[subject].files[] */
private fun parseHomeworkFiles(subject: JsonObject): List<HomeworkFile> {
    val arr = subject.arr("files") ?: subject.arr("attachments") ?: return emptyList()
    return arr.mapNotNull { el ->
        when (el) {
            is JsonObject -> {
                val url = el.str("link")?.takeIf { it.isNotBlank() }
                    ?: el.str("url")?.takeIf { it.isNotBlank() }
                    ?: el.str("file")?.takeIf { it.isNotBlank() }
                    ?: el.str("src")?.takeIf { it.isNotBlank() }
                    ?: return@mapNotNull null
                val name = el.str("filename") ?: el.str("name")
                    ?: url.substringAfterLast('/').ifBlank { "file" }
                HomeworkFile(name, url)
            }
            is JsonPrimitive -> {
                val url = el.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                HomeworkFile(url.substringAfterLast('/').ifBlank { "file" }, url)
            }
            else -> null
        }
    }
}

fun parseMarks(result: JsonObject, studentId: String = ""): List<SubjectMarks> {
    val record = studentRecord(result, studentId) ?: return emptyList()
    val lessons = record.arr("lessons") ?: return emptyList()
    return lessons.mapNotNull { el ->
        val o = el as? JsonObject ?: return@mapNotNull null
        val name = o.str("name") ?: return@mapNotNull null
        val marksArr = o.arr("marks") ?: return@mapNotNull null
        val marks = marksArr.mapNotNull { mEl ->
            val m = mEl as? JsonObject ?: return@mapNotNull null
            val value = m.str("value") ?: return@mapNotNull null
            val absent = value.lowercase() in setOf("н", "оп")
            // ДЛГ — «долг»: value="ДЛГ" либо type/dolg-флаг; дедлайн ищем
            // в служебных полях, затем датой в комментарии
            val isDebt = value.lowercase() in setOf("длг", "долг")
                || m.str("type")?.equals("dolg", ignoreCase = true) == true
                || m.bool("dolg")
            // Комментарий к оценке: comment + lesson_comment (в зависимости от
            // школы/версии API текст может лежать в любом из них)
            val comment = listOf(
                commentText(m["comment"]),
                commentText(m["lesson_comment"]),
            ).map { stripHtml(it).trim() }
                .filter { it.isNotBlank() && it != "null" }
                .distinct()
                .joinToString("\n")
            val fixUntil = if (isDebt) {
                DEBT_DATE_KEYS.firstNotNullOfOrNull { m.str(it) }
                    ?: extractFirstDate(comment)
            } else null
            // вес оценки («коэффициент»): weight_float точнее, weight — целочисленный
            val weight = m.dbl("weight_float") ?: m.dbl("weight")
            MarkItem(
                value = value,
                date = m.str("date") ?: "",
                comment = comment,
                absent = absent,
                isDebt = isDebt,
                fixUntil = fixUntil,
                weight = weight,
            )
        }.sortedBy { it.date }
        val avgText = o.str("average") ?: o["averageConvert"]?.jsonPrimitive?.contentOrNull ?: ""
        SubjectMarks(
            name = name,
            average = avgText.toDoubleOrNull(),
            averageText = avgText,
            marks = marks,
        )
    }
}

fun parseFinalAssessments(result: JsonObject, studentId: String = ""): List<FinalAssessment> {
    val items = studentRecord(result, studentId)?.arr("items") ?: result.arr("items")
        ?: return emptyList()
    val out = mutableListOf<FinalAssessment>()
    for (el in items) {
        val o = el as? JsonObject ?: continue
        val subject = o.str("name") ?: continue
        o.arr("assessments")?.forEach { aEl ->
            val a = aEl as? JsonObject ?: return@forEach
            out += FinalAssessment(
                subject = subject,
                value = a.str("value") ?: "",
                period = a.str("period") ?: "",
                comment = a.str("comment")?.takeIf { it != "null" } ?: "",
            )
        }
    }
    return out
}

internal const val MESSAGE_PAGE_SIZE = 50

internal fun hasNextPage(page: Int, size: Int, total: Int): Boolean =
    if (total < 0) size == MESSAGE_PAGE_SIZE else page * MESSAGE_PAGE_SIZE < total && size > 0

fun parseMessages(result: JsonObject): Pair<List<MessagePreview>, Int> {
    val msgs = result.arr("messages") ?: result.arr("items") ?: return emptyList<MessagePreview>() to 0
    val total = result.num("total")?.toInt() ?: -1
    val list = msgs.mapNotNull { el ->
        val o = el as? JsonObject ?: return@mapNotNull null
        val from = o.obj("user_from")
        val sender = listOfNotNull(
            from?.str("lastname"), from?.str("firstname"), from?.str("middlename")
        ).filter { it.isNotBlank() }.joinToString(" ")
        MessagePreview(
            id = o.str("id") ?: o.num("id")?.toInt()?.toString() ?: return@mapNotNull null,
            date = o.str("date") ?: "",
            subject = o.str("subject") ?: "(без темы)",
            shortText = stripHtml(o.str("short_text").orEmpty()),
            unread = o.bool("unread"),
            sender = sender.ifBlank { o.str("user_from") ?: "" },
            withFiles = o.bool("with_files"),
        )
    }
    return list to total
}

fun parseMessageInfo(result: JsonObject): Message? {
    val o = result.obj("message") ?: return null
    val from = o.obj("user_from")
    val sender = listOfNotNull(
        from?.str("lastname"), from?.str("firstname"), from?.str("middlename")
    ).filter { it.isNotBlank() }.joinToString(" ")
    val recipients = o.arr("user_to")?.mapNotNull { u ->
        val uo = u as? JsonObject ?: return@mapNotNull null
        listOfNotNull(uo.str("lastname"), uo.str("firstname"))
            .filter { it.isNotBlank() }.joinToString(" ")
    } ?: emptyList()
    val files = o.arr("files")?.mapNotNull { f ->
        val fo = f as? JsonObject ?: return@mapNotNull null
        val name = fo.str("filename") ?: return@mapNotNull null
        val link = fo.str("link") ?: return@mapNotNull null
        name to link
    } ?: emptyList()
    return Message(
        id = o.str("id") ?: o.num("id")?.toInt()?.toString() ?: "",
        date = o.str("date") ?: "",
        subject = o.str("subject") ?: "",
        text = stripHtml(o.str("text") ?: o.str("short_text") ?: ""),
        sender = sender,
        recipients = recipients,
        files = files,
    )
}
