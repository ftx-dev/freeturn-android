package com.freeturn.app.data.config

object VkLinkMode {
    const val SINGLE = "single"
    const val PARALLEL = "parallel"
    const val FALLBACK = "fallback"
    val VALUES = listOf(SINGLE, PARALLEL, FALLBACK)

    fun normalize(raw: String): String = if (raw in VALUES) raw else SINGLE
}

/** Ссылки VK: список, а если его ещё нет — одна старая строка. */
fun ClientConfig.vkCallLinks(): List<String> {
    val listed = callLinks.map { it.trim() }.filter { it.isNotEmpty() }
    if (listed.isNotEmpty()) return listed
    val one = callLink.trim()
    return if (one.isEmpty()) emptyList() else listOf(one)
}

/** Ссылки сервиса [origin]; у VK и OK свои наборы, они не смешиваются. */
fun ClientConfig.callLinksFor(origin: String): List<String> = when (origin) {
    ProviderOrigin.OK -> okCallLinks.map { it.trim() }.filter { it.isNotEmpty() }
    ProviderOrigin.TELEMOST -> telemostCallLinks.map { it.trim() }.filter { it.isNotEmpty() }
    ProviderOrigin.WORKSPACE -> workspaceCallLinks.map { it.trim() }.filter { it.isNotEmpty() }
    else -> vkCallLinks()
}

/** Ссылки выбранного сервиса - их видит UI и получает ядро. */
fun ClientConfig.savedCallLinks(): List<String> = callLinksFor(providerOrigin)

/** Заменяет ссылки сервиса [origin], не трогая набор другого сервиса. */
fun ClientConfig.withCallLinks(origin: String, links: List<String>): ClientConfig {
    val cleaned = links.map { it.trim() }.filter { it.isNotEmpty() }
    return when (origin) {
        ProviderOrigin.OK -> copy(okCallLinks = cleaned)
        // Телемост - ровно одна ссылка, её источник - сервер.
        ProviderOrigin.TELEMOST -> copy(telemostCallLinks = cleaned.take(1))
        ProviderOrigin.WORKSPACE -> copy(workspaceCallLinks = cleaned)
        else -> copy(callLink = cleaned.firstOrNull().orEmpty(), callLinks = cleaned)
    }
}

/** Аккаунт VK нужен только реле VK. */
val ClientConfig.needsVkAccount: Boolean
    get() = provider == Provider.RELAY && providerOrigin == ProviderOrigin.VK

/** Аккаунт OK нужен реле OK: без входа OK не пускает в звонок по ссылке. */
val ClientConfig.needsOkAccount: Boolean
    get() = provider == Provider.RELAY && providerOrigin == ProviderOrigin.OK

/**
 * Что уходит в ядро.
 * Одна ссылка — только первая. Параллельно — не больше лимита и не больше списка.
 * Запасные — одна ссылка с индексом [fallbackIndex], следующую подставит сервис.
 */
fun linksSentToCore(
    links: List<String>,
    mode: String,
    parallelLimit: Int,
    fallbackIndex: Int,
): List<String> {
    if (links.isEmpty()) return listOf("")
    return when (VkLinkMode.normalize(mode)) {
        VkLinkMode.PARALLEL -> links.take(parallelLimit.coerceIn(1, links.size))
        VkLinkMode.FALLBACK -> listOf(links[fallbackIndex.coerceIn(0, links.lastIndex)])
        else -> listOf(links.first())
    }
}

data class ClientConfig(
    val serverAddress: String = "",
    /** Ссылка VK (исторически единственная). */
    val callLink: String = "",
    /** Ссылки VK. Пустой список значит «только [callLink]». */
    val callLinks: List<String> = emptyList(),
    val linkMode: String = VkLinkMode.SINGLE,
    /** Сколько ссылок из списка отдать ядру в режиме параллельности. */
    val parallelLinkLimit: Int = 1,
    val provider: String = Provider.RELAY,
    /** Сервис реле ([ProviderOrigin]); имеет смысл только при [Provider.RELAY]. */
    val providerOrigin: String = ProviderOrigin.DEFAULT,
    /** Ссылки OK Calls; [callLink]/[callLinks] - ссылки VK. */
    val okCallLinks: List<String> = emptyList(),
    /** Ссылки Яндекс Телемоста (анонимный вход). */
    val telemostCallLinks: List<String> = emptyList(),
    /** Гостевые ссылки VK WorkSpace (https://calls.myteam.mail.ru/join/...). */
    val workspaceCallLinks: List<String> = emptyList(),
    val threads: Int = DEFAULT_THREADS,
    val streamsPerCred: Int = DEFAULT_STREAMS_PER_CRED,
    /** Режим потока встречи Телемоста, [TelemostPerf]. */
    val telemostPerf: String = TelemostPerf.BALANCED,
    val useUdp: Boolean = false,
    val bond: Boolean = false,
    val localPort: String = DEFAULT_LOCAL_PORT,
    val debugMode: Boolean = false,
    val useCarrierDns: Boolean = true,
    val dnsMode: String = DnsMode.AUTO,
    val customDns: String = "",
    val syncServerSwitches: Boolean = true,
    val magicSwitch: Boolean = false,
    val magicTurn: String = "",
    val tunnelTransport: String = TunnelTransport.NONE,
    val wireGuardConfig: String = "",
    val wireGuardTunnelName: String = TunnelTransport.DEFAULT_TUNNEL_NAME,
    val splitTunnelMode: String = SplitTunnelMode.EXCLUDE,
    /**
     * Package-имена для include/exclude (разделители: запятая/пробел/перенос строки).
     * Пустой в exclude-режиме = дефолтный список рос-сервисов (см. [splitTunnelSelection]).
     */
    val splitTunnelApps: String = "",
    /** true - правила берутся из общего набора (AppPreferences.splitSharedFlow). */
    val splitTunnelShared: Boolean = false,
    val logsEnabled: Boolean = true,
    val clientId: String = ""
) {
    val wireGuardActive: Boolean
        get() = tunnelTransport == TunnelTransport.WIREGUARD && wireGuardConfig.isNotBlank()

    companion object {
        const val DEFAULT_LOCAL_PORT = "127.0.0.1:9000"
        const val DEFAULT_THREADS = 12
        // Без реле нет лимитов на аллокацию: второй поток только делит очередь и добавляет handshake.
        const val DIRECT_THREADS = 1
        const val DEFAULT_STREAMS_PER_CRED = 12
        // Не настройка, а константа транспорта: WG идёт поверх TURN (STUN-обёртка +
        // UDP + IP), дефолтные 1420 фрагментируются. 1280 - минимум IPv6, живёт везде.
        // Серверная сторона держит то же значение (install.sh, WG_MTU).
        const val WG_MTU = 1280
    }
}
