package com.freeturn.app.data.vk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VkAccountTest {
    @Test
    fun headerNeedsBothCookies() {
        assertNull(VkCookies.header("sid", " "))
        assertEquals("remixsid=sid; p=tok", VkCookies.header("sid", "tok"))
        val login = VkCookies.fromCookieHeader("remixlang=0; remixsid=sid; p=tok", now = 1_000)
        assertEquals("remixsid=sid; p=tok", login?.header)
        assertTrue(login!!.expiresAt > 1_000)
    }

    @Test
    fun storeRoundTripAndExpiry() {
        val dir = File.createTempFile("vk", "dir").apply { delete(); mkdirs() }
        val store = VkAccountStore(dir)
        assertNull(store.usableHeader())
        store.save(VkLogin("remixsid=sid; p=tok", 5_000))
        assertEquals("remixsid=sid; p=tok", store.usableHeader(4_000))
        assertNull(store.usableHeader(5_000))
        store.clear()
        assertNull(store.load())
    }

    @Test
    fun callStartParsesJoinLinkAndError() {
        val ok = VkCalls.parseStart("""{"response":{"join_link":"https://vk.ru/call/join/abc"}}""")
        assertEquals("https://vk.ru/call/join/abc", (ok as VkCalls.Start.Link).url)
        val err = VkCalls.parseStart("""{"error":{"error_code":5,"error_msg":"no"}}""")
        assertTrue((err as VkCalls.Start.Failed).message.startsWith("VK 5:"))
        assertEquals(
            "tok",
            VkOAuth.token("https://oauth.vk.ru/blank.html#access_token=tok&expires_in=0"),
        )
        assertNull(VkOAuth.token("https://oauth.vk.ru/blank.html"))
        assertNull(VkOAuth.token("https://id.vk.ru/auth#access_token=tok"))
        assertNull(VkOAuth.token("https://oauth.vk.com/blank.html#access_token=tok"))
    }
}
