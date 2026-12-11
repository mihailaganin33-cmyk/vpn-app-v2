package app.tunned.vpn.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tunned.vpn.core.Prober
import app.tunned.vpn.data.AppState
import app.tunned.vpn.data.Probe
import app.tunned.vpn.data.Repo

@Composable
fun OptimizeScreen(st: AppState, probes: Map<String, Probe>) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val running by Repo.optimizing.collectAsState()
    val progress by Repo.progress.collectAsState()
    val frac by animateFloatAsState(if (progress.second == 0) 0f else progress.first.toFloat() / progress.second, label = "opt")

    val ranked = st.servers.mapNotNull { s -> probes[s.id]?.let { s to it } }.sortedBy { it.second.score }
    val best = Prober.best(probes, st.servers)
    val bestProbe = best?.let { probes[it.id] }
    val current = st.selected()

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(bottom = 130.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Text("Оптимизация", color = p.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            "Реальные замеры TCP до каждого сервера: задержка, джиттер, потери и доступность. " +
                "Лучшим считается не самый низкий пинг, а самое стабильное соединение.",
            color = p.sub, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
        )

        PrimaryButton(
            if (running) "Проверка… ${progress.first}/${progress.second}" else "Оптимизировать соединение",
            onClick = { Repo.optimize(ctx, apply = false) }, enabled = !running && st.servers.isNotEmpty(), icon = Icons.Rounded.Bolt,
        )
        if (running) {
            Box(Modifier.fillMaxWidth().padding(top = 12.dp).height(5.dp).clip(CircleShape).background(p.chip)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(frac).background(p.accent))
            }
        }

        if (best != null && bestProbe != null) {
            Label("Рекомендуем")
            TCard(Modifier.appear(0), selected = true) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    FlagBox(best.flag)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(best.title, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${bestProbe.medianMs} мс · джиттер ${bestProbe.jitterMs} мс · потери ${bestProbe.lossPct}% · стабильность ${bestProbe.stability}",
                            color = p.sub, fontSize = 13.sp,
                        )
                    }
                }
                Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                    if (current?.id == best.id) {
                        Text("Этот сервер уже выбран", color = Good, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    } else {
                        PrimaryButton("Выбрать этот сервер", onClick = { Repo.select(ctx, best) })
                    }
                }
            }
        }

        if (ranked.isNotEmpty()) {
            Label("Сравнение серверов")
            ranked.forEachIndexed { i, (s, pr) ->
                TCard(Modifier.appear(i + 1), selected = s.id == current?.id) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${i + 1}", color = p.sub, fontSize = 14.sp, modifier = Modifier.width(22.dp))
                        FlagBox(s.flag)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val (txt, col) = stateOf(pr)
                            Text(
                                if (pr.available) "$txt · ${pr.medianMs} мс · ±${pr.jitterMs} · потери ${pr.lossPct}%" else "Недоступен — ${pr.samples} из ${pr.samples} проб без ответа",
                                color = if (pr.available) p.sub else col, fontSize = 12.sp,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        } else if (!running) {
            Label("Сравнение серверов")
            Text("Нажмите кнопку выше — приложение проверит все серверы.", color = p.sub, fontSize = 14.sp)
        }

        Label("Как это работает")
        TCard {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "Оценка = задержка + 2×джиттер + 8×потери%. Сервер без ответов исключается. " +
                        "Замеры идут напрямую до порта сервера (не через туннель), поэтому для серверов Hysteria2 (UDP) " +
                        "они приблизительные. Реальная задержка уже подключённого сервера показывается на главном экране.",
                    color = p.sub, fontSize = 13.sp, lineHeight = 19.sp,
                )
                Text(
                    if (st.settings.smartServer) "Smart Server включён: проверка каждые ${st.settings.checkSec} с." else "Smart Server выключен.",
                    color = p.text, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
    }
}
