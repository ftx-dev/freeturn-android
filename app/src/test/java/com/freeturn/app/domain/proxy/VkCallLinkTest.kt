package com.freeturn.app.domain.proxy

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

class VkCallLinkTest {
    @Test
    fun parseStartReadsJoinLink() {
        val ok = VkCallLink.parseStart("""{"response":{"join_link":"https://vk.ru/call/join/abc"}}""")
        assertEquals("https://vk.ru/call/join/abc", ok?.getOrNull())
    }

    @Test
    fun parseStartStopsOnVkError() {
        val err = VkCallLink.parseStart("""{"error":{"error_code":5,"error_msg":"no"}}""")
        assertTrue(err?.isFailure == true)
        assertTrue(err?.exceptionOrNull()?.message?.contains("5") == true)
    }

    @Test
    fun parseStartSkipsMalformedBody() {
        assertEquals(null, VkCallLink.parseStart("not-json"))
        assertEquals(null, VkCallLink.parseStart("""{"response":{}}"""))
    }

    @Test
    fun startUsesTheAccessTokenFromWebToken() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        var seenToken = ""
        var callsCookie = "unset"
        server.createContext("/web_token") { exchange ->
            val ua = exchange.requestHeaders.getFirst("User-Agent").orEmpty()
            val resp = if (ua == "SessionUA/1") {
                """{"type":"okay","data":{"access_token":"vk1.a.from-api","user_id":7}}"""
            } else {
                """{"type":"error"}"""
            }
            val bytes = resp.toByteArray()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.createContext("/calls.start") { exchange ->
            seenToken = exchange.requestURI.query.orEmpty()
                .split("&")
                .firstOrNull { it.startsWith("access_token=") }
                ?.substringAfter("=")
                ?.let { URLDecoder.decode(it, StandardCharsets.UTF_8) }
                .orEmpty()
            callsCookie = exchange.requestHeaders.getFirst("Cookie") ?: ""
            val resp = """{"response":{"join_link":"https://vk.ru/call/join/minted"}}"""
            val bytes = resp.toByteArray()
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            val result = VkCallLink.start(
                cookies = """{"cookies":"remixsid=sidvalue12","ua":"SessionUA/1"}""",
                webTokenUrl = "$base/web_token",
                callUrls = { token ->
                    listOf("$base/calls.start?v=5.276&access_token=${java.net.URLEncoder.encode(token, "UTF-8")}")
                },
            )
            assertEquals("https://vk.ru/call/join/minted", result.getOrNull())
            assertEquals("vk1.a.from-api", seenToken)
            assertEquals("", callsCookie)
        } finally {
            server.stop(0)
        }
    }
}
