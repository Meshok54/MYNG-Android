package ru.vlsu.myng.mobile

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class ApiError(val status: Int, val serverMessage: String? = null) : IOException("HTTP $status")

internal class ApiClient(private val baseUrl: String = BuildConfig.API_URL) {

    suspend fun request(
        path: String,
        body: JSONObject? = null,
        bearer: String? = null,
        method: String = if (body == null) "GET" else "POST",
    ): JSONObject = requestBytes(path, bearer, method, "application/json; charset=utf-8",
        body?.toString()?.toByteArray(Charsets.UTF_8))

    suspend fun requestBytes(
        path: String, bearer: String?, method: String, contentType: String, payload: ByteArray?,
    ): JSONObject =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) throw IllegalStateException("Укажи HTTPS-адрес API при сборке.")
            val connection = URL(baseUrl.trimEnd('/') + "/" + path.trimStart('/'))
                .openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.requestMethod = method
                connection.connectTimeout = 8_000
                connection.readTimeout = 12_000
                connection.setRequestProperty("Accept", "application/json")
                bearer?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
                if (payload != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", contentType)
                    connection.setFixedLengthStreamingMode(payload.size)
                    connection.outputStream.use { it.write(payload) }
                }
                val status = connection.responseCode
                if (status !in 200..299) {
                    val error = runCatching {
                        connection.errorStream?.bufferedReader(Charsets.UTF_8)?.use { JSONObject(it.readText()) }
                    }.getOrNull()
                    val fields = error?.optJSONObject("errors")
                    val field = listOf("username", "email", "login", "password", "confirmPassword", "name")
                        .firstNotNullOfOrNull { key -> fields?.optString(key)?.takeIf(String::isNotBlank) }
                    throw ApiError(status, field ?: error?.optString("message")?.takeIf(String::isNotBlank))
                }
                if (status == HttpURLConnection.HTTP_NO_CONTENT) JSONObject()
                else connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
            } finally {
                connection.disconnect()
            }
        }
}
