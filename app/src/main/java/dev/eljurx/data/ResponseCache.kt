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

internal class ResponseCache(private val root: File) {
    private val locks = Array(32) { Mutex() }
    private val diskLock = Mutex()

    // A refresh makes other date ranges stale, but preserves them for offline use.
    suspend fun get(
        account: String,
        method: String,
        params: Map<String, String>,
        refresh: Boolean,
        active: suspend () -> Boolean,
        fetch: suspend () -> JsonObject,
    ): JsonObject = withContext(Dispatchers.IO) {
        val dir = File(root, account)
        val key = cacheId(JsonObject(params.toSortedMap().mapValues {
            kotlinx.serialization.json.JsonPrimitive(it.value)
        }).toString())
        val file = File(dir, "${method}_$key.json")
        val marker = File(dir, "$method.updated")
        locks[key.hashCode().mod(locks.size)].withLock {
            check(active()) { "Аккаунт изменился" }
            val cached = if (!refresh && file.isFile) runCatching {
                Json.parseToJsonElement(file.readText()) as? JsonObject
            }.getOrNull() else null
            val modified = file.lastModified()
            if (cached != null && modified >= marker.lastModified() &&
                System.currentTimeMillis() - modified in 0 until 600_000L
            ) return@withLock cached

            val result = try {
                fetch()
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                return@withLock cached ?: throw e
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
            result
        }
    }

    suspend fun clear(account: String) = diskLock.withLock {
        if (account.isNotBlank()) File(root, account).deleteRecursively()
    }
}
