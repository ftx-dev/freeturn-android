package com.freeturn.app.domain.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
