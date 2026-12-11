package app.tunned.vpn.core

import app.tunned.vpn.data.Server
import org.json.JSONArray
import org.json.JSONObject

/**
 * Конфиг Xray: TUN-inbound + локальный SOCKS (только для замеров через туннель) + outbound сервера.
 * Конфиги панели (JSON) берутся как есть, подменяются только inbounds и log.
 */
object ConfigBuilder {
    private val NON_PROXY = setOf("freedom", "direct", "blackhole", "block", "dns", "loopback")

    fun build(s: Server): String {
        val tun = JSONObject().put("tag", "tun-in").put("protocol", "tun")
            .put("settings", JSONObject().put("name", "xray0").put("MTU", 1500).put("userLevel", 0))
            .put("sniffing", JSONObject().put("enabled", true)
                .put("destOverride", JSONArray(listOf("http", "tls", "quic"))).put("routeOnly", true))
        val probe = JSONObject().put("tag", "probe-in").put("listen", "127.0.0.1").put("port", Session.port)
            .put("protocol", "socks")
            .put("settings", JSONObject().put("auth", "password").put("udp", false)
                .put("accounts", JSONArray().put(JSONObject().put("user", Session.user).put("pass", Session.pass))))

        val root = if (s.isFull) {
            JSONObject(s.config).also { pinProbeRoute(it) }
        } else {
            val lan = listOf("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "127.0.0.0/8", "169.254.0.0/16")
            JSONObject()
                .put("dns", JSONObject().put("servers", JSONArray(listOf("1.1.1.1", "8.8.8.8"))).put("queryStrategy", "UseIP"))
                .put("outbounds", JSONArray()
                    .put(JSONObject(s.config).put("tag", "proxy"))
                    .put(JSONObject().put("tag", "direct").put("protocol", "freedom"))
                    .put(JSONObject().put("tag", "block").put("protocol", "blackhole")))
                .put("routing", JSONObject().put("domainStrategy", "AsIs").put("rules", JSONArray()
                    .put(JSONObject().put("type", "field").put("ip", JSONArray(lan)).put("outboundTag", "direct"))))
        }
        root.put("log", JSONObject().put("loglevel", "warning"))
        root.put("inbounds", JSONArray().put(tun).put(probe))
        return root.toString()
    }

    /** Замеры через туннель должны идти именно через прокси-outbound, а не по правилам "direct" из конфига панели. */
    private fun pinProbeRoute(root: JSONObject) {
        val routing = root.optJSONObject("routing") ?: return
        val rules = routing.optJSONArray("rules") ?: return
        if (routing.optJSONArray("balancers") != null) return
        val outs = root.optJSONArray("outbounds") ?: return
        val tag = (0 until outs.length()).map { outs.getJSONObject(it) }
            .firstOrNull { it.optString("protocol") !in NON_PROXY }?.optString("tag").orEmpty()
        if (tag.isBlank()) return
        val merged = JSONArray().put(JSONObject().put("type", "field")
            .put("inboundTag", JSONArray().put("probe-in")).put("outboundTag", tag))
        for (i in 0 until rules.length()) merged.put(rules.get(i))
        routing.put("rules", merged)
    }
}
