package app.tunned.vpn.vpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import app.tunned.vpn.R

object Notifier {
    private const val CH = "events"

    fun event(ctx: Context, title: String, text: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "События VPN", NotificationManager.IMPORTANCE_DEFAULT))
        val n = NotificationCompat.Builder(ctx, CH).setSmallIcon(R.drawable.ic_stat_vpn)
            .setContentTitle(title).setContentText(text).setAutoCancel(true).build()
        runCatching { nm.notify(2, n) }
    }
}
