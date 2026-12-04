package com.freeturn.app.ui.screens.okauth

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OkSignInTest {
    @Test
    fun signedInOnlyAfterLeavingGuestAndLoginPages() {
        val c = "JSESSIONID=x; AUTHCODE=y"
        assertTrue(isOkSignedIn("https://ok.ru/feed", c))
        assertTrue(isOkSignedIn("https://m.ok.ru/", c))
        assertFalse(isOkSignedIn("https://ok.ru/dk?st.cmd=anonymMain&st.redirect=%2Fjoincall%2Fx", c))
        assertFalse(isOkSignedIn("https://ok.ru/dk?st.cmd=userLogin", c))
        assertFalse(isOkSignedIn("https://evil.example/feed", c))
        assertFalse(isOkSignedIn("https://ok.ru/feed", ""))
    }
}
