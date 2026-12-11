package app.tunned.vpn.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tunned.vpn.data.AppState
import app.tunned.vpn.data.Repo
import app.tunned.vpn.data.Store
import app.tunned.vpn.util.AppInfo
import app.tunned.vpn.util.Apps
import app.tunned.vpn.vpn.VpnController
import app.tunned.vpn.vpn.VpnState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun RoutingScreen(st: AppState, onBack: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val vpn by VpnController.state.collectAsState()
    var apps by remember { mutableStateOf<List<AppInfo>?>(null) }
    var query by remember { mutableStateOf("") }
    var dirty by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { apps = withContext(Dispatchers.IO) { Apps.installed(ctx) } }

    val bypass = st.settings.routeMode == "bypass"
    val chosen = if (bypass) st.bypassApps else st.vpnApps

    fun toggle(pkg: String) {
        Store.update { s ->
            if (bypass) s.copy(bypassApps = if (pkg in s.bypassApps) s.bypassApps - pkg else s.bypassApps + pkg)
            else s.copy(vpnApps = if (pkg in s.vpnApps) s.vpnApps - pkg else s.vpnApps + pkg)
        }
        dirty = true
    }

    val list = apps.orEmpty().filter { query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true) }
        .sortedByDescending { it.pkg in chosen }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        ScreenTitle("Маршрутизация", onBack)
        Spacer(Modifier.height(16.dp))
        Segmented(
            listOf("bypass" to "Все через VPN", "only" to "Только выбранные"), st.settings.routeMode,
        ) { m -> Store.updateSettings { it.copy(routeMode = m) }; dirty = true }
        Text(
            if (bypass) "Всё идёт через VPN, включая YouTube. Отмеченные приложения работают напрямую — например, банки."
            else "Через VPN идут только отмеченные приложения, остальные работают напрямую.",
            color = p.sub, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 10.dp, bottom = 12.dp),
        )
        if (bypass) {
            PrimaryButton("Банки РФ — напрямую", onClick = {
                val found = Apps.bankPackages.intersect(apps.orEmpty().map { it.pkg }.toSet())
                if (found.isEmpty()) Repo.messages.tryEmit("Банковские приложения из списка не найдены — отметьте нужные вручную")
                else {
                    Store.update { it.copy(bypassApps = it.bypassApps + found) }
                    dirty = true
                    Repo.messages.tryEmit("Напрямую: ${found.size} банк. приложений")
                }
            })
            Spacer(Modifier.height(8.dp))
        }
        if (dirty && (vpn is VpnState.On || vpn is VpnState.Connecting)) {
            PrimaryButton("Применить и переподключить VPN", onClick = { VpnController.start(ctx); dirty = false })
            Spacer(Modifier.height(8.dp))
        }
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            placeholder = { Text("Поиск приложения", color = p.sub) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = p.sub) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = p.accent, unfocusedBorderColor = p.border,
                focusedContainerColor = p.card, unfocusedContainerColor = p.card,
                focusedTextColor = p.text, unfocusedTextColor = p.text, cursorColor = p.accent,
            ),
        )
        Text(
            if (apps == null) "Загрузка списка…" else "Приложений: ${list.size} · отмечено: ${chosen.size}",
            color = p.sub, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
        )
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 40.dp)) {
            items(list, key = { it.pkg }) { app ->
                val icon by produceState<ImageBitmap?>(null, app.pkg) { value = withContext(Dispatchers.IO) { Apps.icon(ctx, app.pkg) } }
                val on = app.pkg in chosen
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { toggle(app.pkg) }.padding(vertical = 10.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))) { icon?.let { Image(it, null, Modifier.size(40.dp)) } }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(app.label, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val route = if (bypass) (if (on) "Напрямую" else "Через VPN") else (if (on) "Через VPN" else "Напрямую")
                        Text(route, color = if (route == "Через VPN") p.accent else p.sub, fontSize = 12.sp)
                    }
                    Switch(
                        checked = on, onCheckedChange = { toggle(app.pkg) },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = p.accent, checkedThumbColor = p.onAccent,
                            uncheckedTrackColor = p.chip, uncheckedThumbColor = p.sub, uncheckedBorderColor = p.border,
                        ),
                    )
                }
            }
        }
    }
}
