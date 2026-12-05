package com.freeturn.app.ui.screens.captcha

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VkCaptchaTest {
    @Test
    fun `token from VK check response and redirect`() {
        assertEquals("abc", extractSuccessToken("""{"response":{"status":"OK","success_token":"abc"}}"""))
        assertEquals("t1", extractSuccessToken("https://id.vk.ru/done?x=1&success_token=t1#f"))
        assertNull(extractSuccessToken("""{"response":{"status":"ERROR"}}"""))
    }

    @Test
    fun `only VK https pages are shown`() {
        assertTrue(isVkCaptchaUrl("https://id.vk.ru/not_robot_captcha?session_token=x"))
        assertFalse(isVkCaptchaUrl("http://id.vk.ru/x"))
        assertFalse(isVkCaptchaUrl("https://vk.ru.evil.example/x"))
    }
}
