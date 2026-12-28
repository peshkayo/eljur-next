package dev.eljurx.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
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
    storage: File,
    connected: () -> Boolean,
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val cache = ResponseCache(File(storage, "accounts"), File(cacheDir, "accounts"), connected)
    val sessionLock = Mutex()
    val syncLock = Mutex()
    val revision = MutableStateFlow(0)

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
            } catch (e: CancellationException) {
                throw e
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
    }

    suspend fun refreshProfile() {
        val s = sessionManager.current()
        if (!s.isLoggedIn) return
        val rules = callCached("getrules", s, refresh = true)
        sessionManager.saveProfileJson(s.accountId, rules.toString(), parseStudents(rules))
    }

    suspend fun logout() = withContext(Dispatchers.IO) {
        val account = sessionManager.current().accountId
        sessionLock.withLock { sessionManager.clear() }
        cache.clear(account)
        File(cacheDir, "snapshots/$account").takeIf { account.isNotBlank() }?.deleteRecursively()
        Unit
    }

    // ---------- data ----------

    suspend fun periods(refresh: Boolean = false): List<Period> = authed { s ->
        parsePeriods(callCached("getperiods", s, mapOf("show_disabled" to "false"), refresh), s.studentId)
    }

    suspend fun currentPeriod(refresh: Boolean = false): Period? {
        val ps = periods(refresh)
        val today = todayKey()
        return ps.firstOrNull {
            val s = dateSortKey(it.start); val e = dateSortKey(it.end)
            s != null && e != null && today >= s && today <= e
        } ?: ps.lastOrNull()
    }

    suspend fun schedule(from: String, to: String, refresh: Boolean = false, requiredDay: String? = null): List<ScheduleDay> = authed { s ->
        val result = callCached(
            "getschedule", s,
            mapOf("days" to "$from-$to", "rings" to "true"), refresh, requiredDay = requiredDay,
        )
        parseScheduleDays(result, s.studentId)
    }

    suspend fun homework(from: String, to: String, refresh: Boolean = false, requiredDay: String? = null): List<HomeworkDay> = authed { s ->
        val result = callCached("gethomework", s, mapOf("days" to "$from-$to"), refresh, requiredDay = requiredDay)
        parseHomeworkDays(result, s.studentId).sortedBy { it.date }
    }

    suspend fun marks(period: Period? = null, refresh: Boolean = false): List<SubjectMarks> = authed { s ->
        val params = mutableMapOf<String, String>()
        if (period != null) params["days"] = "${period.start}-${period.end}"
        val result = callCached("getmarks", s, params, refresh, periodMarks = true)
        parseMarks(result, s.studentId)
    }

    /** Оценки за произвольный диапазон дат yyyyMMdd. */
    suspend fun marksRange(from: String, to: String, refresh: Boolean = false): List<SubjectMarks> = authed { s ->
        parseMarks(callCached("getmarks", s, mapOf("days" to "$from-$to"), refresh), s.studentId)
    }

    suspend fun finalAssessments(refresh: Boolean = false): List<FinalAssessment> = authed { s ->
        parseFinalAssessments(callCached("getfinalassessments", s, refresh = refresh), s.studentId)
    }

    suspend fun messages(page: Int = 1, folder: String = "inbox", refresh: Boolean = false): Pair<List<MessagePreview>, Int> = authed { s ->
        val result = callCached(
            "getmessages", s,
            mapOf("folder" to folder, "page" to page.toString(), "limit" to MESSAGE_PAGE_SIZE.toString()),
            refresh,
        )
        parseMessages(result)
    }

    suspend fun messageInfo(id: String): Message? = authed { s ->
        parseMessageInfo(callCached("getmessageinfo", s, mapOf("id" to id)))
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
        val messages: Set<String>? = null, // null до первой проверки входящих
    )

    private fun snapshotFile(s: Session) =
        File(cacheDir, "snapshots/${s.accountId}/${cacheId(s.studentId)}.json")

    fun loadSnapshot(session: Session): Snapshot? {
        val f = snapshotFile(session)
        if (!f.exists()) return null
        return runCatching {
            val o = json.parseToJsonElement(f.readText()) as kotlinx.serialization.json.JsonObject
            Snapshot(
                marks = o.strSet("marks"),
                homework = o.strSet("homework"),
                scheduleLessons = o.strSet("schedule"),
                messages = o["messages"]?.let { o.strSet("messages") },
            )
        }.getOrNull()
    }

    fun saveSnapshot(session: Session, s: Snapshot) {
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
            s.messages?.let { ids ->
                put("messages", kotlinx.serialization.json.JsonArray(ids.map {
                    kotlinx.serialization.json.JsonPrimitive(it)
                }))
            }
        }
        snapshotFile(session).writeAtomically(json.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(), obj))
    }

    private fun kotlinx.serialization.json.JsonObject.strSet(key: String): Set<String> =
        (this[key] as? kotlinx.serialization.json.JsonArray)
            ?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }
            ?.toSet() ?: emptySet()

    // ---------- helpers ----------

    private suspend fun callCached(
        method: String,
        s: Session,
        params: Map<String, String> = emptyMap(),
        refresh: Boolean = false,
        periodMarks: Boolean = false,
        requiredDay: String? = null,
    ): JsonObject = cache.get(s.accountId, method, params, refresh,
        active = { sessionManager.current().accountId == s.accountId },
        student = s.studentId,
        periodMarks = periodMarks,
        requiredDay = requiredDay,
    ) {
        val response = api.call(method, s.vendor, s.token, params)
        if (method == "getmessageinfo" && response.obj("message") == null) {
            throw ApiException("Не удалось загрузить сообщение")
        }
        response
    }

    private suspend fun <T> authed(block: suspend (Session) -> T): T {
        val s = sessionManager.current()
        if (!s.isLoggedIn) throw ApiException("Не выполнен вход")
        val result = withContext(Dispatchers.Default) { block(s) }
        if (sessionManager.current().scopeId != s.scopeId) throw ApiException("Аккаунт изменился")
        return result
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
