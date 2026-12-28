package dev.eljurx

import android.app.Application
import dev.eljurx.data.Connectivity
import dev.eljurx.data.FileDownloads
import dev.eljurx.ui.widget.WidgetRefresher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.app.NotificationManager
import dev.eljurx.data.EljurApi
import dev.eljurx.data.EljurRepository
import dev.eljurx.data.SessionManager
import dev.eljurx.notify.Notifier
import java.io.File

class EljurApp : Application() {

    val connectivity by lazy { Connectivity(this) }
    lateinit var sessionManager: SessionManager
        private set
    lateinit var api: EljurApi
        private set
    lateinit var repository: EljurRepository
        private set

    override fun onCreate() {
        super.onCreate()
        sessionManager = SessionManager(this)
        api = EljurApi()
        repository = EljurRepository(api, sessionManager, cacheDir, noBackupFilesDir) { connectivity.online.value }
        Notifier.ensureChannels(this)
        CoroutineScope(Dispatchers.IO).launch {
            // Discard the old shared cache. Preserve explicitly downloaded files.
            File(cacheDir, "api").deleteRecursively()
            File(cacheDir, "snapshot.json").delete()
            getExternalFilesDir(null)?.let { File(it, "eljur/index.json").delete() }
        }
    }

    suspend fun updateHomework(scope: String, key: String, checked: Boolean, pin: Boolean) {
        sessionManager.updateHomework(scope, key, checked, pin)
        if (!pin) WidgetRefresher.refreshHomework(this)
    }

    suspend fun logout() = withContext(NonCancellable + Dispatchers.IO) {
        val account = sessionManager.current().accountId
        repository.logout()
        getSystemService(NotificationManager::class.java).cancelAll()
        WidgetRefresher.clear(this@EljurApp)
        FileDownloads.clear(this@EljurApp, account)
    }
}
