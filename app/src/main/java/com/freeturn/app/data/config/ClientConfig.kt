package com.freeturn.app.data.config

object VkLinkMode {
    const val SINGLE = "single"
    const val PARALLEL = "parallel"
    const val FALLBACK = "fallback"
    val VALUES = listOf(SINGLE, PARALLEL, FALLBACK)

    fun normalize(raw: String): String = if (raw in VALUES) raw else SINGLE
}

/** Сохранённые ссылки: список, а если его ещё нет — одна старая строка. */
fun ClientConfig.savedCallLinks(): List<String> {
    val listed = callLinks.map { it.trim() }.filter { it.isNotEmpty() }
    if (listed.isNotEmpty()) return listed
    val one = callLink.trim()
    return if (one.isEmpty()) emptyList() else listOf(one)
}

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
    val callLink: String = "",
    /** Дополнительные ссылки. Пустой список значит «только [callLink]». */
    val callLinks: List<String> = emptyList(),
    val linkMode: String = VkLinkMode.SINGLE,
    /** Сколько ссылок из списка отдать ядру в режиме параллельности. */
    val parallelLinkLimit: Int = 1,
    val provider: String = Provider.RELAY,
    val threads: Int = DEFAULT_THREADS,
    val streamsPerCred: Int = DEFAULT_STREAMS_PER_CRED,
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
