package app.tunned.vpn.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tunned.vpn.data.APP_VERSION
import app.tunned.vpn.data.AppState
import app.tunned.vpn.data.DEFAULT_UA
import app.tunned.vpn.data.Repo
import app.tunned.vpn.data.Store
import app.tunned.vpn.util.Avatars

@Composable
fun SettingsScreen(st: AppState, onOpen: (String) -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val s = st.settings
    var dialog by remember { mutableStateOf("") }
    val sel = st.selected()

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(bottom = 130.dp),
    ) {
        Text("Настройки", color = p.text, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))

        Label("Оформление")
        TCard {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Palettes.forEach { pal ->
                    val on = pal.id == s.theme
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable { Store.updateSettings { it.copy(theme = pal.id) } },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(16.dp)).background(pal.bg)
                                .border(if (on) 2.5.dp else 1.dp, if (on) p.accent else p.border, RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(width = 44.dp, height = 28.dp).clip(RoundedCornerShape(8.dp)).background(if (pal.id == "blue") pal.chip else pal.card)
                                .border(1.dp, pal.border, RoundedCornerShape(8.dp)))
                        }
                        Text(pal.title, color = if (on) p.text else p.sub, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
            Divider()
            SettingRow(
                "Аватар", "Иконка в приложении и на рабочем столе", onClick = { onOpen("avatar") },
                leading = { Image(painterResource(Avatars.of(s.avatar).res), null, Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))) },
            )
        }

        Label("Подключение")
        TCard {
            SwitchRow("Smart Server", "Автоматически менять сервер при устойчивом ухудшении связи", s.smartServer) { v -> Store.updateSettings { it.copy(smartServer = v) } }
            Divider()
            SwitchRow("Автооптимизация", "Перед каждым подключением выбирать лучший сервер", s.autoBest) { v -> Store.updateSettings { it.copy(autoBest = v) } }
            Divider()
            SettingRow("Интервал проверки", "Как часто проверять соединение через туннель", "${s.checkSec} с", { dialog = "interval" })
            Divider()
            SettingRow("Проб на сервер", "Для оптимизации и сравнения серверов", "${s.samples}", { dialog = "samples" })
            Divider()
            SettingRow(
                "При потере соединения", null,
                when (s.onLoss) { "reconnect" -> "Переподключать"; "disconnect" -> "Отключать VPN"; else -> "Ничего" }, { dialog = "onloss" },
            )
            Divider()
            SettingRow("Текущий протокол", null, sel?.let { "${it.label} · ${it.network} · ${it.security}" } ?: "—")
        }

        Label("Инструменты")
        TCard {
            SettingRow("Маршрутизация", "Какие приложения идут через VPN, а какие напрямую", onClick = { onOpen("routing") })
            Divider()
            SettingRow("Диагностика соединения", "Проверка ядра, сервера, DNS и маршрутов", onClick = { onOpen("diag") })
        }

        Label("Подписка и пинг")
        TCard {
            SettingRow("Настройки провайдера", "Автообновление, интервал, User-Agent, сортировка", onClick = { onOpen("providers") })
            Divider()
            SettingRow("Настройки пинга", "Протокол, отображение, тестовый URL, таймаут", onClick = { onOpen("ping") })
            Divider()
            SettingRow("Только Tunned VPN", "Клиент принимает только подписки Tunned VPN")
            Divider()
            SettingRow("Гео-файлы", "geoip / geosite для правил маршрутизации панели", "Обновить", { Repo.updateGeo(ctx) })
        }

        Label("Приложение")
        TCard {
            SettingRow("О приложении", null, "v$APP_VERSION", { dialog = "about" })
            Divider()
            SettingRow("Сбросить настройки", "Удалить подписки, избранное и правила", onClick = { dialog = "reset" })
        }
    }

    when (dialog) {
        "interval" -> Picker("Интервал проверки", listOf(10, 20, 30, 60, 120).map { it.toString() to "$it с" }, s.checkSec.toString(), { dialog = "" }) { v ->
            Store.updateSettings { it.copy(checkSec = v.toInt()) }
        }
        "samples" -> Picker("Проб на сервер", listOf(3, 5, 8, 10).map { it.toString() to "$it" }, s.samples.toString(), { dialog = "" }) { v ->
            Store.updateSettings { it.copy(samples = v.toInt()) }
        }
        "onloss" -> Picker(
            "При потере соединения",
            listOf("reconnect" to "Переподключать", "disconnect" to "Отключать VPN", "none" to "Ничего не делать"), s.onLoss, { dialog = "" },
        ) { v -> Store.updateSettings { it.copy(onLoss = v) } }
        "ua" -> {
            var text by remember { mutableStateOf(s.userAgent) }
            AlertDialog(
                onDismissRequest = { dialog = "" }, containerColor = p.card,
                title = { Text("User-Agent", color = p.text, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text("Панель выбирает формат подписки по этому значению. Если приходят обычные ссылки вместо JSON — попробуйте INCY/4.0.3.", color = p.sub, fontSize = 14.sp, modifier = Modifier.padding(bottom = 12.dp))
                        OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                },
                confirmButton = { TextButton(onClick = { Store.updateSettings { it.copy(userAgent = text.trim().ifBlank { DEFAULT_UA }) }; dialog = "" }) { Text("Сохранить") } },
                dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Отмена") } },
            )
        }
        "about" -> AlertDialog(
            onDismissRequest = { dialog = "" }, containerColor = p.card,
            title = { Text("Tunned $APP_VERSION", color = p.text, fontWeight = FontWeight.Bold) },
            text = { Text("Клиент подписок Tunned VPN.\nПротоколы: VLESS (Reality), Hysteria2 и другие из Xray-конфигов панели.\nЯдро: Xray-core.", color = p.sub, fontSize = 14.sp, lineHeight = 20.sp) },
            confirmButton = { TextButton(onClick = { dialog = "" }) { Text("Закрыть") } },
        )
        "reset" -> AlertDialog(
            onDismissRequest = { dialog = "" }, containerColor = p.card,
            title = { Text("Сбросить всё?", color = p.text, fontWeight = FontWeight.Bold) },
            text = { Text("Подписки, избранное, правила маршрутизации и настройки будут удалены.", color = p.sub, fontSize = 14.sp) },
            confirmButton = { TextButton(onClick = { Repo.reset(ctx); dialog = "" }) { Text("Сбросить", color = Bad) } },
            dismissButton = { TextButton(onClick = { dialog = "" }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun Picker(title: String, options: List<Pair<String, String>>, selected: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val p = LocalPalette.current
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = p.card,
        title = { Text(title, color = p.text, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                options.forEach { (id, label) ->
                    Text(
                        label, color = if (id == selected) p.accent else p.text, fontSize = 18.sp,
                        fontWeight = if (id == selected) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(id); onDismiss() }.padding(vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}
