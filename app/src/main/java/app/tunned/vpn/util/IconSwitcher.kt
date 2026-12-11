package app.tunned.vpn.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/** Меняет иконку приложения в лаунчере через activity-alias (Avatar1…Avatar6 в манифесте). */
object IconSwitcher {
    fun set(ctx: Context, alias: String) {
        val pm = ctx.packageManager
        fun st(on: Boolean) =
            if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        pm.setComponentEnabledSetting(ComponentName(ctx.packageName, "app.tunned.vpn.$alias"), st(true), PackageManager.DONT_KILL_APP)
        Avatars.all.map { it.id }.filter { it != alias }.forEach {
            pm.setComponentEnabledSetting(ComponentName(ctx.packageName, "app.tunned.vpn.$it"), st(false), PackageManager.DONT_KILL_APP)
        }
    }
}
