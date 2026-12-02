package com.freeturn.app.domain.proxy

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Ссылка на звонок из уже сохранённой сессии родителя: web_token, затем calls.start.
 * Куки и токен в лог не пишутся.
 */
internal object VkCallLink {
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/146.0.0.0 Mobile Safari/537.36"
    private const val APP_ID = "6287487"

    fun start(cookies: String): Result<String> {
        val parsed = VkSessionVerifier.parseSessionInput(cookies)
            ?: return Result.failure(IllegalStateException("VK session is empty"))
        val ua = parsed.second.ifBlank { UA }
        var last = "VK"
        repeat(2) {
            val body = post(
                "https://login.vk.ru/?act=web_token",
                "version=1&app_id=$APP_ID",
                parsed.first,
                ua,
            )
            val token = body?.let { VkSessionVerifier.parseWebTokenResponse(it) }?.accessToken
            if (token.isNullOrBlank()) {
                last = "VK token"
                return@repeat
            }
            for (host in listOf("api.vk.ru", "api.vk.com")) {
                val raw = get(
                    "https://$host/method/calls.start?v=5.276&access_token=${enc(token)}",
                    ua,
                ) ?: continue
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

    private fun post(url: String, body: String, cookie: String, ua: String): String? =
        exchange(url, "POST", body, cookie, ua)

    private fun get(url: String, ua: String): String? = exchange(url, "GET", null, "", ua)

    private fun exchange(url: String, method: String, body: String?, cookie: String, ua: String): String? =
        runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 12_000
                readTimeout = 12_000
                setRequestProperty("User-Agent", ua)
                setRequestProperty("Accept", "application/json")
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
            if (code !in 200..299 && method == "GET") null else text.ifBlank { null }
        }.getOrNull()

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
}
