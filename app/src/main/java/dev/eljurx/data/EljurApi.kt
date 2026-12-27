package dev.eljurx.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class ApiException(message: String) : Exception(message)

data class AuthSession(
    val token: String,
    val expires: String?,
    val vendor: String,
    val userTitle: String?,
)

/**
 * Клиент неофициального API ЭлЖур.
 * Auth: POST https://api.eljur.ru/api/auth (form)
 * Data: GET  https://api.eljur.ru/api/{method}?auth_token=...&vendor=...&devkey=...
 */
class EljurApi {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun auth(vendor: String, login: String, password: String): AuthSession =
        withContext(Dispatchers.IO) {
            val body = FormBody.Builder()
                .add("login", login)
                .add("password", password)
                .add("vendor", vendor)
                .add("devkey", DEVKEY)
                .add("out_format", "json")
                .build()
            val req = Request.Builder()
                .url("https://api.eljur.ru/api/auth")
                .post(body)
                .header("Accept", "application/json")
                .build()
            http.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw ApiException("Ошибка авторизации (HTTP ${resp.code})")
                val env = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                val result = env?.get("response")?.jsonObject?.get("result")?.jsonObject
                    ?: throw ApiException(extractError(env) ?: "Не удалось авторизоваться")
                val token = result["token"]?.jsonPrimitive?.contentOrNull
                    ?: throw ApiException("Токен не получен")
                AuthSession(
                    token = token,
                    expires = result["expires"]?.jsonPrimitive?.contentOrNull,
                    vendor = result["vendor"]?.jsonPrimitive?.contentOrNull ?: vendor,
                    userTitle = result["user_title"]?.jsonPrimitive?.contentOrNull,
                )
            }
        }

    /** GET api.eljur.ru/api/{method}, возвращает response.result как JsonObject. */
    suspend fun call(
        method: String,
        vendor: String,
        token: String,
        params: Map<String, String> = emptyMap(),
    ): JsonObject = withContext(Dispatchers.IO) {
        val url = buildString {
            append("https://api.eljur.ru/api/").append(method)
            append("?devkey=").append(DEVKEY)
            append("&vendor=").append(vendor)
            append("&auth_token=").append(token)
            append("&out_format=json")
            params.forEach { (k, v) ->
                append("&").append(java.net.URLEncoder.encode(k, "UTF-8"))
                    .append("=").append(java.net.URLEncoder.encode(v, "UTF-8"))
            }
        }
        val req = Request.Builder().url(url).get().build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (resp.code in 500..599) throw java.io.IOException("HTTP ${resp.code} при запросе $method")
            if (!resp.isSuccessful) throw ApiException("HTTP ${resp.code} при запросе $method")
            val env = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                ?: throw ApiException("Некорректный ответ API ($method)")
            val response = env["response"]?.jsonObject ?: throw ApiException("Пустой ответ API")
            val error = response["error"]?.jsonPrimitive?.contentOrNull
            if (error != null) throw ApiException(error)
            response["result"]?.jsonObject
                ?: throw ApiException("Нет result в ответе $method")
        }
    }

    private fun extractError(env: JsonObject?): String? {
        val response = env?.get("response")?.jsonObject ?: return null
        return response["error"]?.jsonPrimitive?.contentOrNull
            ?: response["errors"]?.toString()?.take(200)
    }

    companion object {
        const val DEVKEY = "9235e26e80ac2c509c48fe62db23642c"
    }
}
