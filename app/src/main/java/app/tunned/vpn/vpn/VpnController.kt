package app.tunned.vpn.vpn

import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow

sealed interface VpnState {
    data object Off : VpnState
    data class Connecting(val stage: String = "") : VpnState
    data class On(val since: Long) : VpnState
    data class Failed(val msg: String) : VpnState
}

object VpnController {
    val state = MutableStateFlow<VpnState>(VpnState.Off)
    /** Реальная задержка через туннель, мс; -1 — нет данных. Обновляется монитором. */
    val latency = MutableStateFlow(-1)

    fun start(ctx: Context) {
        ctx.startForegroundService(Intent(ctx, TunnedVpnService::class.java).setAction(TunnedVpnService.ACTION_START))
    }

    fun stop(ctx: Context) {
        if (state.value is VpnState.Off) return
        ctx.startService(Intent(ctx, TunnedVpnService::class.java).setAction(TunnedVpnService.ACTION_STOP))
    }
}
