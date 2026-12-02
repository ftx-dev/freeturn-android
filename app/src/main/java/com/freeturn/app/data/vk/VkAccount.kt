package com.freeturn.app.data.vk

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

/** Logged-in VK session. [header] is the Cookie value the core sends. */
data class VkLogin(val header: String, val expiresAt: Long) {
    fun usable(now: Long = System.currentTimeMillis()): String? =
        if (expiresAt > now) header else null
}

object VkCookies {
    // CookieManager does not expose expiry. A saved login is treated as live for two weeks;
    // a rejected web_token is the signal to sign in again.
    const val SOFT_TTL_MS = 14L * 24 * 60 * 60 * 1000

    fun header(remixsid: String, p: String): String? {
        val sid = remixsid.trim()
        val token = p.trim()
        if (sid.isEmpty() || token.isEmpty()) return null
        return "remixsid=$sid; p=$token"
    }

    fun fromCookieHeader(raw: String, now: Long = System.currentTimeMillis()): VkLogin? {
        val built = header(value(raw, "remixsid") ?: return null, value(raw, "p") ?: return null) ?: return null
        return VkLogin(built, now + SOFT_TTL_MS)
    }

    fun value(raw: String, name: String): String? =
        raw.split(';').firstNotNullOfOrNull { part ->
            val piece = part.trim()
            val i = piece.indexOf('=')
            if (i <= 0) return@firstNotNullOfOrNull null
            if (piece.substring(0, i).trim() == name) piece.substring(i + 1).trim().ifEmpty { null } else null
        }
}

class VkAccountStore(private val dir: File) {
    constructor(context: Context) : this(context.noBackupFilesDir)

    fun load(): VkLogin? {
        val file = File(dir, FILE)
        if (!file.isFile) return null
        return runCatching {
            val o = JSONObject(file.readText())
            VkLogin(o.getString("header"), o.getLong("expiresAt"))
        }.getOrNull()
    }

    fun save(login: VkLogin) {
        dir.mkdirs()
        val file = File(dir, FILE)
        file.writeText(JSONObject().put("header", login.header).put("expiresAt", login.expiresAt).toString())
    }

    fun clear() {
        File(dir, FILE).delete()
    }

    fun usableHeader(now: Long = System.currentTimeMillis()): String? = load()?.usable(now)

    private companion object {
        const val FILE = "vk-login.json"
    }
}

object VkCalls {
    sealed interface Start {
        data class Link(val url: String) : Start
        data class Failed(val message: String) : Start
    }

    fun startCall(cookieHeader: String): Start {
        val token = when (val minted = webToken(cookieHeader)) {
            is Start.Link -> minted.url
            is Start.Failed -> return minted
        }
        val raw = get("https://api.vk.ru/method/calls.start?v=5.276&access_token=${enc(token)}")
            ?: return Start.Failed("network")
        return parseStart(raw)
    }

    fun parseStart(body: String): Start {
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return Start.Failed("malformed")
        val err = obj.optJSONObject("error")
        if (err != null) {
            return Start.Failed("VK ${err.optInt("error_code", -1)}: ${err.optString("error_msg")}")
        }
        val link = obj.optJSONObject("response")?.optString("join_link").orEmpty()
        return if (link.isEmpty()) Start.Failed("malformed") else Start.Link(link)
    }

    fun parseToken(body: String): String? =
        runCatching { JSONObject(body).optJSONObject("data")?.optString("access_token") }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }

    private fun webToken(cookieHeader: String): Start {
        val body = "version=1&app_id=6287487".toByteArray()
        val raw = post("https://login.vk.ru/?act=web_token", body, cookieHeader)
            ?: return Start.Failed("network")
        val token = parseToken(raw) ?: return Start.Failed("rejected")
        return Start.Link(token)
    }

    private fun get(url: String): String? = exchange(url, "GET", null, null)

    private fun post(url: String, body: ByteArray, cookie: String): String? =
        exchange(url, "POST", body, cookie)

    private fun exchange(url: String, method: String, body: ByteArray?, cookie: String?): String? =
        runCatching {
            val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 20_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/json")
                if (cookie != null) setRequestProperty("Cookie", cookie)
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    outputStream.use { it.write(body) }
                }
            }
            try {
                val stream = if (conn.responseCode in 200..299) conn.inputStream else return null
                stream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
}
