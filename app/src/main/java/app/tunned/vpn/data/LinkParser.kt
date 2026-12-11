package app.tunned.vpn.data

import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/** Разбор share-ссылок (vless/vmess/trojan/ss/hysteria2) в Xray outbound. */
object LinkParser {
    private val schemes = setOf("vless", "vmess", "trojan", "ss", "hysteria2", "hy2")

    fun isShareLink(s: String) = s.substringBefore("://", "").lowercase() in schemes

    fun b64(s: String): ByteArray {
        val t = s.filterNot { it.isWhitespace() }.replace('-', '+').replace('_', '/')
        return Base64.decode(t + "=".repeat((4 - t.length % 4) % 4), Base64.DEFAULT)
    }

    fun parse(link: String): Server? = runCatching { parseOrThrow(link.trim()) }.getOrNull()

    private class U(val user: String, val host: String, val port: Int, val q: Map<String, String>, val frag: String)

    private fun split(link: String): U {
        var rest = link.substringAfter("://")
        val frag = Uri.decode(rest.substringAfter('#', ""))
        rest = rest.substringBefore('#')
        val query = rest.substringAfter('?', "")
        rest = rest.substringBefore('?').trimEnd('/')
        val user = if ('@' in rest) Uri.decode(rest.substringBeforeLast('@')) else ""
        val hp = rest.substringAfterLast('@')
        val host: String
        val portStr: String
        if (hp.startsWith("[")) {
            host = hp.substringAfter('[').substringBefore(']')
            portStr = hp.substringAfter("]:", "")
        } else {
            host = hp.substringBeforeLast(':')
            portStr = if (':' in hp) hp.substringAfterLast(':') else ""
        }
        val port = portStr.takeWhile { it.isDigit() }.toIntOrNull() ?: 443
        val q = query.split('&').filter { '=' in it }
            .associate { it.substringBefore('=') to Uri.decode(it.substringAfter('=')) }
        return U(user, host, port, q, frag)
    }

    private fun stream(q: Map<String, String>): JSONObject {
        val net = (q["type"] ?: "tcp").let { if (it == "h2") "http" else it }
        val sec = q["security"] ?: "none"
        val s = JSONObject().put("network", net).put("security", sec)
        val sni = q["sni"] ?: q["peer"]
        when (sec) {
            "tls" -> s.put("tlsSettings", JSONObject().apply {
                sni?.let { put("serverName", it) }
                q["fp"]?.let { put("fingerprint", it) }
                q["alpn"]?.let { put("alpn", JSONArray(it.split(','))) }
                if (q["allowInsecure"] == "1" || q["insecure"] == "1") put("allowInsecure", true)
            })
            "reality" -> s.put("realitySettings", JSONObject().apply {
                put("serverName", sni ?: "")
                put("fingerprint", q["fp"] ?: "chrome")
                put("publicKey", q["pbk"] ?: "")
                put("shortId", q["sid"] ?: "")
                put("spiderX", q["spx"] ?: "")
            })
        }
        val path = q["path"] ?: "/"
        val host = q["host"]
        when (net) {
            "ws" -> s.put("wsSettings", JSONObject().put("path", path).apply {
                host?.let { put("headers", JSONObject().put("Host", it)) }
            })
            "grpc" -> s.put("grpcSettings", JSONObject()
                .put("serviceName", q["serviceName"] ?: "").put("multiMode", q["mode"] == "multi"))
            "httpupgrade" -> s.put("httpupgradeSettings", JSONObject().put("path", path).apply {
                host?.let { put("host", it) }
            })
            "xhttp", "splithttp" -> s.put("xhttpSettings", JSONObject().put("path", path)
                .put("mode", q["mode"] ?: "auto").apply { host?.let { put("host", it) } })
            "kcp" -> s.put("kcpSettings", JSONObject()
                .put("header", JSONObject().put("type", q["headerType"] ?: "none"))
                .apply { q["seed"]?.let { put("seed", it) } })
            "tcp" -> if (q["headerType"] == "http") s.put("tcpSettings", JSONObject().put("header",
                JSONObject().put("type", "http").put("request", JSONObject()
                    .put("path", JSONArray().put(path))
                    .put("headers", JSONObject().put("Host", JSONArray().put(host ?: ""))))))
        }
        return s
    }

    private fun mk(link: String, name: String, proto: String, host: String, port: Int, ob: JSONObject): Server {
        val ss = ob.optJSONObject("streamSettings")
        return Server(
            id = md5(link).take(12),
            name = name.ifBlank { "$host:$port" },
            protocol = proto,
            network = ss?.optString("network").orEmpty().ifBlank { "tcp" }.uppercase(),
            security = ss?.optString("security").orEmpty().ifBlank { "none" }.uppercase(),
            endpoints = listOf("$host:$port"),
            config = ob.toString(),
            isFull = false,
            source = "LINK",
        )
    }

