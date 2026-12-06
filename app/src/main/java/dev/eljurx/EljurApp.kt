package dev.eljurx

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import dev.eljurx.data.EljurApi
import dev.eljurx.data.EljurRepository
import dev.eljurx.data.SessionManager
import dev.eljurx.notify.Notifier
import java.io.File

class EljurApp : Application() {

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
        repository = EljurRepository(api, sessionManager, cacheDir)
        Notifier.ensureChannel(this)
    }
}
