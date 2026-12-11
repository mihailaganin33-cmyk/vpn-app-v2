package app.tunned.vpn.data

import android.net.Uri
import java.security.MessageDigest

const val APP_VERSION = "2.0.0"
const val DEFAULT_UA = "INCY/4.0.3/android"

fun md5(s: String): String =
    MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

/**
 * Клиент принимает только подписки Tunned VPN.
 * ALLOWED_HOSTS — домены вашей панели (например "sub.tunned.example"). Если список заполнен, подписка
 * принимается только с этих доменов (строгая проверка). Если пуст — проверяется название профиля
 * (заголовок profile-title должен содержать "tunned"); это мягкая проверка: заголовок может выставить любая панель.
 */
object TunnedPolicy {
    val ALLOWED_HOSTS: List<String> = emptyList()

    fun check(url: String, title: String): String? {
        val host = Uri.parse(url).host.orEmpty().lowercase()
        return if (ALLOWED_HOSTS.isNotEmpty()) {
            if (ALLOWED_HOSTS.any { host == it || host.endsWith(".$it") }) null
            else "Эта подписка не от Tunned VPN (домен $host не разрешён)"
        } else {
            if (title.contains("tunned", ignoreCase = true)) null
            else "Это не подписка Tunned VPN — клиент принимает только подписки Tunned VPN"
        }
    }
}

data class Server(
    val id: String,
    val name: String,
    val protocol: String,
    val network: String,
    val security: String,
    val endpoints: List<String>,
    val config: String,
    val isFull: Boolean,
    val source: String,
) {
    val title: String get() = Flags.strip(name)
    val flag: String get() = Flags.of(name)
    val label: String get() = if (protocol == "hysteria2") "Hysteria2" else protocol.uppercase()

    private val parts: List<String>
        get() {
            val seps = listOf(" | ", " — ", " – ", " - ", ", ")
            val sep = seps.firstOrNull { it in title } ?: return listOf(title)
            return title.split(sep, limit = 2)
        }

    /** Страна без номера (#2) — для сортировки. */
    val country: String get() = parts[0].replace(Regex("\\s*#\\d+\\s*$"), "").trim()

    /** Город/локация, если она есть в названии (а не название протокола). */
    val location: String
        get() {
            val l = parts.getOrNull(1).orEmpty().trim()
            val proto = l.lowercase()
            return if (l.isEmpty() || "hysteria" in proto || "vless" in proto || "reality" in proto) "" else l
        }
}

data class Provider(
    val id: String,
    val url: String,
    val title: String,
    val used: Long = 0,
    val total: Long = 0,
    val expire: Long = 0,
    val announce: String = "",
    val supportUrl: String = "",
    val webUrl: String = "",
    val updateHours: Int = 12,
    val updatedAt: Long = 0,
    val servers: List<Server> = emptyList(),
)

data class Settings(
    val theme: String = "black",        // black / white / blue
    val avatar: String = "Avatar1",
    // подписка (провайдер)
    val userAgent: String = DEFAULT_UA,
    val autoUpdate: Boolean = true,
    val updateHours: Int = 2,           // интервал автообновления
    val notifyUpdates: Boolean = false,
    val updateOnLaunch: Boolean = true,
    val pingOnLaunch: Boolean = true,
    val pingOnUpdate: Boolean = false,
    val sendHwid: Boolean = true,
    val sort: String = "default",       // default / ping / name
    // пинг
    val pingProtocol: String = "tcp",   // tcp / icmp / http_get / http_head
    val pingDisplay: String = "digits", // digits / bars / both / dots
    val pingUrl: String = "https://www.gstatic.com/generate_204",
    val pingTimeout: Int = 3,           // секунд
    // подключение
    val smartServer: Boolean = true,
    val autoBest: Boolean = false,
    val checkSec: Int = 30,
    val samples: Int = 5,
    val onLoss: String = "reconnect",   // reconnect / disconnect / none
    val routeMode: String = "bypass",   // bypass / only
)

