package app.tunned.vpn.ui

import android.net.TrafficStats
import android.os.Process
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.scale
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tunned.vpn.R
import app.tunned.vpn.data.APP_VERSION
import app.tunned.vpn.data.AppState
import app.tunned.vpn.data.Provider
import app.tunned.vpn.data.Repo
import app.tunned.vpn.util.Avatars
import app.tunned.vpn.util.Fmt
import app.tunned.vpn.vpn.VpnController
import app.tunned.vpn.vpn.VpnState
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    st: AppState,
    vpn: VpnState,
    onToggle: () -> Unit,
    onAdd: () -> Unit,
    onServers: () -> Unit,
    onRouting: () -> Unit,
) {
    val p = LocalPalette.current
    val sel = st.selected()
    val latency by VpnController.latency.collectAsState()

    var up by remember { mutableLongStateOf(0L) }
    var down by remember { mutableLongStateOf(0L) }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(vpn) {
        val v = vpn
        if (v is VpnState.On) {
            val uid = Process.myUid()
            var lastTx = TrafficStats.getUidTxBytes(uid)
            var lastRx = TrafficStats.getUidRxBytes(uid)
            while (true) {
                elapsed = System.currentTimeMillis() - v.since
                delay(1000)
                val tx = TrafficStats.getUidTxBytes(uid)
                val rx = TrafficStats.getUidRxBytes(uid)
                up = (tx - lastTx).coerceAtLeast(0)
                down = (rx - lastRx).coerceAtLeast(0)
                lastTx = tx
                lastRx = rx
            }
        } else {
            up = 0; down = 0; elapsed = 0
        }
    }
    val upA by animateFloatAsState(up.toFloat(), tween(600), label = "up")
    val downA by animateFloatAsState(down.toFloat(), tween(600), label = "down")

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(bottom = 130.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(
                painterResource(Avatars.of(st.settings.avatar).res), null,
                Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("TUNNED", color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                Text("версия $APP_VERSION", color = p.sub, fontSize = 12.sp)
            }
            RoundBtn(Icons.Rounded.Add, onAdd)
        }

        Box(Modifier.fillMaxWidth().padding(top = 34.dp), contentAlignment = Alignment.Center) {
            ConnectButton(vpn, onClick = { if (sel != null) onToggle() else onAdd() })
        }

        val title = when (vpn) {
            is VpnState.On -> "Подключено"
            is VpnState.Connecting -> "Подключение"
            is VpnState.Failed -> "Не удалось подключиться"
            is VpnState.Off -> "Отключено"
        }
        val sub = when (vpn) {
            is VpnState.On -> "Соединение защищено"
            is VpnState.Connecting -> vpn.stage.ifEmpty { "…" }
            is VpnState.Failed -> vpn.msg
            is VpnState.Off -> if (sel == null) "Добавьте подписку Tunned VPN" else "Нажмите, чтобы подключиться"
        }
        AnimatedContent(
            targetState = title to sub,
            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(160)) },
            label = "status",
            modifier = Modifier.fillMaxWidth().padding(top = 22.dp),
        ) { (t, s) ->
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(t, color = if (vpn is VpnState.Failed) Bad else p.text, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(s, color = p.sub, fontSize = 15.sp, textAlign = TextAlign.Center, maxLines = 4, modifier = Modifier.padding(top = 4.dp, start = 16.dp, end = 16.dp))
            }
        }

        if (vpn is VpnState.Connecting) ConnectSteps(vpn.stage)

        if (sel != null) {
            Spacer(Modifier.height(18.dp))
            TCard(onClick = onServers, modifier = Modifier.appear(0)) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    FlagBox(sel.flag)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(sel.title, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${sel.label} · ${sel.network} · ${sel.security}", color = p.sub, fontSize = 13.sp)
                    }
                    Text(
                        "Проверить", color = p.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { Repo.check(sel) }.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                    Icon(Icons.Rounded.ChevronRight, null, tint = p.sub)
                }
            }

            Spacer(Modifier.height(12.dp))
            TCard(modifier = Modifier.appear(1)) {
                Row(Modifier.padding(vertical = 16.dp)) {
                    Metric("Загрузка", Fmt.speed(downA.toLong()), Modifier.weight(1f))
                    Metric("Отдача", Fmt.speed(upA.toLong()), Modifier.weight(1f))
                }
                Row(Modifier.padding(bottom = 16.dp)) {
                    Metric("Время", Fmt.time(elapsed), Modifier.weight(1f))
                    Metric("Пинг", if (vpn is VpnState.On && latency > 0) "$latency мс" else "—", Modifier.weight(1f))
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val direct = if (st.settings.routeMode == "bypass") st.bypassApps.size else -1
                TCard(Modifier.weight(1f).appear(2), onClick = onRouting) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Маршрутизация", color = p.sub, fontSize = 12.sp)
                        Text(
                            if (direct >= 0) "$direct напрямую" else "${st.vpnApps.size} через VPN",
                            color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                TCard(Modifier.weight(1f).appear(3)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Smart Server", color = p.sub, fontSize = 12.sp)
                        Text(
                            if (st.settings.smartServer) "Включён" else "Выключен",
                            color = if (st.settings.smartServer) Good else p.text, fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }

        Label("Подписки")
        if (st.providers.isEmpty()) EmptySubscription(onAdd) else st.providers.forEachIndexed { i, pr ->
            SubscriptionCard(pr, Modifier.appear(4 + i))
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun Metric(label: String, value: String, modifier: Modifier) {
    val p = LocalPalette.current
    Column(modifier.padding(horizontal = 18.dp)) {
        Text(label, color = p.sub, fontSize = 12.sp)
        Text(value, color = p.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun EmptySubscription(onAdd: () -> Unit) {
    val p = LocalPalette.current
    val clip = LocalClipboardManager.current
    TCard {
        Column(Modifier.padding(20.dp)) {
            Text("Подписка не добавлена", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Вставьте ссылку подписки Tunned VPN. Клиент принимает только подписки Tunned VPN.",
                color = p.sub, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp, bottom = 16.dp),
            )
            PrimaryButton("Вставить из буфера", icon = Icons.Rounded.ContentPaste, onClick = {
                val t = clip.getText()?.text
                if (t.isNullOrBlank()) onAdd() else Repo.importText(t)
            })
            Text(
                "Ввести вручную", color = p.accent, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onAdd).padding(8.dp),
            )
        }
    }
}

@Composable
private fun SubscriptionCard(pr: Provider, modifier: Modifier) {
    val p = LocalPalette.current
    val uri = LocalUriHandler.current
    val expired = pr.expire > 0 && pr.expire * 1000 < System.currentTimeMillis()
    TCard(modifier) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(pr.title, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (expired) "Срок истёк" else if (pr.expire > 0) "Осталось ${((pr.expire * 1000 - System.currentTimeMillis()) / 86_400_000L).coerceAtLeast(0)} дн." else "Без срока",
                        color = if (expired) Bad else Good, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    )
                }
                if (pr.url.isNotEmpty()) RoundBtn(Icons.Rounded.Refresh, { Repo.refresh(pr.id) })
            }
            val frac = if (pr.total > 0) (pr.used.toFloat() / pr.total).coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth().padding(top = 14.dp).height(6.dp).clip(CircleShape).background(p.chip)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(p.accent))
            }
            Text(
                "${Fmt.gb(pr.used)} / ${if (pr.total > 0) Fmt.gb(pr.total) else "∞"} · ${pr.servers.size} серверов · обновлено ${Fmt.date(pr.updatedAt)}",
                color = p.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp),
            )
            if (pr.announce.isNotBlank()) {
                Text(pr.announce, color = p.sub, fontSize = 14.sp, lineHeight = 20.sp, maxLines = 4, modifier = Modifier.padding(top = 10.dp))
            }
            if (pr.supportUrl.isNotBlank() || pr.webUrl.isNotBlank()) {
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (pr.supportUrl.isNotBlank()) Chip("Поддержка", false) { runCatching { uri.openUri(pr.supportUrl) } }
                    if (pr.webUrl.isNotBlank()) Chip("Сайт", false) { runCatching { uri.openUri(pr.webUrl) } }
                }
            }
        }
    }
}

