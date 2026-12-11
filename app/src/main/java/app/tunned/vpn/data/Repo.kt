package app.tunned.vpn.data

import android.content.Context
import android.net.Uri
import app.tunned.vpn.core.GeoFiles
import app.tunned.vpn.core.Prober
import app.tunned.vpn.core.TunnelProbe
import app.tunned.vpn.util.Fmt
import app.tunned.vpn.util.IconSwitcher
import app.tunned.vpn.vpn.Notifier
import app.tunned.vpn.vpn.VpnController
import app.tunned.vpn.vpn.VpnState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

object Repo {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val busy = MutableStateFlow(0)
    val optimizing = MutableStateFlow(false)
    val progress = MutableStateFlow(0 to 0)

    private fun job(block: suspend () -> Unit) = scope.launch {
        busy.update { it + 1 }
        try {
            block()
        } catch (t: Throwable) {
            messages.tryEmit("Ошибка: ${t.message ?: t.javaClass.simpleName}")
        } finally {
            busy.update { it - 1 }
        }
    }

    // ---------- разбор ссылок (вставка / deep link) ----------
    private sealed interface Parsed {
        class Sub(val url: String) : Parsed
        class Fail(val msg: String) : Parsed
    }

    private val WRAPPER = Regex("^(install-config|import-remote-profile|subscription|subscribe|install|import|add|sub)(?=[/?])/?")
    private val APP_SCHEMES = setOf("happ", "incy", "tunned", "v2raytun", "sing-box", "clash", "hiddify", "karing", "streisand")
    private const val ONLY_TUNNED = "Клиент принимает только подписки Tunned VPN (ссылка вида https://…)"

    private fun classify(rawIn: String): Parsed {
        val raw = rawIn.trim()
        if (raw.isEmpty()) return Parsed.Fail("Ссылка пустая")
        val scheme = raw.substringBefore("://", "").lowercase()
        return when {
            scheme == "http" || scheme == "https" -> Parsed.Sub(raw)
            scheme in APP_SCHEMES -> {
                var p = raw.substringAfter("://")
                if (p.startsWith("crypt")) {
                    return Parsed.Fail("Зашифрованные ссылки (happ://crypt…) расшифровать нельзя — возьмите обычную ссылку подписки")
                }
                WRAPPER.find(p)?.let { p = p.substring(it.range.last + 1) }
                if (p.startsWith("?")) Uri.parse("http://x/$p").getQueryParameter("url")?.let { p = it }
                if (p.startsWith("http%3A", true) || p.startsWith("https%3A", true)) p = Uri.decode(p)
                if (!p.contains("://")) {
                    runCatching { String(app.tunned.vpn.data.LinkParser.b64(p)) }.getOrNull()?.takeIf { it.contains("://") }?.let { p = it }
                }
                if (p == raw) Parsed.Fail(ONLY_TUNNED) else classify(p)
            }
            else -> Parsed.Fail(ONLY_TUNNED)
        }
    }

    fun importText(raw: String) = job {
        when (val c = classify(raw)) {
            is Parsed.Fail -> messages.tryEmit(c.msg)
            is Parsed.Sub -> {
                val p = load(c.url, Store.state.value.providers.firstOrNull { it.url == c.url })
                upsert(p)
                val n = p.servers.size
                messages.tryEmit("«${p.title}»: $n ${Fmt.plural(n, "сервер", "сервера", "серверов")}")
            }
        }
    }

    private fun load(url: String, old: Provider?): Provider {
        val set = Store.state.value.settings
        var f: Subscription.Fetched? = null
        var err: Throwable? = null
        // панель отдаёт формат по User-Agent: если со своим UA серверов нет — пробуем UA INCY и Happ
        for (ua in listOf(set.userAgent, "INCY/4.0.3/android", "Happ/3.0.0").distinct()) {
            try {
                val r = Subscription.fetch(url, ua, set.sendHwid)
                f = r
                if (r.servers.isNotEmpty()) break
            } catch (t: Throwable) {
                err = t
            }
        }
        val fetched = f ?: throw (err ?: IllegalStateException("не удалось получить подписку"))
        TunnedPolicy.check(url, fetched.title.ifBlank { old?.title.orEmpty() })?.let { throw IllegalStateException(it) }
        val id = old?.id ?: md5(url).take(12)
        val servers = Subscription.withIds(id, fetched.servers)
        if (servers.isEmpty()) throw IllegalStateException("в подписке нет поддерживаемых серверов")
        return Provider(
            id = id, url = url, title = fetched.title.ifBlank { old?.title.orEmpty() },
            used = fetched.used, total = fetched.total, expire = fetched.expire, announce = fetched.announce,
            supportUrl = fetched.support, webUrl = fetched.web, updateHours = fetched.updateHours,
            updatedAt = System.currentTimeMillis(), servers = servers,
        )
    }

    private fun upsert(p: Provider) = Store.update { st ->
        val ps = if (st.providers.any { it.id == p.id }) st.providers.map { if (it.id == p.id) p else it } else st.providers + p
        st.copy(providers = ps, selectedId = keepSelection(st.selectedId, ps))
    }

