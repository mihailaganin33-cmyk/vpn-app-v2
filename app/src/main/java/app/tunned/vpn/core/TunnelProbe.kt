package app.tunned.vpn.core

import android.os.SystemClock
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.URI
import app.tunned.vpn.data.Store
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import java.net.Socket
import java.security.SecureRandom

/** Локальный SOCKS5-вход Xray (127.0.0.1, случайный порт + логин/пароль на сессию) для замеров ЧЕРЕЗ туннель. */
object Session {
    @Volatile var port = 0
    @Volatile var user = ""
    @Volatile var pass = ""
    val active get() = port > 0

    fun create() {
        port = ServerSocket(0).use { it.localPort }
        val r = SecureRandom()
        val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
        fun rnd() = (1..16).map { chars[r.nextInt(chars.length)] }.joinToString("")
        user = rnd(); pass = rnd()
    }

    fun clear() { port = 0; user = ""; pass = "" }
}

object TunnelProbe {
    private fun readFully(i: InputStream, n: Int): ByteArray {
        val b = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = i.read(b, off, n - off)
            if (r < 0) throw java.io.EOFException()
            off += r
        }
        return b
    }

    /** Замер по настройкам: тестовый URL, метод (GET/HEAD) и таймаут из "Настроек пинга". */
    fun ping(): Int {
        val s = Store.state.value.settings
        return ping(s.pingUrl, if (s.pingProtocol == "http_head") "HEAD" else "GET", s.pingTimeout.coerceIn(1, 10) * 1000)
    }

    /** Реальная задержка HTTP-запроса ЧЕРЕЗ туннель, мс (от отправки запроса до строки статуса). -1 — не удалось. */
    fun ping(url: String, method: String, timeoutMs: Int): Int {
        if (!Session.active) return -1
        return try {
            val uri = URI(url)
            val host = uri.host ?: return -1
            val https = uri.scheme == "https"
            val port = if (uri.port > 0) uri.port else if (https) 443 else 80
            val path = (uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/") + (uri.rawQuery?.let { "?$it" } ?: "")
            Socket().use { raw ->
                raw.soTimeout = timeoutMs
                raw.connect(InetSocketAddress("127.0.0.1", Session.port), 2000)
                val o0 = raw.getOutputStream()
                val i0 = raw.getInputStream()
                o0.write(byteArrayOf(5, 1, 2)); o0.flush()
                val m = readFully(i0, 2)
                if (m[0].toInt() != 5 || m[1].toInt() != 2) return -1
                val u = Session.user.toByteArray()
                val p = Session.pass.toByteArray()
                o0.write(byteArrayOf(1, u.size.toByte()) + u + byteArrayOf(p.size.toByte()) + p); o0.flush()
                if (readFully(i0, 2)[1].toInt() != 0) return -1
                val hb = host.toByteArray()
                o0.write(byteArrayOf(5, 1, 0, 3, hb.size.toByte()) + hb + byteArrayOf((port shr 8).toByte(), port.toByte())); o0.flush()
                val rep = readFully(i0, 4)
                if (rep[1].toInt() != 0) return -1
                when (rep[3].toInt()) {
                    1 -> readFully(i0, 6)
                    4 -> readFully(i0, 18)
                    3 -> readFully(i0, i0.read() + 2)
                    else -> return -1
                }
                val sock: Socket = if (https) {
                    val ssl = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(raw, host, port, true) as SSLSocket
                    ssl.soTimeout = timeoutMs
                    ssl.startHandshake()
                    ssl
                } else raw
                val o = sock.getOutputStream()
                val i = sock.getInputStream()
                val t0 = SystemClock.elapsedRealtime()
                o.write("$method $path HTTP/1.1\r\nHost: $host\r\nUser-Agent: Tunned\r\nConnection: close\r\n\r\n".toByteArray()); o.flush()
                val line = BufferedReader(InputStreamReader(i)).readLine() ?: return -1
                val code = line.split(' ').getOrNull(1)?.toIntOrNull() ?: return -1
                if (code in 200..399) (SystemClock.elapsedRealtime() - t0).toInt().coerceAtLeast(1) else -1
            }
        } catch (e: Exception) {
            -1
        }
    }
}