data class AppState(
    val providers: List<Provider> = emptyList(),
    val selectedId: String? = null,
    val settings: Settings = Settings(),
    val favorites: Set<String> = emptySet(),
    val bypassApps: Set<String> = emptySet(),
    val vpnApps: Set<String> = emptySet(),
) {
    val servers: List<Server> get() = providers.flatMap { it.servers }
    fun selected(): Server? = servers.firstOrNull { it.id == selectedId } ?: servers.firstOrNull()
}

/** Результат реальных замеров TCP до сервера. */
data class Probe(
    val serverId: String,
    val samples: Int,
    val ok: Int,
    val medianMs: Int,
    val jitterMs: Int,
    val lossPct: Int,
    val stability: Int,   // 0..100
    val score: Double,    // меньше = лучше; 1e9 = недоступен
    val at: Long,
) {
    val available: Boolean get() = ok > 0
}

object Flags {
    private fun regional(cp: Int) = cp in 0x1F1E6..0x1F1FF

    private val words = listOf(
        "россия" to "RU", "russia" to "RU", "германия" to "DE", "germany" to "DE",
        "нидерланд" to "NL", "netherlands" to "NL", "голландия" to "NL",
        "финлянд" to "FI", "finland" to "FI", "швеция" to "SE", "sweden" to "SE",
        "сша" to "US", "usa" to "US", "united states" to "US", "америка" to "US",
        "франция" to "FR", "france" to "FR", "польша" to "PL", "poland" to "PL",
        "турция" to "TR", "turkey" to "TR", "казахстан" to "KZ", "kazakhstan" to "KZ",
        "латвия" to "LV", "latvia" to "LV", "эстония" to "EE", "estonia" to "EE",
        "литва" to "LT", "lithuania" to "LT", "великобритания" to "GB", "англия" to "GB",
        "britain" to "GB", "япония" to "JP", "japan" to "JP", "сингапур" to "SG",
        "singapore" to "SG", "швейцария" to "CH", "switzerland" to "CH",
        "австрия" to "AT", "austria" to "AT", "италия" to "IT", "italy" to "IT",
        "испания" to "ES", "spain" to "ES", "канада" to "CA", "canada" to "CA",
        "армения" to "AM", "armenia" to "AM", "грузия" to "GE", "georgia" to "GE",
        "оаэ" to "AE", "emirates" to "AE", "гонконг" to "HK", "hong kong" to "HK",
        "болгария" to "BG", "bulgaria" to "BG", "румыния" to "RO", "romania" to "RO",
        "чехия" to "CZ", "czech" to "CZ", "сербия" to "RS", "serbia" to "RS",
        "молдова" to "MD", "moldova" to "MD", "израиль" to "IL", "israel" to "IL",
        "индия" to "IN", "india" to "IN", "бразилия" to "BR", "brazil" to "BR",
        "корея" to "KR", "korea" to "KR", "норвегия" to "NO", "norway" to "NO",
        "дания" to "DK", "denmark" to "DK", "ирландия" to "IE", "ireland" to "IE",
    )

    private fun flag(cc: String): String =
        String(Character.toChars(0x1F1E6 + (cc[0] - 'A'))) + String(Character.toChars(0x1F1E6 + (cc[1] - 'A')))

    /** Имя без ведущего эмодзи-флага. */
    fun strip(name: String): String {
        var i = 0
        while (i < name.length) {
            val cp = name.codePointAt(i)
            if (regional(cp) || cp == 0x1F310 || Character.isWhitespace(cp)) i += Character.charCount(cp) else break
        }
        return name.substring(i).ifBlank { name }
    }

    fun of(name: String): String {
        if (name.isEmpty()) return "\uD83C\uDF10"
        val first = name.codePointAt(0)
        val n1 = Character.charCount(first)
        if (regional(first) && n1 < name.length) {
            val second = name.codePointAt(n1)
            if (regional(second)) return String(Character.toChars(first)) + String(Character.toChars(second))
        }
        val n = name.lowercase()
        if ("авто" in n || "auto" in n) return flag("EU")
        words.firstOrNull { n.contains(it.first) }?.let { return flag(it.second) }
        return "\uD83C\uDF10"
    }
}
