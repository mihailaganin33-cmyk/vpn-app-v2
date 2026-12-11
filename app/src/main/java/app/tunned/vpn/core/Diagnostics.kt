package app.tunned.vpn.core

import android.content.Context
import android.net.VpnService
import android.os.PowerManager
import app.tunned.vpn.data.Store
import app.tunned.vpn.util.Apps
import app.tunned.vpn.vpn.VpnController
import app.tunned.vpn.vpn.VpnState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress

data class Check(val title: String, val level: Int, val detail: String) // 0 ок, 1 внимание, 2 ошибка

object Diagnostics {
    suspend fun run(ctx: Context): List<Check> {
        val out = ArrayList<Check>()
        val st = Store.state.value
        val set = st.settings
        val sel = st.selected()

        out += if (runCatching { Class.forName("libv2ray.Libv2ray") }.isSuccess)
            Check("Ядро Xray", 0, "libv2ray.aar подключён")
        else Check("Ядро Xray", 2, "libv2ray.aar не найден в сборке — VPN не запустится")

        out += if (VpnService.prepare(ctx) == null) Check("Разрешение VPN", 0, "выдано")
        else Check("Разрешение VPN", 1, "будет запрошено при первом подключении")

        val prov = st.providers.firstOrNull()
        out += when {
            prov == null -> Check("Подписка Tunned VPN", 2, "не добавлена")
            prov.expire > 0 && prov.expire * 1000 < System.currentTimeMillis() -> Check("Подписка Tunned VPN", 2, "срок действия истёк")
            prov.total > 0 && prov.used >= prov.total -> Check("Подписка Tunned VPN", 2, "трафик исчерпан")
            else -> Check("Подписка Tunned VPN", 0, "${prov.servers.size} серверов, обновлена")
        }

        if (sel == null) {
            out += Check("Выбранный сервер", 2, "не выбран")
        } else {
            out += Check("Протокол", 0, "${sel.label} · ${sel.network} · ${sel.security} (${sel.source})")
            val p = Prober.probe(sel, 5)
            Store.setProbe(p)
            out += when {
                !p.available -> Check("Доступность сервера", 2, "${sel.title} не отвечает по TCP")
                p.lossPct > 0 || p.jitterMs > 60 -> Check("Доступность сервера", 1, "${p.medianMs} мс, джиттер ${p.jitterMs} мс, потери ${p.lossPct}%")
                else -> Check("Доступность сервера", 0, "${p.medianMs} мс, потерь нет")
            }
            if (GeoFiles.needed(sel.config)) {
                out += if (GeoFiles.missing(ctx)) Check("Гео-файлы", 1, "нужны конфигу сервера, но не скачаны — обновите в настройках")
                else Check("Гео-файлы", 0, "на месте")
            }
        }

        val dns = withContext(Dispatchers.IO) { runCatching { InetAddress.getByName("www.youtube.com") }.isSuccess }
        out += if (dns) Check("DNS", 0, "имена разрешаются") else Check("DNS", 2, "не удаётся разрешить имена — проверьте сеть")

        val v = VpnController.state.value
        if (v is VpnState.On) {
            val ms = withContext(Dispatchers.IO) { TunnelProbe.ping() }
            out += if (ms > 0) Check("Через туннель", 0, "ответ за $ms мс") else Check("Через туннель", 2, "запрос через VPN не проходит")
        } else {
            out += Check("Через туннель", 1, "VPN не подключён — проверка недоступна")
        }

        val bypass = set.routeMode == "bypass"
        val installed = Apps.installed(ctx).map { it.pkg }.toSet()
        out += Check(
            "Маршрутизация", 0,
            if (bypass) "все через VPN, напрямую: ${st.bypassApps.size}" else "через VPN только: ${st.vpnApps.size}",
        )
        if (!bypass && st.vpnApps.isEmpty()) out += Check("Маршрутизация", 1, "режим «только выбранные», но список пуст — работает как «все через VPN»")
        val banks = installed.intersect(Apps.bankPackages)
        if (banks.isNotEmpty()) {
            val viaVpn = if (bypass) banks - st.bypassApps else banks.intersect(st.vpnApps)
            out += if (viaVpn.isEmpty()) Check("Банковские приложения", 0, "${banks.size} шт. работают напрямую")
            else Check("Банковские приложения", 1, "${viaVpn.size} из ${banks.size} идут через VPN — банк может блокировать вход по IP")
        }

        val pm = ctx.getSystemService(PowerManager::class.java)
        if (!pm.isIgnoringBatteryOptimizations(ctx.packageName)) {
            out += Check("Энергосбережение", 1, "система может усыплять приложение — Smart Server работает нестабильно в фоне")
        }
        return out
    }
}