    private fun keepSelection(sel: String?, ps: List<Provider>): String? =
        sel?.takeIf { id -> ps.any { p -> p.servers.any { it.id == id } } }
            ?: ps.firstOrNull { it.servers.isNotEmpty() }?.servers?.first()?.id

    fun refresh(id: String) = job {
        val p = Store.state.value.providers.firstOrNull { it.id == id && it.url.isNotEmpty() } ?: return@job
        val n = load(p.url, p)
        upsert(n)
        messages.tryEmit("«${n.title}» обновлена")
        afterUpdate()
    }

    fun refreshAll() = job {
        Store.state.value.providers.filter { it.url.isNotEmpty() }.forEach { p ->
            runCatching { upsert(load(p.url, p)) }.onFailure { messages.tryEmit("«${p.title}»: ${it.message}") }
        }
        messages.tryEmit("Подписки обновлены")
        afterUpdate()
    }

    private suspend fun afterUpdate() {
        if (Store.state.value.settings.pingOnUpdate) Prober.run(Store.state.value.servers, 3)
    }

    /** Обновляет подписки: все (force) или только те, у которых вышел интервал из настроек. */
    private suspend fun refreshStale(force: Boolean, notify: Boolean) {
        val set = Store.state.value.settings
        val now = System.currentTimeMillis()
        var updated = 0
        Store.state.value.providers.filter { it.url.isNotEmpty() && (force || now - it.updatedAt > set.updateHours * 3_600_000L) }
            .forEach { p -> runCatching { upsert(load(p.url, p)); updated++ } }
        if (updated > 0) {
            if (notify && set.notifyUpdates) Notifier.event(Store.ctx, "Подписка обновлена", "Серверов: ${Store.state.value.servers.size}")
            afterUpdate()
        }
    }

    /** Вызывается при открытии приложения: обновление и пинг по настройкам провайдера. */
    fun onAppOpen() {
        val set = Store.state.value.settings
        job {
            if (set.updateOnLaunch) refreshStale(force = true, notify = true)
            else if (set.autoUpdate) refreshStale(force = false, notify = true)
            if (set.pingOnLaunch) Prober.run(Store.state.value.servers, 3)
        }
    }

    private var loopStarted = false

    /** Автообновление, пока жив процесс приложения (в том числе пока работает VPN-сервис). */
    fun startAutoUpdate() {
        if (loopStarted) return
        loopStarted = true
        scope.launch {
            while (true) {
                delay(10 * 60_000L)
                if (Store.state.value.settings.autoUpdate) runCatching { refreshStale(force = false, notify = true) }
            }
        }
    }

    fun delete(id: String) = Store.update { st ->
        val ps = st.providers.filterNot { it.id == id }
        st.copy(providers = ps, selectedId = keepSelection(st.selectedId, ps))
    }

    // ---------- серверы ----------
    fun select(ctx: Context, s: Server) {
        Store.update { it.copy(selectedId = s.id) }
        val v = VpnController.state.value
        if (v is VpnState.On || v is VpnState.Connecting) VpnController.start(ctx) // перезапуск туннеля на новый сервер
    }

    fun toggleFavorite(id: String) = Store.update {
        it.copy(favorites = if (id in it.favorites) it.favorites - id else it.favorites + id)
    }

    /** Быстрые замеры списка серверов (для отображения пинга и стабильности). */
    fun ping(servers: List<Server>) {
        scope.launch { Prober.run(servers, 3) }
    }

    /** Полная оптимизация: N замеров всех серверов, выбор лучшего по задержке + джиттеру + потерям. */
    fun optimize(ctx: Context, apply: Boolean) = job {
        if (optimizing.value) return@job
        optimizing.value = true
        try {
            val servers = Store.state.value.servers
            if (servers.isEmpty()) { messages.tryEmit("Нет серверов для проверки"); return@job }
            progress.value = 0 to servers.size
            val res = Prober.run(servers, Store.state.value.settings.samples) { d, t -> progress.value = d to t }
            val best = Prober.best(res, servers)
            when {
                best == null -> messages.tryEmit("Ни один сервер не отвечает")
                apply -> { select(ctx, best); messages.tryEmit("Выбран лучший сервер: ${best.title}") }
                else -> messages.tryEmit("Лучший сервер: ${best.title}")
            }
        } finally {
            optimizing.value = false
        }
    }

    /** Кнопка «Проверить»: при подключении — реальная задержка через туннель, иначе TCP-замер сервера. */
    fun check(s: Server) {
        scope.launch {
            if (VpnController.state.value is VpnState.On) {
                val ms = TunnelProbe.ping()
                messages.tryEmit(if (ms > 0) "Через туннель: $ms мс" else "Через туннель ответа нет")
            } else {
                val p = Prober.probe(s, 4)
                Store.setProbe(p)
                messages.tryEmit(if (p.available) "${s.title}: ${p.medianMs} мс, потери ${p.lossPct}%" else "${s.title}: недоступен")
            }
        }
    }

    fun updateGeo(ctx: Context) = job {
        messages.tryEmit(if (GeoFiles.download(ctx)) "Гео-файлы обновлены" else "Не удалось скачать гео-файлы")
    }

    fun reset(ctx: Context) {
        VpnController.stop(ctx)
        IconSwitcher.set(ctx, "Avatar1")
        Store.update { AppState() }
    }
}
