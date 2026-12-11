package app.tunned.vpn.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tunned.vpn.data.Repo
import app.tunned.vpn.data.Store
import app.tunned.vpn.vpn.VpnController

@Composable
fun AppRoot(onToggleVpn: () -> Unit) {
    val st by Store.state.collectAsState()
    val probes by Store.probes.collectAsState()
    val vpn by VpnController.state.collectAsState()
    val busy by Repo.busy.collectAsState()
    val p = LocalPalette.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var sub by rememberSaveable { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { Repo.messages.collect { snack.showSnackbar(it) } }
    BackHandler(enabled = sub.isNotEmpty()) { sub = "" }

    Box(Modifier.fillMaxSize().background(p.bg)) {
        AnimatedContent(
            targetState = if (sub.isNotEmpty()) "sub:$sub" else "tab:$tab",
            transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(140)) },
            label = "screens",
        ) { key ->
            when (key) {
                "sub:routing" -> RoutingScreen(st) { sub = "" }
                "sub:avatar" -> AvatarScreen(st) { sub = "" }
                "sub:diag" -> DiagnosticsScreen { sub = "" }
                "sub:providers" -> ProviderSettingsScreen(st) { sub = "" }
                "sub:ping" -> PingSettingsScreen(st) { sub = "" }
                "tab:1" -> ServersScreen(st, probes, onAdd = { showAdd = true })
                "tab:2" -> OptimizeScreen(st, probes)
                "tab:3" -> SettingsScreen(st) { sub = it }
                else -> HomeScreen(st, vpn, onToggleVpn, onAdd = { showAdd = true }, onServers = { tab = 1 }, onRouting = { sub = "routing" })
            }
        }
        if (busy > 0) {
            LinearProgressIndicator(
                Modifier.fillMaxWidth().statusBarsPadding().align(Alignment.TopCenter),
                color = p.accent, trackColor = Color.Transparent,
            )
        }
        SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (sub.isEmpty()) 96.dp else 16.dp, start = 12.dp, end = 12.dp))
        if (sub.isEmpty()) BottomBar(tab, { tab = it }, Modifier.align(Alignment.BottomCenter))
        if (showAdd) AddDialog(onDismiss = { showAdd = false })
    }
}

@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(30.dp)
    val items = listOf<Pair<ImageVector, String>>(
        Icons.Rounded.Home to "Главная", Icons.Rounded.Dns to "Серверы",
        Icons.Rounded.Bolt to "Оптимизация", Icons.Rounded.Settings to "Настройки",
    )
    Row(
        modifier.navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth()
            .clip(shape).background(if (p.dark && p.id == "black") p.card.copy(alpha = 0.94f) else p.card)
            .border(1.dp, p.border, shape).padding(5.dp),
    ) {
        items.forEachIndexed { i, (icon, label) ->
            val on = i == selected
            val itemShape = RoundedCornerShape(24.dp)
            Column(
                Modifier.weight(1f).clip(itemShape).background(if (on) p.chip else Color.Transparent)
                    .clickable { onSelect(i) }.padding(vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(icon, null, tint = if (on) p.accent else p.sub, modifier = Modifier.size(24.dp))
                Text(label, color = if (on) p.text else p.sub, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

@Composable
private fun AddDialog(onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val clip = LocalClipboardManager.current
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = p.card,
        title = { Text("Добавить подписку", color = p.text, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("Ссылка подписки Tunned VPN: https://… или happ://, incy://", color = p.sub, fontSize = 14.sp)
                OutlinedTextField(value = text, onValueChange = { text = it }, minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                Row(
                    Modifier.padding(top = 10.dp).clip(RoundedCornerShape(12.dp)).clickable { clip.getText()?.text?.let { text = it } }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.ContentPaste, null, tint = p.accent, modifier = Modifier.size(20.dp))
                    Text("  Вставить из буфера", color = p.accent, fontSize = 15.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = { if (text.isNotBlank()) Repo.importText(text); onDismiss() }) { Text("Добавить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
