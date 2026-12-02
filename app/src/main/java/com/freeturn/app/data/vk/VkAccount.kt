package com.freeturn.app.data.vk

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLDecoder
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

object VkOAuth {
    /** Same implicit flow as the iOS app: oauth.vk.ru, client 6287487, scope calls. */
    const val AUTHORIZE =
        "https://oauth.vk.ru/authorize?client_id=6287487&scope=calls&response_type=token"

    /** `oauth.vk.ru/blank.html`, with or without the token fragment. */
    fun isRedirect(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.host == "oauth.vk.ru" && uri.path == "/blank.html"
    }

    /** Token from `oauth.vk.ru/blank.html#access_token=…`. Anything else is not the redirect. */
    fun token(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (!isRedirect(url)) return null
        val fragment = uri.rawFragment ?: return null
        for (part in fragment.split('&')) {
            val i = part.indexOf('=')
            if (i <= 0 || part.substring(0, i) != "access_token") continue
            return part.substring(i + 1).takeIf { it.isNotEmpty() }
        }
        return null
    }
}

object VkWeb {
    /** http(s) stays in the page. about:blank, vk:// and intent:// must not replace it. */
    fun loadsInPage(url: String): Boolean {
        val scheme = runCatching { URI(url).scheme }.getOrNull()?.lowercase()
        return scheme == "http" || scheme == "https"
    }

    /** http(s) browser_fallback_url from an intent:// link. */
    fun intentFallback(intentUrl: String): String? {
        val marker = "S.browser_fallback_url="
        val start = intentUrl.indexOf(marker)
        if (start < 0) return null
        val from = start + marker.length
        val end = intentUrl.indexOf(';', from).let { if (it < 0) intentUrl.length else it }
        val decoded = runCatching { URLDecoder.decode(intentUrl.substring(from, end), "UTF-8") }.getOrNull()
        return decoded?.takeIf { loadsInPage(it) }
    }
}

object VkCalls {
    sealed interface Start {
        data class Link(val url: String) : Start
        data class Failed(val message: String) : Start
    }

    /** `calls.start` on api.vk.ru, then api.vk.com. A VK error stops the walk. */
    fun startCall(accessToken: String): Start {
        for (host in listOf("api.vk.ru", "api.vk.com")) {
            val raw = get("https://$host/method/calls.start?v=5.276&access_token=${enc(accessToken)}")
                ?: continue
            return parseStart(raw)
        }
        return Start.Failed("network")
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

    private fun get(url: String): String? = exchange(url)

    private fun exchange(url: String): String? =
        runCatching {
            val conn = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 20_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/json")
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
