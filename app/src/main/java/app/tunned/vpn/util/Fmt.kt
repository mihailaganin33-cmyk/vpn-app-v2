package app.tunned.vpn.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Fmt {
    private val ru = Locale("ru")

    fun speed(b: Long): String = when {
        b < 1024 -> "$b B/s"
        b < 1024 * 1024 -> String.format(ru, "%.2f KB/s", b / 1024.0)
        else -> String.format(ru, "%.2f MB/s", b / 1048576.0)
    }

    fun gb(b: Long): String = String.format(ru, "%.2f GB", b / 1073741824.0)

    fun time(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
    }

    fun date(ms: Long): String = SimpleDateFormat("dd.MM.yy, HH:mm", Locale.getDefault()).format(Date(ms))

    fun plural(n: Int, one: String, few: String, many: String): String {
        val m10 = n % 10
        val m100 = n % 100
        return when {
            m10 == 1 && m100 != 11 -> one
            m10 in 2..4 && m100 !in 12..14 -> few
            else -> many
        }
    }
}
