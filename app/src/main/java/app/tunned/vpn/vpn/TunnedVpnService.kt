package app.tunned.vpn.vpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.BitmapFactory
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.tunned.vpn.MainActivity
import app.tunned.vpn.R
import app.tunned.vpn.core.ConfigBuilder
import app.tunned.vpn.core.GeoFiles
import app.tunned.vpn.core.Prober
import app.tunned.vpn.core.Session
import app.tunned.vpn.core.TunnelProbe
import app.tunned.vpn.data.Repo
import kotlinx.coroutines.delay
import app.tunned.vpn.core.XrayCore
import app.tunned.vpn.data.Store
import app.tunned.vpn.util.Avatars
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class TunnedVpnService : VpnService() {
    companion object {
        const val ACTION_START = "app.tunned.vpn.START"
        const val ACTION_STOP = "app.tunned.vpn.STOP"
        private const val CHANNEL = "vpn"
        private const val NOTIFICATION_ID = 1
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var tun: ParcelFileDescriptor? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAll()
            return START_NOT_STICKY
        }
        showForeground(Store.state.value.selected()?.title ?: "Tunned")
        job?.cancel()
        job = scope.launch { connect() }
        return START_NOT_STICKY
    }

    private fun stage(text: String) { VpnController.state.value = VpnState.Connecting(text) }

    private suspend fun connect() {
        try {
            stage("Проверка настроек")
            teardown()

            if (Store.state.value.settings.autoBest) {
                stage("Подбор лучшего сервера")
                val all = Store.state.value.servers
                val res = Prober.run(all, 3)
                Prober.best(res, all)?.let { b -> Store.update { it.copy(selectedId = b.id) } }
            }

            val st = Store.state.value
            val server = st.selected() ?: throw IllegalStateException("Сначала добавьте подписку Tunned VPN и выберите сервер")
            showForeground(server.title)

            if (GeoFiles.needed(server.config) && GeoFiles.missing(this)) {
                stage("Загрузка гео-файлов")
                if (!GeoFiles.download(this)) {
                    throw IllegalStateException("Не удалось скачать geoip/geosite. Проверьте интернет и обновите гео-файлы в настройках")
                }
            }

            stage("Создание туннеля")
            Session.create()
            val config = ConfigBuilder.build(server)
            val b = Builder()
                .setSession("Tunned")
                .setMtu(1500)
                .addAddress("26.26.26.1", 30)
                .addRoute("0.0.0.0", 0)
                .addAddress("da26:2626::1", 126)
                .addRoute("::", 0)
                .addDnsServer("1.1.1.1")
                .addDnsServer("8.8.8.8")
                .setConfigureIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            if (Build.VERSION.SDK_INT >= 29) b.setMetered(false)

            // Маршрутизация по приложениям. Allowed и Disallowed в Android взаимоисключающи.
            if (st.settings.routeMode == "only") {
                var added = 0
                (st.vpnApps - packageName).forEach { pkg -> runCatching { b.addAllowedApplication(pkg); added++ } }
                // нет ни одного валидного приложения — работаем как "все через VPN", кроме самого клиента
                if (added == 0) runCatching { b.addDisallowedApplication(packageName) }
            } else {
                // сам клиент всегда вне туннеля — иначе сокеты Xray зациклятся
                (st.bypassApps + packageName).forEach { pkg -> runCatching { b.addDisallowedApplication(pkg) } }
            }

            val fd = b.establish() ?: throw IllegalStateException("Система не создала VPN-интерфейс (нет разрешения?)")
            tun = fd
            stage("Запуск ядра")
            XrayCore.start(this, config, fd.fd)
            stage("Проверка соединения")
            var ms = -1
            repeat(4) {
                if (ms < 0) {
                    ms = TunnelProbe.ping()
                    if (ms < 0) delay(1500)
                }
            }
            VpnController.state.value = VpnState.On(System.currentTimeMillis())
            if (ms > 0) VpnController.latency.value = ms
            else Repo.messages.tryEmit("Ядро запущено, но проверка через туннель не прошла. Откройте Настройки → Диагностика")
            SmartMonitor.start(this, scope)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            teardown()
            VpnController.state.value = VpnState.Failed(t.message ?: t.toString())
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun teardown() {
        SmartMonitor.stop()
        runCatching { XrayCore.stop() }
        runCatching { tun?.close() }
        tun = null
        Session.clear()
    }

    private fun stopAll() {
        job?.cancel()
        teardown()
        VpnController.state.value = VpnState.Off
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        stopAll()
        super.onRevoke()
    }

    override fun onDestroy() {
        teardown()
        scope.cancel()
        if (VpnController.state.value !is VpnState.Failed) VpnController.state.value = VpnState.Off
        super.onDestroy()
    }

    private fun showForeground(serverName: String) {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "VPN", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, TunnedVpnService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val avatar = runCatching { BitmapFactory.decodeResource(resources, Avatars.of(Store.state.value.settings.avatar).res) }.getOrNull()
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_vpn)
            .setLargeIcon(avatar)
            .setContentTitle("Tunned VPN")
            .setContentText(serverName)
            .setContentIntent(open)
            .addAction(0, "Отключить", stop)
            .setOngoing(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, n, type)
    }
}
