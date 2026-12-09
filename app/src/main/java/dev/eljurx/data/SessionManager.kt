package dev.eljurx.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "session")

data class Session(
    val token: String = "",
    val vendor: String = "",
    val login: String = "",
    val expires: String = "",
    val userTitle: String = "",
    val profileJson: String = "",
    val notifyMarks: Boolean = true,
    val notifyHomework: Boolean = true,
    val syncIntervalHours: Int = 3,
    val doneHomework: Set<String> = emptySet(),
    val pinnedHomework: Set<String> = emptySet(),
    val themeMode: String = "system",   // system | light | dark
    val accentId: String = "blue",      // id из Accents или "dynamic"
    val amoled: Boolean = false,        // чисто чёрный тёмный фон
    val buttonStyle: String = "round",  // round | rect
    val styleId: String = "material",   // material | expressive
) {
    val isLoggedIn get() = token.isNotBlank() && vendor.isNotBlank()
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
        val SYNC_HOURS = stringPreferencesKey("sync_hours")
        val DONE_HOMEWORK = stringSetPreferencesKey("done_homework")
        val PINNED_HOMEWORK = stringSetPreferencesKey("pinned_homework")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_ID = stringPreferencesKey("accent_id")
        val AMOLED = stringPreferencesKey("amoled")
        val BUTTON_STYLE = stringPreferencesKey("button_style")
        val STYLE_ID = stringPreferencesKey("style_id")
    }

    val session: Flow<Session> = context.dataStore.data.map { p ->
        Session(
            token = p[Keys.TOKEN] ?: "",
            vendor = p[Keys.VENDOR] ?: "",
            login = p[Keys.LOGIN] ?: "",
            expires = p[Keys.EXPIRES] ?: "",
            userTitle = p[Keys.USER_TITLE] ?: "",
            profileJson = p[Keys.PROFILE_JSON] ?: "",
            notifyMarks = p[Keys.NOTIFY_MARKS]?.toBoolean() ?: true,
            notifyHomework = p[Keys.NOTIFY_HOMEWORK]?.toBoolean() ?: true,
            syncIntervalHours = p[Keys.SYNC_HOURS]?.toIntOrNull() ?: 3,
            doneHomework = p[Keys.DONE_HOMEWORK] ?: emptySet(),
            pinnedHomework = p[Keys.PINNED_HOMEWORK] ?: emptySet(),
            themeMode = p[Keys.THEME_MODE] ?: "system",
            accentId = p[Keys.ACCENT_ID] ?: "blue",
            amoled = p[Keys.AMOLED]?.toBoolean() ?: false,
            buttonStyle = p[Keys.BUTTON_STYLE] ?: "round",
            styleId = p[Keys.STYLE_ID] ?: "material",
        )
    }

    suspend fun saveAuth(session: Session) {
        context.dataStore.edit { p ->
            p[Keys.TOKEN] = session.token
            p[Keys.VENDOR] = session.vendor
            p[Keys.LOGIN] = session.login
            p[Keys.EXPIRES] = session.expires
            p[Keys.USER_TITLE] = session.userTitle
        }
    }

    suspend fun saveProfileJson(json: String) {
        context.dataStore.edit { p -> p[Keys.PROFILE_JSON] = json }
    }

    suspend fun setNotifyMarks(value: Boolean) {
        context.dataStore.edit { p -> p[Keys.NOTIFY_MARKS] = value.toString() }
    }

    suspend fun setNotifyHomework(value: Boolean) {
        context.dataStore.edit { p -> p[Keys.NOTIFY_HOMEWORK] = value.toString() }
    }

    suspend fun setSyncIntervalHours(hours: Int) {
        context.dataStore.edit { p -> p[Keys.SYNC_HOURS] = hours.toString() }
    }

    suspend fun setDoneHomework(keys: Set<String>) {
        context.dataStore.edit { p -> p[Keys.DONE_HOMEWORK] = keys }
    }

    suspend fun setPinnedHomework(keys: Set<String>) {
        context.dataStore.edit { p -> p[Keys.PINNED_HOMEWORK] = keys }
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
