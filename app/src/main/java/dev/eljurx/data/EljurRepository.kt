package dev.eljurx.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Высокоуровневый репозиторий: авторизация, запросы к API, файловый кэш,
 * снапшот для diff-уведомлений.
 */
class EljurRepository(
    private val api: EljurApi,
    private val sessionManager: SessionManager,
    private val cacheDir: File,
) {
    private val json = Json { ignoreUnknownKeys = true }

    // короткий in-memory кэш GET-ответов: повторные экраны открываются мгновенно
    private val memCache = HashMap<String, Pair<Long, JsonObject>>()
    private val memTtlMs = 60_000L
    // если дисковый кэш свежее этого возраста — отдаём его сразу, без сети
    private val diskTtlMs = 10 * 60_000L

    val profile = MutableStateFlow<Profile?>(null)
    val lastError = MutableStateFlow<String?>(null)

    // ---------- auth ----------

    suspend fun login(vendor: String, login: String, password: String) {
        val raw = vendor.trim()
            .removeSuffix(".eljur.ru")
            .removePrefix("https://")
            .removePrefix("http://")
        // vendor — поддомен школы; для новых дневников на собственных доменах
        // (eljur.ftl.name и т.п.) API принимает vendor="eljur" — пробуем варианты
        val candidates = linkedSetOf(raw, raw.substringBefore('.'), "eljur")
        var lastError: Exception? = null
        var auth: AuthSession? = null
        var usedVendor = raw
        for (v in candidates) {
            try {
                auth = api.auth(v, login.trim(), password)
                usedVendor = v
                break
            } catch (e: Exception) {
                lastError = e
            }
        }
        val session = auth ?: throw (lastError ?: Exception("Не удалось авторизоваться"))
        sessionManager.saveAuth(
            Session(
                token = session.token,
                vendor = usedVendor,
                login = login.trim(),
                expires = session.expires ?: "",
                userTitle = session.userTitle ?: "",
            )
        )
        refreshProfile()
    }

    suspend fun refreshProfile() {
        val s = sessionManager.current()
        if (!s.isLoggedIn) return
        try {
            val rules = callCached("getrules", s)
            val p = parseProfile(rules)
            profile.value = p
            sessionManager.saveProfileJson(json.encodeToString(JsonObjectSerializer, rules))
        } catch (e: Exception) {
            lastError.value = e.message
        }
    }

    /**
     * Принудительное обновление данных: чистит mem-кэш и файлы кэша
     * расписания/домашек/оценок, чтобы следующий запрос пошёл в сеть.
     * Вызывается SyncWorker'ом перед синхронизацией.
     */
    fun invalidateDataCache() {
        memCache.clear()
        File(cacheDir, "api").listFiles()
            ?.filter {
                it.name.startsWith("getschedule_") ||
                    it.name.startsWith("gethomework_") ||
                    it.name.startsWith("getmarks_")
            }
            ?.forEach { it.delete() }
    }

    suspend fun logout() {
        sessionManager.clear()
        profile.value = null
        memCache.clear()
    }

    // ---------- data ----------

    suspend fun periods(): List<Period> = authed { s ->
        parsePeriods(callCached("getperiods", s, mapOf("show_disabled" to "false")))
    }

    suspend fun currentPeriod(): Period? {
        val ps = periods()
        val today = todayKey()
        return ps.firstOrNull {
            val s = normDate(it.start); val e = normDate(it.end)
            s != null && e != null && today >= s && today <= e
        } ?: ps.lastOrNull()
    }

    /** Приводит дату из ответа API (dd.mm.yyyy / yyyy-mm-dd / yyyyMMdd) к yyyyMMdd. */
    private fun normDate(s: String): String? {
        val d = s.filter { it.isDigit() }
        return when {
            s.matches(Regex("\\d{2}\\.\\d{2}\\.\\d{4}")) ->
                "${d.substring(4, 8)}${d.substring(2, 4)}${d.substring(0, 2)}"
            s.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) -> d
            d.length == 8 -> d
            else -> null
        }
    }

    suspend fun schedule(from: String, to: String): List<ScheduleDay> = authed { s ->
        val result = callCached(
            "getschedule", s,
            mapOf("days" to "$from-$to", "rings" to "true"),
        )
        parseScheduleDays(result)
    }

    /**
     * Домашние задания. API группирует ДЗ по дате урока, на который они заданы;
     * сдвигаем отображаемые даты на −1 день: ДЗ «на завтра» показываем «сегодня»
     * (уроки делаются за день до срока). Возвращаемый диапазон дат шире
     * запрошенного на день назад — оттуда берутся просроченные долги.
     */
    suspend fun homework(from: String, to: String): List<HomeworkDay> = authed { s ->
        val result = callCached(
            "gethomework", s,
            mapOf("days" to "$from-${shiftDateKey(to, 1)}"),
        )
        parseHomeworkDays(result)
            .map { it.copy(date = shiftDateKey(it.date, -1), title = "") }
            .sortedBy { it.date }
    }

    suspend fun marks(period: Period? = null): List<SubjectMarks> = authed { s ->
        val params = mutableMapOf<String, String>()
        if (period != null) params["days"] = "${period.start}-${period.end}"
        val result = callCached("getmarks", s, params)
        parseMarks(result)
    }

    /** Оценки за произвольный диапазон дат yyyyMMdd. */
    suspend fun marksRange(from: String, to: String): List<SubjectMarks> = authed { s ->
        parseMarks(callCached("getmarks", s, mapOf("days" to "$from-$to")))
    }

    suspend fun finalAssessments(): List<FinalAssessment> = authed { s ->
        parseFinalAssessments(callCached("getfinalassessments", s))
    }

    suspend fun messages(page: Int = 1, folder: String = "inbox"): Pair<List<MessagePreview>, Int> = authed { s ->
        val result = callCached(
            "getmessages", s,
            mapOf("folder" to folder, "page" to page.toString(), "limit" to "50"),
        )
        parseMessages(result)
    }

    suspend fun messageInfo(id: String): Message? = authed { s ->
        parseMessageInfo(callCached("getmessageinfo", s, mapOf("id" to id)))
    }

    // ---------- done homework ----------

    suspend fun setHomeworkDone(key: String, done: Boolean) {
        val cur = sessionManager.current().doneHomework.toMutableSet()
        if (done) cur += key else cur -= key
        sessionManager.setDoneHomework(cur)
    }

    suspend fun setHomeworkPinned(key: String, pinned: Boolean) {
        val cur = sessionManager.current().pinnedHomework.toMutableSet()
        if (pinned) cur += key else cur -= key
        sessionManager.setPinnedHomework(cur)
    }

    suspend fun sendMessage(usersTo: String, subject: String, text: String): Boolean = authed { s ->
        api.call(
            "sendmessage", s.vendor, s.token,
            mapOf("users_to" to usersTo, "subject" to subject, "text" to text),
        )
        true
    }

    suspend fun sendReply(replyTo: String, text: String): Boolean = authed { s ->
        api.call("sendreplymessage", s.vendor, s.token, mapOf("replyto" to replyTo, "text" to text))
        true
    }

    suspend fun messageReceivers(): JsonObject = authed { s ->
        api.call("getmessagereceivers", s.vendor, s.token)
    }

    // ---------- snapshot for notifications ----------

    data class Snapshot(
        val marks: Set<String>,      // "subject|date|value"
        val homework: Set<String>,   // "date|subject|text"
        val scheduleLessons: Set<String>, // "date|num|name"
    )

    fun loadSnapshot(): Snapshot? {
        val f = File(cacheDir, "snapshot.json")
        if (!f.exists()) return null
        return runCatching {
            val o = json.parseToJsonElement(f.readText()) as kotlinx.serialization.json.JsonObject
            Snapshot(
                marks = o.strSet("marks"),
                homework = o.strSet("homework"),
                scheduleLessons = o.strSet("schedule"),
            )
        }.getOrNull()
    }

    fun saveSnapshot(s: Snapshot) {
        val obj = kotlinx.serialization.json.buildJsonObject {
            put("marks", kotlinx.serialization.json.JsonArray(s.marks.map {
                kotlinx.serialization.json.JsonPrimitive(it)
            }))
            put("homework", kotlinx.serialization.json.JsonArray(s.homework.map {
                kotlinx.serialization.json.JsonPrimitive(it)
            }))
            put("schedule", kotlinx.serialization.json.JsonArray(s.scheduleLessons.map {
                kotlinx.serialization.json.JsonPrimitive(it)
            }))
        }
        File(cacheDir, "snapshot.json").writeText(json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(), obj))
    }

    private fun kotlinx.serialization.json.JsonObject.strSet(key: String): Set<String> =
        (this[key] as? kotlinx.serialization.json.JsonArray)
            ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
            ?.toSet() ?: emptySet()

    // ---------- helpers ----------

    /**
     * GET-запрос с дисковым кэшем: при сетевом сбое отдаёт последний
     * успешно полученный ответ. Кэш лежит в каталоге cacheDir/api.
     */
    private suspend fun callCached(
        method: String,
        s: Session,
        params: Map<String, String> = emptyMap(),
    ): JsonObject {
        val keySrc = method + "|" + params.entries.sortedBy { it.key }
            .joinToString("&") { "${it.key}=${it.value}" }
        val memKey = "$keySrc|${s.token.take(8)}"
        memCache[memKey]?.let { (ts, v) ->
            if (System.currentTimeMillis() - ts < memTtlMs) return v
        }
        val file = File(File(cacheDir, "api"), "${method}_${keySrc.hashCode().toUInt()}.json")
        // свежий кэш на диске — мгновенный ответ без обращения к серверу
        if (file.isFile && System.currentTimeMillis() - file.lastModified() < diskTtlMs) {
            val cached = runCatching {
                json.parseToJsonElement(file.readText()) as? JsonObject
            }.getOrNull()
            if (cached != null) {
                memCache[memKey] = System.currentTimeMillis() to cached
                return cached
            }
        }
        try {
            val result = api.call(method, s.vendor, s.token, params)
            memCache[memKey] = System.currentTimeMillis() to result
            runCatching {
                file.parentFile?.mkdirs()
                file.writeText(json.encodeToString(JsonObjectSerializer, result))
            }
            return result
        } catch (e: Exception) {
            val cached = runCatching {
                json.parseToJsonElement(file.readText()) as? JsonObject
            }.getOrNull()
            if (cached != null) return cached
            throw e
        }
    }

    private fun shiftDateKey(key: String, days: Int): String {
        val d = runCatching {
            SimpleDateFormat("yyyyMMdd", Locale.US).parse(key)
        }.getOrNull() ?: return key
        return dateKey(addDays(d, days))
    }

    private suspend fun <T> authed(block: suspend (Session) -> T): T {
        val s = sessionManager.current()
        if (!s.isLoggedIn) throw ApiException("Не выполнен вход")
        lastError.value = null
        return try {
            block(s)
        } catch (e: Exception) {
            lastError.value = e.message
            throw e
        }
    }

    companion object {
        fun todayKey(): String = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        fun dateKey(d: Date): String = SimpleDateFormat("yyyyMMdd", Locale.US).format(d)
        fun addDays(base: Date, days: Int): Date {
            val c = java.util.Calendar.getInstance().apply { time = base; add(java.util.Calendar.DAY_OF_YEAR, days) }
            return c.time
        }
        fun fmtDate(dateKey: String): String {
            // yyyyMMdd | yyyy-mm-dd | dd.mm.yyyy -> dd.MM.yyyy
            return when {
                dateKey.length == 8 && dateKey.all { it.isDigit() } ->
                    "${dateKey.substring(6, 8)}.${dateKey.substring(4, 6)}.${dateKey.substring(0, 4)}"
                dateKey.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) -> {
                    val d = dateKey.filter { it.isDigit() }
                    "${d.substring(6, 8)}.${d.substring(4, 6)}.${d.substring(0, 4)}"
                }
                dateKey.matches(Regex("\\d{2}\\.\\d{2}\\.\\d{4}")) -> dateKey
                else -> dateKey
            }
        }

        /** Нормализует дату к yyyyMMdd для сравнения/сортировки; null если не распознана. */
        fun dateSortKey(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            val d = raw.filter { it.isDigit() }
            return when {
                raw.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) -> d
                raw.matches(Regex("\\d{2}\\.\\d{2}\\.\\d{4}")) ->
                    "${d.substring(4, 8)}${d.substring(2, 4)}${d.substring(0, 2)}"
                d.length == 8 -> d
                else -> null
            }
        }
    }
}

private val JsonObjectSerializer = kotlinx.serialization.json.JsonObject.serializer()
