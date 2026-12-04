package com.freeturn.app.domain.proxy

import com.freeturn.app.data.AppPreferences
import com.freeturn.app.data.config.ProviderOrigin
import com.freeturn.app.data.config.withCallLinks
import com.freeturn.app.data.server.Server
import com.freeturn.app.domain.ServerState
import com.freeturn.app.domain.server.applyOptions
import com.freeturn.app.domain.server.withApplied
import com.freeturn.app.domain.ssh.SshRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class ProxyOrchestrator(
    private val prefs: AppPreferences,
    private val launcher: ProxyServiceLauncher,
    private val sshRepository: SshRepository,
) {
    // Процессный scope: рестарт пары не должен рваться вместе с экраном (VM гибнет с
    // Activity) - между stop и start сервер остался бы погашенным.
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    // Два рестарта пары подряд не должны переплетать stop/start.
    private val pairMutex = Mutex()
    private var syncJob: Job? = null

    init {
        // Ссылку Телемоста задаёт сервер: каждый probe подтягивает её в профили этого хоста.
        scope.launch {
            sshRepository.serverState.collect { st ->
                (st as? ServerState.Known)?.takeIf { it.installed }?.let { syncTelemostLink(it.telemostLink) }
            }
        }
    }

    /**
     * Отложенный рестарт пары сервер+клиент после правки опций: правки летят пачками,
     * SSH-команда - одна. Новая правка переносит рестарт, но начатый не обрывает.
     */
    fun scheduleSync() {
        synchronized(this) {
            syncJob?.cancel()
            syncJob = scope.launch {
                delay(SYNC_DEBOUNCE_MS)
                withContext(NonCancellable) {
                    pairMutex.withLock {
                        if (!prefs.clientConfigFlow.first().syncServerSwitches) return@withLock
                        restartServerIfRunning()
                        restartProxyIfRunning()
                    }
                }
            }
        }
    }

    /** Рестарт пары сразу ("Применить"). [syncServer] false - сервер не трогаем. */
    fun restartPair(syncServer: Boolean) {
        scope.launch {
            pairMutex.withLock {
                if (syncServer) restartServerIfRunning()
                else sshRepository.logNote("рестарт сервера пропущен: синхронизация выключена")
                restartProxyIfRunning()
            }
        }
    }

    /** Переключение активного сервера: рантайм подтягивается к новому, не рвясь с экраном. */
    fun onActiveServerChanged(target: Server) {
        scope.launch {
            pairMutex.withLock {
                if (prefs.restartServerOnSwitchFlow.first()) restartServerIfRunning()
                sshRepository.activeSshConfig?.let { prev ->
                    if (prev.ip != target.ssh.ip || prev.port != target.ssh.port) {
                        sshRepository.disconnect()
                    }
                }
                restartProxyIfRunning()
            }
        }
    }

    suspend fun restartServerIfRunning() {
        val active = sshRepository.activeSshConfig
        if (active == null) {
            sshRepository.logNote("рестарт сервера пропущен: нет активной SSH-сессии")
            return
        }
        val server = prefs.serversSnapshot.first().active ?: return
        // Сессия должна вести на хост активного профиля: после смены профиля она ещё
        // может указывать на прошлый сервер - иначе рестартнём чужой хост.
        if (active.ip != server.ssh.ip || active.port != server.ssh.port) {
            sshRepository.logNote("рестарт сервера пропущен: SSH-сессия указывает на другой хост")
            return
        }
        val state = sshRepository.serverState.value
        val known = state as? ServerState.Known
        if (known?.running != true) {
            val reason = if (known != null) "сервер остановлен"
                else "состояние сервера ${state::class.simpleName}"
            sshRepository.logNote("рестарт сервера пропущен: $reason")
            return
        }
        val applied = sshRepository.applyServer(server.applyOptions()) ?: return
        saveApplied(server.withApplied(applied))
    }

    /**
     * Профили одного VPS (relay и direct из мастера) делят серверный конфиг: без синхронизации
     * второй остался бы со старым ключом/режимом и получил бы отлуп сервера.
     */
    suspend fun saveApplied(server: Server) {
        prefs.serversSnapshot.first().list
            .filter { it.id == server.id || it.ssh.sameHost(server.ssh) }
            .forEach { s ->
                prefs.updateServer(s.id) {
                    it.copy(
                        proxyListen = server.proxyListen,
                        proxyConnect = server.proxyConnect,
                        // obf-timing - пейсинг клиента, серверу его не шлём.
                        opts = server.opts.copy(obfTimingMs = it.opts.obfTimingMs),
                        client = it.client.copy(clientId = server.client.clientId)
                    )
                }
            }
    }

    fun restartProxyIfRunning() {
        launcher.restartIfRunning()
    }

    /** Правка ссылки Телемоста в приложении уходит на подключённый сервер (без его перезапуска). */
    fun pushTelemostLink(serverId: String?, link: String) {
        scope.launch {
            val ssh = sshRepository.activeSshConfig ?: return@launch
            val snap = prefs.serversSnapshot.first()
            val s = (serverId?.let { id -> snap.list.firstOrNull { it.id == id } } ?: snap.active)
                ?: return@launch
            if (!s.ssh.sameHost(ssh) || !s.client.syncServerSwitches) return@launch
            sshRepository.setTelemostLink(link)
        }
    }

    /**
     * Ссылка сервера перекрывает локальную во всех профилях этого хоста. Сервер без ссылки
     * получает ссылку активного профиля - иначе её не было бы ни у кого.
     */
    private suspend fun syncTelemostLink(serverLink: String) {
        val ssh = sshRepository.activeSshConfig ?: return
        val snap = prefs.serversSnapshot.first()
        val hostProfiles = snap.list.filter { it.ssh.sameHost(ssh) && it.client.syncServerSwitches }
        if (hostProfiles.isEmpty()) return
        if (serverLink.isBlank()) {
            val local = (snap.active?.takeIf { a -> hostProfiles.any { it.id == a.id } } ?: hostProfiles.first())
                .client.telemostCallLinks.firstOrNull()
            if (!local.isNullOrBlank()) sshRepository.setTelemostLink(local)
            return
        }
        var activeUsesIt = false
        hostProfiles.filter { it.client.telemostCallLinks.firstOrNull() != serverLink }.forEach { s ->
            prefs.updateServer(s.id) {
                it.copy(client = it.client.withCallLinks(ProviderOrigin.TELEMOST, listOf(serverLink)))
            }
            if (s.id == snap.activeId && s.client.providerOrigin == ProviderOrigin.TELEMOST) activeUsesIt = true
        }
        if (activeUsesIt) restartProxyIfRunning()
    }

    private companion object {
        const val SYNC_DEBOUNCE_MS = 600L
    }
}
