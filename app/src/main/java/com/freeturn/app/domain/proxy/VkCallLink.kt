package com.freeturn.app.domain.proxy

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Ссылка на звонок из уже сохранённой сессии: тот же `web_token`, что и проверка входа,
 * затем `calls.start` с `access_token` из этого ответа. Куки и токен в лог не пишутся.
 */
internal object VkCallLink {
    private const val UA =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/146.0.0.0 Mobile Safari/537.36"
    private const val APP_ID = "6287487"
    private const val WEB_TOKEN = "https://login.vk.ru/?act=web_token"

    fun start(
        cookies: String,
        openConnection: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
        webTokenUrl: String = WEB_TOKEN,
        callUrls: (String) -> List<String> = { token ->
            listOf("api.vk.ru", "api.vk.com").map { host ->
                "https://$host/method/calls.start?v=5.276&access_token=${enc(token)}"
            }
        },
    ): Result<String> {
        val parsed = VkSessionVerifier.parseSessionInput(cookies)
            ?: return Result.failure(IllegalStateException("VK session is empty"))
        val ua = parsed.second.ifBlank { UA }
        var last = "VK"
        repeat(2) {
            val body = post(openConnection, webTokenUrl, "version=1&app_id=$APP_ID", parsed.first, ua)
            val token = body?.let { VkSessionVerifier.parseWebTokenResponse(it) }?.accessToken
            if (token.isNullOrBlank()) {
                last = "VK token"
                return@repeat
            }
            for (url in callUrls(token)) {
                val raw = get(openConnection, url, ua) ?: continue
                val parsedBody = parseStart(raw)
                if (parsedBody != null) return parsedBody
                last = "VK"
            }
        }
        return Result.failure(IllegalStateException(last))
    }

    /** Ошибка VK останавливает обход хостов. Пустой join_link — пробуем следующий хост. */
    internal fun parseStart(raw: String): Result<String>? {
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val err = obj.optJSONObject("error")
        if (err != null) {
            return Result.failure(
                IllegalStateException("VK ${err.optInt("error_code")}: ${err.optString("error_msg")}"),
            )
        }
        val link = obj.optJSONObject("response")?.optString("join_link").orEmpty()
        return if (link.isNotEmpty()) Result.success(link) else null
    }

    private fun post(
        openConnection: (URL) -> HttpURLConnection,
        url: String,
        body: String,
        cookie: String,
        ua: String,
    ): String? = exchange(openConnection, url, "POST", body, cookie, ua)

    private fun get(openConnection: (URL) -> HttpURLConnection, url: String, ua: String): String? =
        exchange(openConnection, url, "GET", null, "", ua)

    private fun exchange(
        openConnection: (URL) -> HttpURLConnection,
        url: String,
        method: String,
        body: String?,
        cookie: String,
        ua: String,
    ): String? = runCatching {
        val conn = openConnection(URL(url)).apply {
            requestMethod = method
            instanceFollowRedirects = false
            connectTimeout = 12_000
            readTimeout = 12_000
            setRequestProperty("Accept", "*/*")
            setRequestProperty("Origin", "https://vk.ru")
            setRequestProperty("Referer", "https://vk.ru/")
            setRequestProperty("User-Agent", ua)
            if (cookie.isNotEmpty()) setRequestProperty("Cookie", cookie)
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                outputStream.use { it.write(body.toByteArray()) }
            }
        }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) null else text.ifBlank { null }
    }.getOrNull()

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
}
