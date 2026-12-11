package app.tunned.vpn.core

import android.os.SystemClock
import app.tunned.vpn.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.math.ceil

object Ping {
    /** Один TCP-замер. "Connection refused" считается ответом хоста (так меряются UDP-порты Hysteria2). */
    suspend fun tcp(host: String, port: Int, timeoutMs: Int = 2500): Int = withContext(Dispatchers.IO) {
        val addr = try { InetAddress.getByName(host) } catch (e: Exception) { return@withContext -2 }
        val s = Socket()
        val t0 = SystemClock.elapsedRealtime()
        fun dt() = (SystemClock.elapsedRealtime() - t0).toInt().coerceAtLeast(1)
        try {
            s.connect(InetSocketAddress(addr, port), timeoutMs)
            dt()
        } catch (e: ConnectException) {
            if (e.message?.contains("refused", ignoreCase = true) == true) dt() else -2
        } catch (e: Exception) {
            -2
        } finally {
            runCatching { s.close() }
        }
    }

    /** ICMP через системную утилиту ping (без root). */
    suspend fun icmp(host: String, timeoutSec: Int): Int = withContext(Dispatchers.IO) {
        try {
            val pr = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", timeoutSec.toString(), "-w", timeoutSec.toString(), host)
                .redirectErrorStream(true).start()
            val out = pr.inputStream.bufferedReader().readText()
            pr.waitFor()
            val ms = Regex("time=([0-9.]+)").find(out)?.groupValues?.get(1)?.toDoubleOrNull()
            if (ms == null) -2 else ceil(ms).toInt().coerceAtLeast(1)
        } catch (e: Exception) {
            -2
        }
    }

    /** Замер по выбранному в настройках протоколу. Для HTTP-режимов список серверов меряется по TCP (HTTP идёт через туннель). */
    suspend fun once(host: String, port: Int): Int {
        val s = Store.state.value.settings
        val t = s.pingTimeout.coerceIn(1, 10)
        return if (s.pingProtocol == "icmp") icmp(host, t) else tcp(host, port, t * 1000)
    }
}
