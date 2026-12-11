package app.tunned.vpn.data

import android.net.Uri
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Загрузка и разбор подписок в форматах Happ / INCY: base64-список ссылок, plain-ссылки, Xray-JSON. */
object Subscription {
    class Fetched(
        val title: String, val used: Long, val total: Long, val expire: Long,
        val announce: String, val support: String, val web: String,
        val updateHours: Int, val servers: List<Server>,
    )

    private val HEADER_KEYS = setOf(
        "profile-title", "subscription-userinfo", "announce", "support-url",
        "profile-web-page-url", "profile-update-interval",
    )

    fun fetch(url: String, ua: String, sendHwid: Boolean = true): Fetched {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", ua.ifBlank { DEFAULT_UA })
            c.setRequestProperty("Accept", "*/*")
            // Панели с лимитом устройств (HWID) требуют эти заголовки — Happ/INCY шлют их же
            if (sendHwid) {
                c.setRequestProperty("x-hwid", Store.hwid())
                c.setRequestProperty("x-device-os", "Android")
                c.setRequestProperty("x-ver-os", Build.VERSION.RELEASE)
                c.setRequestProperty("x-device-model", Build.MODEL)
            }
            val code = c.responseCode
            if (code !in 200..299) throw IOException("сервер ответил HTTP $code")
            val body = c.inputStream.bufferedReader().use { it.readText() }
            val h = HashMap<String, String>()
            for ((k, v) in c.headerFields) if (k != null && v.isNotEmpty()) h[k.lowercase()] = fixUtf8(v[0])
            return parse(url, body, h)
        } finally {
            c.disconnect()
        }
    }

    private fun fixUtf8(s: String): String =
        if (s.all { it.code < 256 } && s.any { it.code > 127 })
            String(s.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8) else s

    private fun decodeValue(s: String): String {
        val v = s.trim()
        return if (v.startsWith("base64:"))
            runCatching { String(LinkParser.b64(v.removePrefix("base64:"))) }.getOrDefault(v) else v
    }

    private fun parse(url: String, body: String, h: MutableMap<String, String>): Fetched {
        val servers = parseBody(body, h)
        fun hv(k: String) = decodeValue(h[k].orEmpty())
        val ui = h["subscription-userinfo"].orEmpty().split(';').mapNotNull { part ->
            val kv = part.split('=')
            if (kv.size == 2) kv[0].trim() to (kv[1].trim().toLongOrNull() ?: 0L) else null
        }.toMap()
        val fileName = Regex("filename\\*?=(?:UTF-8'')?\"?([^\";]+)")
            .find(h["content-disposition"].orEmpty())?.groupValues?.get(1)?.let { Uri.decode(it) }.orEmpty()
        val title = listOf(
            hv("profile-title"), fileName,
            Uri.decode(url.substringAfter('#', "")), Uri.parse(url).host.orEmpty(),
        ).firstOrNull { it.isNotBlank() }.orEmpty()
        return Fetched(
            title = title,
            used = (ui["upload"] ?: 0L) + (ui["download"] ?: 0L),
            total = ui["total"] ?: 0L,
            expire = ui["expire"] ?: 0L,
            announce = hv("announce"),
            support = hv("support-url"),
            web = hv("profile-web-page-url"),
            updateHours = (h["profile-update-interval"]?.trim()?.toIntOrNull() ?: 12).coerceIn(1, 168),
            servers = servers,
        )
    }

    private fun parseBody(body: String, h: MutableMap<String, String>): List<Server> {
        val t = body.trim().removePrefix("\uFEFF")
        if (t.startsWith("[") || t.startsWith("{")) {
            val arr = if (t.startsWith("[")) JSONArray(t) else JSONArray().put(JSONObject(t))
            return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { fromConfig(it, i) } }
        }
        var text = t
        if ("://" !in text) text = runCatching { String(LinkParser.b64(text)) }.getOrDefault(text)
        val out = ArrayList<Server>()
        for (raw in text.lines()) {
            val l = raw.trim()
            if (l.startsWith("#")) {
                val kv = l.removePrefix("#").trim()
                val k = kv.substringBefore(':').trim().lowercase()
                if (':' in kv && k in HEADER_KEYS) h.putIfAbsent(k, kv.substringAfter(':').trim())
            } else if (LinkParser.isShareLink(l)) {
                LinkParser.parse(l)?.let { out += it }
            }
        }
        return out
    }

    private val NON_PROXY = setOf("freedom", "direct", "blackhole", "block", "dns", "loopback")

    private fun endpoint(ob: JSONObject): String? {
        val st = ob.optJSONObject("settings") ?: return null
        val src = st.optJSONArray("vnext")?.optJSONObject(0)
            ?: st.optJSONArray("servers")?.optJSONObject(0)
            ?: if (st.has("address")) st else null
        return src?.let { "${it.optString("address")}:${it.optInt("port", 443)}" }
    }

    /** Полный Xray-конфиг (формат "xray-json" у Remnawave/Marzban) → сервер списка. */
    private fun fromConfig(cfg: JSONObject, idx: Int): Server? {
        val outs = cfg.optJSONArray("outbounds") ?: return null
        val proxies = (0 until outs.length()).map { outs.getJSONObject(it) }
            .filter { it.optString("protocol") !in NON_PROXY }
        val main = proxies.firstOrNull() ?: return null
        val ss = main.optJSONObject("streamSettings")
        var proto = main.optString("protocol")
        if (proto == "hysteria") proto = "hysteria2"
        val name = cfg.optString("remarks").ifBlank { main.optString("tag") }.ifBlank { "Server ${idx + 1}" }
        return Server(
            id = "",
            name = name,
            protocol = proto,
            network = ss?.optString("network").orEmpty().ifBlank { "tcp" }.uppercase(),
            security = ss?.optString("security").orEmpty().ifBlank { "none" }.uppercase(),
            endpoints = proxies.mapNotNull { endpoint(it) }.distinct(),
            config = cfg.toString(),
            isFull = true,
            source = "JSON",
        )
    }

    /** Стабильные id: переживают обновление подписки, чтобы не терять выбранный сервер. */
    fun withIds(providerId: String, list: List<Server>): List<Server> {
        val seen = HashMap<String, Int>()
        return list.map { s ->
            val key = "${s.name}|${s.endpoints.firstOrNull().orEmpty()}"
            val n = seen.merge(key, 1, Int::plus)!!
            s.copy(id = md5("$providerId|$key|$n").take(12))
        }
    }
}
