package app.tunned.vpn.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tunned.vpn.data.AppState
import app.tunned.vpn.data.Store

private val PRESETS = listOf(
    "Google" to "https://www.gstatic.com/generate_204",
    "Cloudflare" to "https://cp.cloudflare.com/generate_204",
    "Apple" to "https://captive.apple.com/",
)

@Composable
fun PingSettingsScreen(st: AppState, onBack: () -> Unit) {
    val p = LocalPalette.current
    val s = st.settings
    var url by remember { mutableStateOf(s.pingUrl) }
    fun setUrl(v: String) { url = v; Store.updateSettings { it.copy(pingUrl = v.trim()) } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 40.dp)) {
        ScreenTitle("Настройки пинга", onBack)

        Label("Протокол пинга")
        TCard {
            OptionRow("TCP Connect", "Время TCP-соединения с сервером (рекомендуется)", s.pingProtocol == "tcp") { Store.updateSettings { it.copy(pingProtocol = "tcp") } }
            Divider()
            OptionRow("ICMP Ping", "Системный ping до сервера", s.pingProtocol == "icmp") { Store.updateSettings { it.copy(pingProtocol = "icmp") } }
            Divider()
            OptionRow("HTTP GET", "Запрос к тестовому URL через туннель", s.pingProtocol == "http_get") { Store.updateSettings { it.copy(pingProtocol = "http_get") } }
            Divider()
            OptionRow("HTTP HEAD", "Заголовочный запрос к тестовому URL через туннель", s.pingProtocol == "http_head") { Store.updateSettings { it.copy(pingProtocol = "http_head") } }
        }
        Text(
            "HTTP-режимы меряют реальную задержку подключённого сервера через VPN (главный экран, «Проверить», Smart Server). " +
                "Для списка серверов без подключения используется TCP — HTTP до каждого сервера отдельно без туннеля не измерить.",
            color = p.sub, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp),
        )

        Label("Отображение пинга")
        TCard {
            OptionRow("Цифры (мс)", "Числовое значение пинга", s.pingDisplay == "digits") { Store.updateSettings { it.copy(pingDisplay = "digits") } }
            Divider()
            OptionRow("Шкала", "Индикатор уровня сигнала", s.pingDisplay == "bars") { Store.updateSettings { it.copy(pingDisplay = "bars") } }
            Divider()
            OptionRow("Шкала и цифры", "Индикатор и числовое значение", s.pingDisplay == "both") { Store.updateSettings { it.copy(pingDisplay = "both") } }
            Divider()
            OptionRow("Точки", "Зелёная точка, если сервер ответил", s.pingDisplay == "dots") { Store.updateSettings { it.copy(pingDisplay = "dots") } }
        }

        Label("URL для теста")
        OutlinedTextField(
            value = url, onValueChange = { setUrl(it) }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp, color = p.text),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = p.accent, unfocusedBorderColor = p.border,
                focusedContainerColor = p.card, unfocusedContainerColor = p.card, cursorColor = p.accent,
            ),
        )
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PRESETS.forEach { (name, u) -> Chip(name, s.pingUrl == u) { setUrl(u) } }
        }

        Label("Таймаут")
        TCard {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Таймаут", color = p.text, fontSize = 17.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Text("${s.pingTimeout} сек", color = p.accent, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.padding(start = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RoundBtn(Icons.Rounded.Remove, { Store.updateSettings { it.copy(pingTimeout = (it.pingTimeout - 1).coerceAtLeast(1)) } })
                    RoundBtn(Icons.Rounded.Add, { Store.updateSettings { it.copy(pingTimeout = (it.pingTimeout + 1).coerceAtMost(10)) } })
                }
            }
        }
    }
}
