package dev.eljurx.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Скачивание вложений ДЗ во внутреннюю папку приложения.
 * Индекс url -> имя файла хранится в index.json рядом с файлами,
 * чтобы повторно не скачивать одно и то же.
 */
object FileDownloads {

    private val json = Json { ignoreUnknownKeys = true }

    private fun dir(context: Context): File =
        File(context.getExternalFilesDir(null), "eljur").apply { mkdirs() }

    private fun indexFile(context: Context): File = File(dir(context), "index.json")

    private fun loadIndex(context: Context): MutableMap<String, String> {
        val f = indexFile(context)
        if (!f.exists()) return mutableMapOf()
        return runCatching {
            val o = json.parseToJsonElement(f.readText()).jsonObject
            o.mapValues { it.value.jsonPrimitive.content }.toMutableMap()
        }.getOrDefault(mutableMapOf())
    }

    private fun saveIndex(context: Context, index: Map<String, String>) {
        runCatching {
            val obj = buildJsonObject {
                index.forEach { (k, v) -> put(k, v) }
            }
            indexFile(context).writeText(json.encodeToString(JsonObject.serializer(), obj))
        }
    }

    /** Уже скачанный файл по ссылке (или null). */
    fun find(context: Context, url: String): File? {
        val name = loadIndex(context)[url] ?: return null
        val f = File(dir(context), name)
        return if (f.isFile) f else null
    }

    /** Скачивает файл; если уже скачан — возвращает существующий. */
    suspend fun download(context: Context, url: String, name: String): File =
        withContext(Dispatchers.IO) {
            find(context, url)?.let { return@withContext it }

            val tmp = File(dir(context), ".download_tmp")
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            try {
                conn.inputStream.use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
            } finally {
                conn.disconnect()
            }

            val safeName = name.ifBlank {
                url.substringAfterLast('/').ifBlank { "file" }
            }.replace(Regex("[\\\\/:*?\"<>|]"), "_")

            var target = File(dir(context), safeName)
            var i = 1
            while (target.exists()) {
                val base = safeName.substringBeforeLast('.')
                val ext = safeName.substringAfterLast('.', "")
                target = if (ext.isNotEmpty() && ext != safeName) {
                    File(dir(context), "$base ($i).$ext")
                } else {
                    File(dir(context), "$safeName ($i)")
                }
                i++
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }

            val index = loadIndex(context)
            index[url] = target.name
            saveIndex(context, index)
            target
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
