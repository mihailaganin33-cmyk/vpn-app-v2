package app.tunned.vpn.core

import app.tunned.vpn.data.Probe
import app.tunned.vpn.data.Server
import app.tunned.vpn.data.Store
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.min

/**
 * Реальные замеры: N TCP-подключений к каждому серверу. Из них считаются задержка (медиана), джиттер,
 * потери и доступность. Оценка учитывает не только пинг: score = медиана + 2·джиттер + 8·потери%.
 */
object Prober {
    fun build(id: String, samples: Int, lat: List<Int>): Probe {
        val ok = lat.size
        val loss = (samples - ok) * 100 / samples
        val med = if (ok == 0) 0 else lat.sorted()[ok / 2]
        val jitter = if (ok < 2) 0 else lat.zipWithNext { a, b -> abs(a - b) }.average().toInt()
        val score = if (ok == 0) 1e9 else med + 2.0 * jitter + loss * 8.0
        val stability = if (ok == 0) 0 else (100 - loss * 2 - min(jitter, 100) / 2).coerceIn(0, 100)
        return Probe(id, samples, ok, med, jitter, loss, stability, score, System.currentTimeMillis())
    }

    private suspend fun sampleEndpoint(ep: String, samples: Int): List<Int> {
        val host = ep.substringBeforeLast(':')
        val port = ep.substringAfterLast(':').toIntOrNull() ?: 443
        val lat = ArrayList<Int>()
        repeat(samples) {
            val ms = Ping.once(host, port)
            if (ms > 0) lat += ms
            delay(60)
        }
        return lat
    }

    suspend fun probe(s: Server, samples: Int): Probe = coroutineScope {
        val n = samples.coerceAtLeast(2)
        // у "Автовыбора" несколько outbound — берём лучший из них
        val all = s.endpoints.map { ep -> async { sampleEndpoint(ep, n) } }.awaitAll()
        all.map { build(s.id, n, it) }.minByOrNull { it.score } ?: build(s.id, n, emptyList())
    }

    suspend fun run(servers: List<Server>, samples: Int, onProgress: (Int, Int) -> Unit = { _, _ -> }): Map<String, Probe> =
        coroutineScope {
            val out = HashMap<String, Probe>()
            val done = AtomicInteger(0)
            servers.chunked(6).forEach { chunk ->
                chunk.map { s ->
                    async {
                        val p = probe(s, samples)
                        Store.setProbe(p)
                        onProgress(done.incrementAndGet(), servers.size)
                        p
                    }
                }.awaitAll().forEach { out[it.serverId] = it }
            }
            out
        }

    /** Лучший доступный сервер по score. */
    fun best(probes: Map<String, Probe>, candidates: List<Server>): Server? =
        candidates.filter { probes[it.id]?.available == true }.minByOrNull { probes.getValue(it.id).score }
}
