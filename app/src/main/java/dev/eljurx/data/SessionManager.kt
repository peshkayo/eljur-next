package dev.eljurx.data

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val accountKey = stringPreferencesKey("account_id")
private val studentKey = stringPreferencesKey("student_id")

internal fun migrateHomeworkKey(key: String): String {
    val format = DateTimeFormatter.BASIC_ISO_DATE
    val date = runCatching { LocalDate.parse(key.substringBefore('|'), format) }.getOrNull() ?: return key
    return date.plusDays(1).format(format) + key.substring(8)
}

private val Context.dataStore by preferencesDataStore(
    name = "session",
    produceMigrations = { listOf(object : DataMigration<Preferences> {
        override suspend fun shouldMigrate(currentData: Preferences) =
            currentData[accountKey] == null && currentData[stringPreferencesKey("token")] != null

        override suspend fun migrate(currentData: Preferences): Preferences =
            currentData.toMutablePreferences().apply {
                this[accountKey] = UUID.randomUUID().toString()
                // Older profiles and API files were not bound to an account.
                remove(stringPreferencesKey("profile_json"))
                for (name in listOf("done_homework", "pinned_homework")) {
                    val key = stringSetPreferencesKey(name)
                    this[key] = this[key].orEmpty().mapTo(mutableSetOf(), ::migrateHomeworkKey)
                }
            }

        override suspend fun cleanUp() = Unit
    }) },
)

data class Session(
    val accountId: String = "",
    val studentId: String = "",
    val students: List<Student> = emptyList(),
    val token: String = "",
    val vendor: String = "",
    val login: String = "",
    val expires: String = "",
    val userTitle: String = "",
    val profileJson: String = "",
    val notifyMarks: Boolean = true,
    val notifyHomework: Boolean = true,
    val notifySchedule: Boolean = notifyMarks || notifyHomework,
    val notifyMessages: Boolean = false,
    val quietHoursEnabled: Boolean = false,
    val quietHours: QuietHours = QuietHours(),
    val syncIntervalHours: Int = 3,
    val doneHomework: Set<String> = emptySet(),
    val pinnedHomework: Set<String> = emptySet(),
    val themeMode: String = "system",   // system | light | dark
    val accentId: String = "blue",      // id из Accents или "dynamic"
    val amoled: Boolean = false,        // чисто чёрный тёмный фон
    val buttonStyle: String = "round",  // round | rect
    val styleId: String = "material",   // material | expressive
) {
    val scopeId get() = "$accountId:$studentId"
    val isLoggedIn get() = token.isNotBlank() && vendor.isNotBlank()
    val wantsNotifications get() = notifyMarks || notifyHomework || notifySchedule || notifyMessages
}

data class QuietHours(val start: Int = 22 * 60, val end: Int = 7 * 60) {
    fun contains(minute: Int): Boolean = when {
        start < end -> minute in start until end
        start > end -> minute >= start || minute < end
        else -> false
    }
}

class SessionManager(private val context: Context) {

    private object Keys {
        val TOKEN = stringPreferencesKey("token")
        val VENDOR = stringPreferencesKey("vendor")
        val LOGIN = stringPreferencesKey("login")
        val EXPIRES = stringPreferencesKey("expires")
        val USER_TITLE = stringPreferencesKey("user_title")
        val PROFILE_JSON = stringPreferencesKey("profile_json")
        val NOTIFY_MARKS = stringPreferencesKey("notify_marks")
        val NOTIFY_HOMEWORK = stringPreferencesKey("notify_homework")
        val NOTIFY_SCHEDULE = stringPreferencesKey("notify_schedule")
        val NOTIFY_MESSAGES = stringPreferencesKey("notify_messages")
        val QUIET_ENABLED = stringPreferencesKey("quiet_enabled")
        val QUIET_START = stringPreferencesKey("quiet_start")
        val QUIET_END = stringPreferencesKey("quiet_end")
        val SYNC_HOURS = stringPreferencesKey("sync_hours")
        val DONE_HOMEWORK = stringSetPreferencesKey("done_homework")
        val PINNED_HOMEWORK = stringSetPreferencesKey("pinned_homework")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_ID = stringPreferencesKey("accent_id")
        val AMOLED = stringPreferencesKey("amoled")
        val BUTTON_STYLE = stringPreferencesKey("button_style")
        val STYLE_ID = stringPreferencesKey("style_id")
    }

    private fun homeworkKey(base: Preferences.Key<Set<String>>, id: String) =
        if (id.isEmpty()) base else stringSetPreferencesKey("${base.name}:$id")

    private fun Preferences.notifySchedule() = this[Keys.NOTIFY_SCHEDULE]?.toBoolean()
        ?: ((this[Keys.NOTIFY_MARKS]?.toBoolean() ?: true) ||
            (this[Keys.NOTIFY_HOMEWORK]?.toBoolean() ?: true))