    private fun parseOrThrow(link: String): Server {
        val scheme = link.substringBefore("://").lowercase()
        when (scheme) {
            "vless" -> {
                val u = split(link)
                val user = JSONObject().put("id", u.user).put("encryption", u.q["encryption"] ?: "none")
                u.q["flow"]?.takeIf { it.isNotBlank() }?.let { user.put("flow", it) }
                val ob = JSONObject().put("tag", "proxy").put("protocol", "vless")
                    .put("settings", JSONObject().put("vnext", JSONArray().put(JSONObject()
                        .put("address", u.host).put("port", u.port).put("users", JSONArray().put(user)))))
                    .put("streamSettings", stream(u.q))
                return mk(link, u.frag, "vless", u.host, u.port, ob)
            }
            "vmess" -> {
                val j = JSONObject(String(b64(link.substringAfter("://").substringBefore('#'))))
                val host = j.getString("add")
                val port = j.get("port").toString().toInt()
                val q = mutableMapOf("type" to j.optString("net", "tcp").ifBlank { "tcp" })
                if (j.optString("tls") == "tls") q["security"] = "tls"
                for ((k, jk) in listOf("sni" to "sni", "host" to "host", "path" to "path", "alpn" to "alpn", "fp" to "fp")) {
                    j.optString(jk).takeIf { it.isNotBlank() }?.let { q[k] = it }
                }
                j.optString("type").takeIf { it.isNotBlank() }?.let { q["headerType"] = it }
                if (q["type"] == "grpc") q["serviceName"] = j.optString("path")
                val user = JSONObject().put("id", j.getString("id"))
                    .put("alterId", j.optString("aid", "0").toIntOrNull() ?: 0)
                    .put("security", j.optString("scy", "auto").ifBlank { "auto" })
                val ob = JSONObject().put("tag", "proxy").put("protocol", "vmess")
                    .put("settings", JSONObject().put("vnext", JSONArray().put(JSONObject()
                        .put("address", host).put("port", port).put("users", JSONArray().put(user)))))
                    .put("streamSettings", stream(q))
                return mk(link, j.optString("ps"), "vmess", host, port, ob)
            }
            "trojan" -> {
                val u = split(link)
                val q = u.q.toMutableMap()
                if ("security" !in q) q["security"] = "tls"
                val ob = JSONObject().put("tag", "proxy").put("protocol", "trojan")
                    .put("settings", JSONObject().put("servers", JSONArray().put(JSONObject()
                        .put("address", u.host).put("port", u.port).put("password", u.user))))
                    .put("streamSettings", stream(q))
                return mk(link, u.frag, "trojan", u.host, u.port, ob)
            }
            "ss" -> {
                var body = link.substringAfter("://")
                val name = Uri.decode(body.substringAfter('#', ""))
                body = body.substringBefore('#').substringBefore('?')
                val userinfo: String
                val hp: String
                if ('@' in body) {
                    userinfo = body.substringBeforeLast('@'); hp = body.substringAfterLast('@')
                } else {
                    val dec = String(b64(body))
                    userinfo = dec.substringBeforeLast('@'); hp = dec.substringAfterLast('@')
                }
                val creds = if (':' in userinfo) userinfo else String(b64(Uri.decode(userinfo)))
                val host = hp.substringBeforeLast(':')
                val port = hp.substringAfterLast(':').trimEnd('/').toInt()
                val ob = JSONObject().put("tag", "proxy").put("protocol", "shadowsocks")
                    .put("settings", JSONObject().put("servers", JSONArray().put(JSONObject()
                        .put("address", host).put("port", port)
                        .put("method", creds.substringBefore(':')).put("password", creds.substringAfter(':')))))
                return mk(link, name, "ss", host, port, ob)
            }
            "hysteria2", "hy2" -> {
                val u = split(link)
                val tls = JSONObject().put("serverName", u.q["sni"] ?: u.host).put("alpn", JSONArray().put("h3"))
                if (u.q["insecure"] == "1" || u.q["allowInsecure"] == "1") tls.put("allowInsecure", true)
                val ss = JSONObject().put("network", "hysteria").put("security", "tls").put("tlsSettings", tls)
                    .put("hysteriaSettings", JSONObject().put("version", 2).put("auth", u.user))
                if (u.q["obfs"] == "salamander") {
                    ss.put("finalmask", JSONObject().put("udp", JSONArray().put(JSONObject()
                        .put("type", "salamander")
                        .put("settings", JSONObject().put("password", u.q["obfs-password"] ?: "")))))
                }
                val ob = JSONObject().put("tag", "proxy").put("protocol", "hysteria")
                    .put("settings", JSONObject().put("version", 2).put("address", u.host).put("port", u.port))
                    .put("streamSettings", ss)
                return mk(link, u.frag, "hysteria2", u.host, u.port, ob)
            }
        }
        throw IllegalArgumentException("unsupported scheme")
    }
}
