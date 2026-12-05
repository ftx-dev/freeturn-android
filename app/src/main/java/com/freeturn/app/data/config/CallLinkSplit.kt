package com.freeturn.app.data.config

/**
 * Несколько ссылок на звонки из одного ввода: через пробел, перенос строки, запятую
 * или точку с запятой. Сервис каждой - по домену; голый код звонка - [fallback].
 */
object CallLinkSplit {
    private val SEPARATORS = Regex("[\\s,;]+")
    // Однострочное поле склеивает вставку без разделителя: режем и перед каждой схемой.
    private val SCHEME_START = Regex("(?i)(?<=\\S)(?=https?://)")

    fun split(raw: String): List<String> =
        raw.replace(SCHEME_START, " ").split(SEPARATORS)
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    fun byOrigin(links: List<String>, fallback: String): Map<String, List<String>> =
        links.groupBy { ProviderOrigin.fromLink(it) ?: fallback }
}

/**
 * Раскладывает ссылки по сервисам. Набор [fallback] (сервиса, который редактируется)
 * заменяется всегда, даже пустым; наборы других сервисов - только если для них есть
 * ссылки. Если у [fallback] ссылок не осталось, активным становится первый сервис со
 * ссылками. Ссылки чужих доменов ядро не обслужит - они отбрасываются.
 */
fun ClientConfig.withCallLinksByDomain(links: List<String>, fallback: String): ClientConfig {
    val groups = CallLinkSplit.byOrigin(links.filterNot(ProviderOrigin::isForeignLink), fallback)
    var cfg = withCallLinks(fallback, groups[fallback].orEmpty())
    for ((origin, list) in groups) if (origin != fallback) cfg = cfg.withCallLinks(origin, list)
    val origin = if (groups[fallback].isNullOrEmpty()) groups.keys.firstOrNull() ?: fallback else fallback
    return cfg.copy(providerOrigin = origin)
}

/** Все сохранённые ссылки всех сервисов: VK, OK, Телемост. */
fun ClientConfig.allCallLinks(): List<String> =
    ProviderOrigin.VALUES.flatMap { callLinksFor(it) }.distinct()