    val session: Flow<Session> = context.dataStore.data.map { p ->
        val student = p[studentKey].orEmpty()
        val rules = p[Keys.PROFILE_JSON]?.let { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }
        Session(
            accountId = p[accountKey].orEmpty(),
            studentId = student,
            students = rules?.let(::parseStudents).orEmpty(),
            token = p[Keys.TOKEN] ?: "",
            vendor = p[Keys.VENDOR] ?: "",
            login = p[Keys.LOGIN] ?: "",
            expires = p[Keys.EXPIRES] ?: "",
            userTitle = p[Keys.USER_TITLE] ?: "",
            profileJson = p[Keys.PROFILE_JSON] ?: "",
            notifyMarks = p[Keys.NOTIFY_MARKS]?.toBoolean() ?: true,
            notifyHomework = p[Keys.NOTIFY_HOMEWORK]?.toBoolean() ?: true,
            notifySchedule = p.notifySchedule(),
            notifyMessages = p[Keys.NOTIFY_MESSAGES]?.toBoolean() ?: false,
            quietHoursEnabled = p[Keys.QUIET_ENABLED]?.toBoolean() ?: false,
            quietHours = QuietHours(
                p[Keys.QUIET_START]?.toIntOrNull()?.takeIf { it in 0..1439 } ?: QuietHours().start,
                p[Keys.QUIET_END]?.toIntOrNull()?.takeIf { it in 0..1439 } ?: QuietHours().end,
            ),
            syncIntervalHours = p[Keys.SYNC_HOURS]?.toIntOrNull() ?: 3,
            doneHomework = p[homeworkKey(Keys.DONE_HOMEWORK, student)] ?: emptySet(),
            pinnedHomework = p[homeworkKey(Keys.PINNED_HOMEWORK, student)] ?: emptySet(),
            themeMode = p[Keys.THEME_MODE] ?: "system",
            accentId = p[Keys.ACCENT_ID] ?: "blue",
            amoled = p[Keys.AMOLED]?.toBoolean() ?: false,
            buttonStyle = p[Keys.BUTTON_STYLE] ?: "round",
            styleId = p[Keys.STYLE_ID] ?: "material",
        )
    }

    suspend fun saveAuth(session: Session) {
        context.dataStore.edit { p ->
            p.clear()
            p[accountKey] = UUID.randomUUID().toString()
            p[Keys.TOKEN] = session.token
            p[Keys.VENDOR] = session.vendor
            p[Keys.LOGIN] = session.login
            p[Keys.EXPIRES] = session.expires
            p[Keys.USER_TITLE] = session.userTitle
        }
    }

    suspend fun saveProfileJson(account: String, json: String, students: List<Student>) {
        context.dataStore.edit { p ->
            if (p[accountKey] != account) return@edit
            p[Keys.PROFILE_JSON] = json
            // A single-student response can omit its ID. Only select explicitly for families.
            if (students.size == 1) {
                val id = students.single().id
                for (key in listOf(Keys.DONE_HOMEWORK, Keys.PINNED_HOMEWORK)) {
                    p.remove(homeworkKey(key, id))?.let { p[key] = it }
                }
                p.remove(studentKey)
            } else if (students.size > 1 && students.none { it.id == p[studentKey] }) {
                val id = students.first().id
                // The old app always showed the first student.
                for (key in listOf(Keys.DONE_HOMEWORK, Keys.PINNED_HOMEWORK)) {
                    p.remove(key)?.let { p[homeworkKey(key, id)] = it }
                }
                p[studentKey] = id
            }
        }
    }

    suspend fun selectStudent(account: String, id: String) {
        context.dataStore.edit { if (it[accountKey] == account) it[studentKey] = id }
    }

    suspend fun setNotifyMarks(value: Boolean) {
        setNotification(Keys.NOTIFY_MARKS, value)
    }

    suspend fun setNotifyHomework(value: Boolean) {
        setNotification(Keys.NOTIFY_HOMEWORK, value)
    }

    suspend fun setNotifySchedule(value: Boolean) {
        setNotification(Keys.NOTIFY_SCHEDULE, value)
    }

    suspend fun setNotifyMessages(value: Boolean) {
        setNotification(Keys.NOTIFY_MESSAGES, value)
    }

    private suspend fun setNotification(key: Preferences.Key<String>, value: Boolean) {
        context.dataStore.edit { p ->
            p[Keys.NOTIFY_SCHEDULE] = p.notifySchedule().toString()
            p[key] = value.toString()
        }
    }

    suspend fun setQuietHoursEnabled(value: Boolean) {
        context.dataStore.edit { it[Keys.QUIET_ENABLED] = value.toString() }
    }

    suspend fun setQuietTime(start: Boolean, minute: Int) {
        context.dataStore.edit { it[if (start) Keys.QUIET_START else Keys.QUIET_END] = minute.toString() }
    }

    suspend fun setSyncIntervalHours(hours: Int) {
        context.dataStore.edit { p -> p[Keys.SYNC_HOURS] = hours.toString() }
    }

    suspend fun updateHomework(scope: String, key: String, enabled: Boolean, pin: Boolean) {
        context.dataStore.edit { p ->
            val student = p[studentKey].orEmpty()
            if ("${p[accountKey]}:$student" != scope) return@edit
            val pref = homeworkKey(if (pin) Keys.PINNED_HOMEWORK else Keys.DONE_HOMEWORK, student)
            val keys = p[pref].orEmpty()
            p[pref] = if (enabled) keys + key else keys - key
        }
    }

    suspend fun setThemeMode(mode: String) {
        context.dataStore.edit { p -> p[Keys.THEME_MODE] = mode }
    }

    suspend fun setAccentId(id: String) {
        context.dataStore.edit { p -> p[Keys.ACCENT_ID] = id }
    }

    suspend fun setAmoled(value: Boolean) {
        context.dataStore.edit { p -> p[Keys.AMOLED] = value.toString() }
    }

    suspend fun setButtonStyle(style: String) {
        context.dataStore.edit { p -> p[Keys.BUTTON_STYLE] = style }
    }

    suspend fun setStyleId(id: String) {
        context.dataStore.edit { p -> p[Keys.STYLE_ID] = id }
    }

    suspend fun current(): Session = session.first()

    suspend fun clear() {
        context.dataStore.edit { it.clear() }
    }
}
