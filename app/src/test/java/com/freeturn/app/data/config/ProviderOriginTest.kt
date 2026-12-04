package com.freeturn.app.data.config

import com.freeturn.app.data.server.ServerOpts
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderOriginTest {

    private val vk = "https://vk.ru/call/join/abcDEF123"
    private val ok = "https://ok.ru/joincall/X3T8KucfqITFpHZ4e9hthKS"

    @Test
    fun detectsServiceByDomain() {
        assertEquals(ProviderOrigin.VK, ProviderOrigin.fromLink(vk))
        assertEquals(ProviderOrigin.VK, ProviderOrigin.fromLink("https://vk.com/call/join/x"))
        assertEquals(ProviderOrigin.VK, ProviderOrigin.fromLink("vk.ru/call/join/x"))
        assertEquals(ProviderOrigin.VK, ProviderOrigin.fromLink("https://m.VK.com/call/join/x"))
        assertEquals(ProviderOrigin.OK, ProviderOrigin.fromLink(ok))
        assertEquals(ProviderOrigin.OK, ProviderOrigin.fromLink("  ok.ru/joincall/x "))
        assertEquals(ProviderOrigin.OK, ProviderOrigin.fromLink("https://m.odnoklassniki.ru/joincall/x"))
        assertEquals(ProviderOrigin.TELEMOST, ProviderOrigin.fromLink("https://telemost.yandex.ru/j/52184290385408"))
        assertEquals(ProviderOrigin.TELEMOST, ProviderOrigin.fromLink("telemost.yandex.com/j/x"))
    }

    @Test
    fun lookalikeDomainsAreForeign() {
        for (bad in listOf(
            "https://notvk.ru/call/join/x", "https://vk.ru.evil.com/call/join/x",
            "https://evil.com/?u=ok.ru/joincall/x", "https://ok.ru@evil.com/joincall/x",
            "ftp://ok.ru/joincall/x",
        )) {
            assertNull(bad, ProviderOrigin.fromLink(bad))
            assertTrue(bad, ProviderOrigin.isForeignLink(bad) || ProviderOrigin.hostOf(bad) == null)
        }
        assertTrue(ProviderOrigin.isForeignLink("https://evil.com/call/join/x"))
    }

    @Test
    fun bareCodeIsNotALink() {
        assertNull(ProviderOrigin.fromLink("abcDEF123"))
        assertFalse(ProviderOrigin.isForeignLink("abcDEF123"))
        assertFalse(ProviderOrigin.isForeignLink(""))
    }

    @Test
    fun legacyAndUnknownValuesNormalizeToVk() {
        assertEquals(ProviderOrigin.VK, ProviderOrigin.normalize(null))
        assertEquals(ProviderOrigin.VK, ProviderOrigin.normalize(""))
        assertEquals(ProviderOrigin.VK, ProviderOrigin.normalize("x"))
        assertEquals(ProviderOrigin.OK, ProviderOrigin.normalize("ok.ru"))
        assertEquals(ProviderOrigin.TELEMOST, ProviderOrigin.normalize("telemost.yandex.ru"))
        assertEquals(ProviderOrigin.OK, ClientConfig().providerOrigin)
    }

    @Test
    fun linkSetsNeverMix() {
        val cfg = ClientConfig(providerOrigin = ProviderOrigin.VK)
            .withCallLinks(ProviderOrigin.VK, listOf(vk, " "))
            .withCallLinks(ProviderOrigin.OK, listOf(ok))
        assertEquals(listOf(vk), cfg.callLinksFor(ProviderOrigin.VK))
        assertEquals(listOf(ok), cfg.callLinksFor(ProviderOrigin.OK))
        assertEquals(listOf(vk), cfg.savedCallLinks())
        assertEquals(listOf(ok), cfg.copy(providerOrigin = ProviderOrigin.OK).savedCallLinks())
        assertEquals(vk, cfg.callLink)
    }

    @Test
    fun vkAccountOnlyForVkRelay() {
        assertTrue(ClientConfig(provider = Provider.RELAY, providerOrigin = ProviderOrigin.VK).needsVkAccount)
        assertFalse(ClientConfig(provider = Provider.RELAY, providerOrigin = ProviderOrigin.OK).needsVkAccount)
        assertFalse(ClientConfig(provider = Provider.DIRECT, providerOrigin = ProviderOrigin.VK).needsVkAccount)
    }

    @Test
    fun coreJsonCarriesOriginOnlyForRelay() {
        val cfg = ClientConfig(serverAddress = "1.2.3.4:56000", providerOrigin = ProviderOrigin.OK)
            .withCallLinks(ProviderOrigin.VK, listOf(vk))
            .withCallLinks(ProviderOrigin.OK, listOf(ok))
        val json = Json.parseToJsonElement(cfg.toCoreJson(ServerOpts(), null)).jsonObject
        assertEquals("ok.ru", json["providerOrigin"]!!.jsonPrimitive.content)
        assertEquals(listOf(ok), json["vk"]!!.jsonObject["links"]!!.jsonArray.map { it.jsonPrimitive.content })

        val direct = Json.parseToJsonElement(
            cfg.copy(provider = Provider.DIRECT).toCoreJson(ServerOpts(), null)
        ).jsonObject
        assertFalse(direct.containsKey("providerOrigin"))
    }

    @Test
    fun `telemost keeps a single link and leaves other sets alone`() {
        val cfg = ClientConfig(okCallLinks = listOf("https://ok.ru/joincall/a"))
            .withCallLinks(ProviderOrigin.TELEMOST, listOf("https://telemost.yandex.ru/j/1", " https://telemost.yandex.ru/j/2 "))
        assertEquals(listOf("https://telemost.yandex.ru/j/1"), cfg.telemostCallLinks)
        assertEquals(listOf("https://ok.ru/joincall/a"), cfg.okCallLinks)
    }
}
