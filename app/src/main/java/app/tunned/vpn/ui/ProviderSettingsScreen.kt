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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tunned.vpn.data.AppState
import app.tunned.vpn.data.DEFAULT_UA
import app.tunned.vpn.data.Store

@Composable
fun ProviderSettingsScreen(st: AppState, onBack: () -> Unit) {
    val p = LocalPalette.current
    val s = st.settings
    var ua by remember { mutableStateOf(s.userAgent) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 40.dp)) {
        ScreenTitle("Настройки провайдера", onBack)

        Label("Обновление")
        TCard {
            SwitchRow("Автообновление", "Обновлять подписку по интервалу, пока приложение или VPN работают", s.autoUpdate) { v -> Store.updateSettings { it.copy(autoUpdate = v) } }
            Divider()
            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                Text("Интервал обновления", color = p.text, fontSize = 17.sp)
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1, 2, 6, 12, 24).forEach { h -> Chip("$h ч", s.updateHours == h) { Store.updateSettings { it.copy(updateHours = h) } } }
                }
            }
            Divider()
            SwitchRow("Уведомлять об обновлениях", "Показывать уведомление после автообновления", s.notifyUpdates) { v -> Store.updateSettings { it.copy(notifyUpdates = v) } }
        }

        Label("При запуске")
        TCard {
            SwitchRow("Обновлять при запуске", "Обновлять подписку при открытии приложения", s.updateOnLaunch) { v -> Store.updateSettings { it.copy(updateOnLaunch = v) } }
            Divider()
            SwitchRow("Пинг при запуске", "Измерять задержку серверов при открытии", s.pingOnLaunch) { v -> Store.updateSettings { it.copy(pingOnLaunch = v) } }
            Divider()
            SwitchRow("Пинг при обновлении", "Измерять задержку серверов после обновления подписки", s.pingOnUpdate) { v -> Store.updateSettings { it.copy(pingOnUpdate = v) } }
        }

        Label("Сеть")
        TCard {
            SwitchRow("Отправлять HWID", "Отправлять ID устройства при обновлении (нужно панелям с лимитом устройств)", s.sendHwid) { v -> Store.updateSettings { it.copy(sendHwid = v) } }
        }

        Label("User-Agent")
        OutlinedTextField(
            value = ua, onValueChange = { ua = it; Store.updateSettings { st0 -> st0.copy(userAgent = it.trim().ifBlank { DEFAULT_UA }) } },
            singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 15.sp, color = p.text),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = p.accent, unfocusedBorderColor = p.border,
                focusedContainerColor = p.card, unfocusedContainerColor = p.card, cursorColor = p.accent,
            ),
        )
        Text(
            "Панель выбирает формат подписки по User-Agent. Если с вашим значением серверов нет, клиент сам попробует INCY и Happ.",
            color = p.sub, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 8.dp),
        )

        Label("Список серверов")
        TCard {
            OptionRow("По умолчанию", "Порядок из подписки", s.sort == "default") { Store.updateSettings { it.copy(sort = "default") } }
            Divider()
            OptionRow("По пингу", "Сначала самые быстрые", s.sort == "ping") { Store.updateSettings { it.copy(sort = "ping") } }
            Divider()
            OptionRow("По имени", "По алфавиту", s.sort == "name") { Store.updateSettings { it.copy(sort = "name") } }
        }
    }
}
