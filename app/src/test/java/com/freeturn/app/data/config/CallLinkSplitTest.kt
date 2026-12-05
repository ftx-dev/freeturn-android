package com.freeturn.app.data.config

import com.freeturn.app.data.share.FreeturnLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallLinkSplitTest {

    private val vk = "https://vk.com/call/join/abc"
    private val ok = "https://ok.ru/videochat/123"
    private val tm = "https://telemost.yandex.ru/j/11122233344455"

    @Test
    fun `split by separators and glued schemes`() {
        assertEquals(listOf(vk, ok, tm), CallLinkSplit.split("$vk\n$ok, $tm"))
        assertEquals(listOf(vk, ok), CallLinkSplit.split("$vk$ok")) // вставка в однострочное поле
        assertEquals(listOf(vk), CallLinkSplit.split(" $vk ;$vk "))
    }

    @Test
    fun `links go to services by domain`() {
        val cfg = ClientConfig(providerOrigin = ProviderOrigin.OK)
            .withCallLinksByDomain(listOf(vk, ok, tm, "https://example.com/x"), ProviderOrigin.OK)
        assertEquals(listOf(vk), cfg.callLinksFor(ProviderOrigin.VK))
        assertEquals(listOf(ok), cfg.callLinksFor(ProviderOrigin.OK))
        assertEquals(listOf(tm), cfg.callLinksFor(ProviderOrigin.TELEMOST))
        assertEquals(ProviderOrigin.OK, cfg.providerOrigin)
    }

    @Test
    fun `active service switches when its own links are gone`() {
        val cfg = ClientConfig(providerOrigin = ProviderOrigin.OK, okCallLinks = listOf(ok))
            .withCallLinksByDomain(listOf(tm), ProviderOrigin.OK)
        assertTrue(cfg.callLinksFor(ProviderOrigin.OK).isEmpty())
        assertEquals(ProviderOrigin.TELEMOST, cfg.providerOrigin)
    }

    @Test
    fun `one link stays freeturn, several become freeturnx`() {
        val one = FreeturnLink(provider = "vk", peer = "1.2.3.4:56000", callLinks = listOf(tm))
        assertTrue(one.encode().startsWith("freeturn://"))
        val many = FreeturnLink(provider = "vk", peer = "1.2.3.4:56000", callLink = vk, callLinks = listOf(vk, ok, tm))
        val encoded = many.encode()
        assertTrue(encoded.startsWith("freeturnx://"))
        val parsed = FreeturnLink.parse(encoded).getOrThrow()
        assertEquals(listOf(vk, ok, tm), parsed.allCallLinks)
        assertEquals(vk, parsed.callLink)
        assertTrue(FreeturnLink.looksLikeLink(encoded))
        val foreign = many.copy(callLinks = listOf(vk, "https://example.com/c")).encode()
        assertTrue(FreeturnLink.parse(foreign).isFailure)
    }

    @Test
    fun `workspace links are their own service without account`() {
        val ws = "https://calls.myteam.mail.ru/join/Abc_1"
        assertEquals(ProviderOrigin.WORKSPACE, ProviderOrigin.fromLink(ws))
        val cfg = ClientConfig(providerOrigin = ProviderOrigin.VK).withCallLinksByDomain(listOf(vk, ws), ProviderOrigin.VK)
        assertEquals(listOf(ws), cfg.callLinksFor(ProviderOrigin.WORKSPACE))
        assertEquals(listOf(vk), cfg.callLinksFor(ProviderOrigin.VK))
        val active = cfg.copy(provider = Provider.RELAY, providerOrigin = ProviderOrigin.WORKSPACE)
        assertTrue(!active.needsVkAccount && !active.needsOkAccount)
    }
}
