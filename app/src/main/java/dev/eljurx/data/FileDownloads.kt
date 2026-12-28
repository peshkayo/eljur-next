package dev.eljurx.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dev.eljurx.EljurApp
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object FileDownloads {
    private fun root(context: Context) =
        File(requireNotNull(context.getExternalFilesDir(null)) { "Хранилище недоступно" }, "eljur")

    fun clear(context: Context, account: String) {
        if (account.isNotBlank() && context.getExternalFilesDir(null) != null) {
            File(root(context), account).deleteRecursively()
        }
    }

    private fun target(context: Context, session: Session, scope: String, url: String, name: String): File {
        val safeName = name.substringAfterLast('/').substringAfterLast('\\')
            .trim().trim('.').ifBlank { "file" }
        val directory = File(root(context), "${session.accountId}/${cacheId(scope)}/${cacheId(url)}")
        return File(directory, safeName)
    }

    suspend fun isSaved(context: Context, scope: String, file: HomeworkFile): Boolean =
        withContext(Dispatchers.IO) {
            val session = (context.applicationContext as EljurApp).sessionManager.current()
            session.isLoggedIn && session.scopeId == scope && context.getExternalFilesDir(null) != null &&
                target(context, session, scope, file.url, file.name).isFile
        }

    suspend fun download(context: Context, scope: String, url: String, name: String): File =
        withContext(Dispatchers.IO) {
            val app = context.applicationContext as EljurApp
            val session = app.sessionManager.current()
            check(session.isLoggedIn && session.scopeId == scope) { "Аккаунт изменился" }
            val file = target(context, session, scope, url, name)
            val directory = requireNotNull(file.parentFile)
            if (file.isFile) return@withContext file

            val tmp = File.createTempFile("attachment", ".tmp", root(context).apply { mkdirs() })
            try {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                }
                try {
                    conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                } finally {
                    conn.disconnect()
                }
                currentCoroutineContext().ensureActive()
                app.repository.sessionLock.withLock {
                    check(app.sessionManager.current().scopeId == scope) { "Аккаунт изменился" }
                    directory.mkdirs()
                    check(file.isFile || tmp.renameTo(file)) { "Не удалось сохранить файл" }
                }
                file
            } finally {
                tmp.delete()
            }
        }

    /** Открывает скачанный файл системным приложением (PDF, картинки и т.д.). */
    fun open(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        val mime = context.contentResolver.getType(uri)
            ?: MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(file.extension.lowercase())
            ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(intent)
    }

    fun fileUrl(file: File): String = Uri.fromFile(file).toString()
}
