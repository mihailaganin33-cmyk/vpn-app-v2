package app.tunned.vpn.core

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** geoip.dat / geosite.dat нужны конфигам панели, где есть правила вида geosite:… / geoip:… */
object GeoFiles {
    private val names = listOf("geoip.dat", "geosite.dat")
    private val bases = listOf(
        "https://cdn.jsdelivr.net/gh/runetfreedom/russia-v2ray-rules-dat@release/",
        "https://github.com/runetfreedom/russia-v2ray-rules-dat/releases/latest/download/",
    )

    fun dir(ctx: Context): File = File(ctx.filesDir, "xray").apply { mkdirs() }
    fun missing(ctx: Context) = names.any { File(dir(ctx), it).length() == 0L }
    fun needed(config: String) = "geoip:" in config || "geosite:" in config || "ext:" in config

    fun download(ctx: Context): Boolean {
        for (n in names) {
            var ok = false
            for (b in bases) {
                ok = runCatching { fetch(b + n, File(dir(ctx), n)) }.getOrDefault(false)
                if (ok) break
            }
            if (!ok) return false
        }
        return true
    }

    private fun fetch(url: String, to: File): Boolean {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.instanceFollowRedirects = true
            if (c.responseCode !in 200..299) return false
            val tmp = File(to.path + ".tmp")
            c.inputStream.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            if (tmp.length() < 1024) { tmp.delete(); return false }
            return tmp.renameTo(to)
        } finally {
            c.disconnect()
        }
    }
}