@Composable
private fun ConnectButton(state: VpnState, onClick: () -> Unit) {
    val p = LocalPalette.current
    val on = state is VpnState.On
    val busy = state is VpnState.Connecting
    val ring by animateColorAsState(if (on) Good else p.accent, tween(600), label = "ring")
    val fill by animateFloatAsState(if (on) 1f else 0f, tween(700), label = "fill")
    val bump = remember { Animatable(1f) }
    LaunchedEffect(on) {
        if (on) {
            bump.animateTo(1.08f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
            bump.animateTo(1f)
        }
    }
    Box(Modifier.size(224.dp).scale(bump.value).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            drawCircle(ring.copy(alpha = 0.06f + 0.10f * fill), radius = r)
            drawCircle(ring.copy(alpha = 0.55f), radius = r * 0.86f, style = Stroke(2.dp.toPx()))
            drawCircle(p.card, radius = r * 0.72f)
            drawCircle(ring.copy(alpha = 0.16f * fill), radius = r * 0.72f)
        }
        if (busy) Spinner(ring)
        if (on) Ripple(ring)
        Icon(
            painterResource(R.drawable.ic_power), null,
            tint = if (on) Good else if (busy) ring else p.text, modifier = Modifier.size(60.dp),
        )
    }
}

@Composable
private fun Spinner(color: Color) {
    val inf = rememberInfiniteTransition(label = "spin")
    val a by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "a")
    Canvas(Modifier.fillMaxSize()) {
        val r = size.minDimension / 2 * 0.86f
        drawArc(color, a, 100f, false, Offset(center.x - r, center.y - r), Size(2 * r, 2 * r), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun Ripple(color: Color) {
    val inf = rememberInfiniteTransition(label = "ripple")
    val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "t")
    Canvas(Modifier.fillMaxSize()) {
        val r = size.minDimension / 2
        drawCircle(color.copy(alpha = (1f - t) * 0.45f), radius = r * (0.86f + 0.14f * t), style = Stroke(2.dp.toPx()))
    }
}


private val STEPS = listOf("Проверка настроек", "Подбор лучшего сервера", "Создание туннеля", "Запуск ядра", "Проверка соединения")

/** Прогресс подключения по реальным этапам сервиса. */
@Composable
private fun ConnectSteps(stage: String) {
    val p = LocalPalette.current
    val idx = when (stage) {
        "Проверка настроек" -> 0
        "Подбор лучшего сервера", "Загрузка гео-файлов" -> 1
        "Создание туннеля" -> 2
        "Запуск ядра" -> 3
        "Проверка соединения" -> 4
        else -> 0
    }
    Row(Modifier.fillMaxWidth().padding(top = 16.dp, start = 40.dp, end = 40.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        STEPS.forEachIndexed { i, _ ->
            val f by animateFloatAsState(if (i <= idx) 1f else 0f, tween(400), label = "step$i")
            Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(p.chip)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(p.accent))
            }
        }
    }
}
