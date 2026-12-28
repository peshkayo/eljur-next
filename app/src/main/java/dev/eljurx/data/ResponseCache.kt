package dev.eljurx.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

internal fun File.writeAtomically(text: String) {
    val dir = requireNotNull(parentFile)
    dir.mkdirs()
    val tmp = File.createTempFile("response", ".tmp", dir)
    try {
        tmp.writeText(text)
        Files.move(tmp.toPath(), toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally {
        tmp.delete()
    }
}

internal fun cacheId(value: String) = UUID.nameUUIDFromBytes(value.toByteArray()).toString()

private class LocalRead : kotlin.coroutines.AbstractCoroutineContextElement(Key) {
    companion object Key : kotlin.coroutines.CoroutineContext.Key<LocalRead>
    var stale = false
}

// Publish a saved value first. Only repeat the loader if some response needs refreshing.
internal suspend fun <T> loadSavedFirst(loader: suspend () -> T, publish: (T) -> Unit) {
    val local = LocalRead()
    try {
        val saved = withContext(local) { loader() }
        publish(saved)
        if (!local.stale) return
    } catch (_: OfflineMiss) {
        // First visit to this date or page.
    }
    publish(loader())
}

internal class OfflineMiss : IOException("Эти данные ещё не сохранены. Подключитесь к интернету и обновите дневник.")

internal class ResponseCache(
    private val root: File,
    private val legacy: File? = null,
    private val connected: () -> Boolean = { true },
) {
    private fun read(file: File): JsonObject? {
        if (!file.isFile) return null
        return runCatching { Json.parseToJsonElement(file.readText()) as? JsonObject }.getOrNull()
    }

    private val locks = Array(32) { Mutex() }
    private val diskLock = Mutex()

    // A refresh makes other date ranges stale, but preserves them for offline use.
    suspend fun get(
        account: String,
        method: String,
        params: Map<String, String>,
        refresh: Boolean,
        active: suspend () -> Boolean,
        student: String = "",
        periodMarks: Boolean = false,
        requiredDay: String? = null,
        fetch: suspend () -> JsonObject,
    ): JsonObject = withContext(Dispatchers.IO) {
        val dir = File(root, account)
        val key = cacheId(JsonObject(params.toSortedMap().mapValues {
            kotlinx.serialization.json.JsonPrimitive(it.value)
        }).toString())
        val exact = File(dir, "${method}_$key.json")
        val range = rangeName(method, params)
        val ranges = File(dir, method)
        val file = if (range != null) File(ranges, "$range.json") else exact
        val marker = File(dir, "$method.updated")
        val local = currentCoroutineContext()[LocalRead]
        suspend fun request(): JsonObject {
            check(active()) { "Аккаунт изменился" }
            if (legacy != null && !dir.exists()) {
                diskLock.withLock {
                    val old = File(legacy, account)
                    if (old.isDirectory && !dir.exists() && active()) {
                        root.mkdirs()
                        old.renameTo(dir)
                    }
                }
            }
            val source = if (file.isFile) file else exact
            val cached = if (refresh) null else read(source)
            val modified = source.lastModified()
            val current = modified >= marker.lastModified()
            if (cached != null && current && System.currentTimeMillis() - modified in 0 until 600_000L) {
                return cached
            }
            if (!refresh && !periodMarks && range != null && connected()) {
                val fresh = maxOf(marker.lastModified(), System.currentTimeMillis() - 600_000L)
                readRange(ranges, range, student, method, ::read, minModified = fresh)?.let { return it }
            }
            fun offline(): JsonObject? {
                if (refresh) return null
                if (cached != null && (current || periodMarks)) return cached
                if (range != null && !periodMarks) {
                    readRange(ranges, range, student, method, ::read, requiredDay)?.let { return it }
                }
                return cached
            }
            if (!connected() || local != null) {
                if (local != null && connected()) local.stale = true
                if (refresh) throw IOException("Нет подключения к интернету")
                return offline() ?: throw OfflineMiss()
            }

            val result = try {
                fetch()
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                return offline() ?: throw e
            }
            currentCoroutineContext().ensureActive()
            check(active()) { "Аккаунт изменился" }
            diskLock.withLock {
                // Logout removes the directory. Never recreate it from a late request.
                if (active()) {
                    try {
                        file.writeAtomically(result.toString())
                        if (refresh) {
                            marker.createNewFile()
                            marker.setLastModified(file.lastModified())
                        }
                    } catch (_: IOException) {
                        // An unwritable cache must not hide a successful response.
                    }
                }
            }
            return result
        }
        if (local != null) request()
        else locks[file.hashCode().mod(locks.size)].withLock { request() }
    }

    suspend fun clear(account: String) = diskLock.withLock {
        if (account.isNotBlank()) {
            File(root, account).deleteRecursively()
            legacy?.let { File(it, account).deleteRecursively() }
        }
    }
}
