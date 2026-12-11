package app.tunned.vpn.vpn

import android.content.Context
import android.os.SystemClock
import app.tunned.vpn.core.Prober
import app.tunned.vpn.core.TunnelProbe
import app.tunned.vpn.data.Settings
import app.tunned.vpn.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Следит за реальным качеством соединения (запрос через туннель) и при устойчивой деградации
 * переключает сервер (Smart Server) или выполняет выбранное действие при потере связи.
 *
 * Защита от флаппинга: подтверждение несколькими циклами, кулдаун 5 мин, не больше 3 переключений за 30 мин,
 * сервер, с которого ушли, не рассматривается 10 мин, переход только при заметном выигрыше.
 */
object SmartMonitor {
    private const val COOLDOWN = 5 * 60_000L
    private const val WINDOW = 30 * 60_000L
    private const val MAX_SWITCHES = 3
    private const val BACK_OFF = 10 * 60_000L
    private const val RECONNECT_GAP = 60_000L

    private var job: Job? = null
    private val history = ArrayDeque<Long>()
    private val left = HashMap<String, Long>()
    private var lastSwitch = 0L
    private var lastReconnect = 0L

    fun start(ctx: Context, scope: CoroutineScope) {
        stop()
        job = scope.launch { loop(ctx.applicationContext) }
    }

    fun stop() {
        job?.cancel()
        job = null
        VpnController.latency.value = -1
    }

    private suspend fun quick(): Int {
        repeat(3) {
            val ms = withContext(Dispatchers.IO) { TunnelProbe.ping() }
            if (ms > 0) return ms
            delay(2000)
        }
        return -1
    }

    private suspend fun loop(ctx: Context) {
        delay(4000)
        val ok = ArrayDeque<Int>()
        var bad = 0
        var slow = 0
        while (currentCoroutineContext().isActive) {
            val set = Store.state.value.settings
            val ms = quick()
            VpnController.latency.value = ms
            if (ms < 0) {
                bad++; slow = 0
            } else {
                bad = 0
                val base = if (ok.size >= 5) ok.sorted()[ok.size / 2] else 0
                slow = if (base > 0 && ms > maxOf(800, base * 3)) slow + 1 else 0
                if (slow == 0) { ok.addLast(ms); if (ok.size > 20) ok.removeFirst() }
            }
            val down = bad >= 2
            if (down || slow >= 3) {
                handle(ctx, set, down)
                bad = 0; slow = 0
            }
            delay(set.checkSec * 1000L)
        }
    }

    private suspend fun handle(ctx: Context, set: Settings, down: Boolean) {
        if (set.smartServer && trySwitch(ctx, down)) return
        if (!down) return
        val now = SystemClock.elapsedRealtime()
        when (set.onLoss) {
            "reconnect" -> if (now - lastReconnect > RECONNECT_GAP) {
                lastReconnect = now
                Notifier.event(ctx, "Соединение потеряно", "Переподключаемся…")
                VpnController.start(ctx)
            }
            "disconnect" -> {
                Notifier.event(ctx, "Соединение потеряно", "VPN отключён")
                VpnController.stop(ctx)
            }
        }
    }

    private suspend fun trySwitch(ctx: Context, down: Boolean): Boolean {
        val now = SystemClock.elapsedRealtime()
        history.removeAll { now - it > WINDOW }
        if (now - lastSwitch < COOLDOWN || history.size >= MAX_SWITCHES) return false
        val st = Store.state.value
        val cur = st.selected() ?: return false
        left.entries.removeAll { now - it.value > BACK_OFF }
        val cands = st.servers.filter { it.id != cur.id && it.id !in left }
        if (cands.isEmpty()) return false

        val res = Prober.run(cands + cur, 4)
        val best = Prober.best(res.filterKeys { it != cur.id }, cands) ?: return false
        val cp = res[cur.id]
        val bp = res.getValue(best.id)
        val worth = down || cp == null || !cp.available || (bp.score < cp.score * 0.7 && cp.score - bp.score > 40)
        if (!worth) return false

        left[cur.id] = now
        history.addLast(now)
        lastSwitch = now
        Store.update { it.copy(selectedId = best.id) }
        Notifier.event(ctx, "Сервер переключён", "${cur.title} → ${best.title}" + if (down) " (нет связи)" else " (деградация соединения)")
        VpnController.start(ctx)
        return true
    }
}
