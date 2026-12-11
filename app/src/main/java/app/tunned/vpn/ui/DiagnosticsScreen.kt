package app.tunned.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tunned.vpn.core.Check
import app.tunned.vpn.core.Diagnostics
import kotlinx.coroutines.launch

@Composable
fun DiagnosticsScreen(onBack: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var results by remember { mutableStateOf<List<Check>?>(null) }
    var running by remember { mutableStateOf(false) }
    fun run() { scope.launch { running = true; results = Diagnostics.run(ctx); running = false } }
    LaunchedEffect(Unit) { run() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 40.dp)) {
        ScreenTitle("Диагностика", onBack)
        Spacer(Modifier.height(16.dp))
        PrimaryButton(if (running) "Проверка…" else "Запустить проверку", onClick = { run() }, enabled = !running)
        Spacer(Modifier.height(14.dp))
        results?.forEachIndexed { i, c ->
            TCard(Modifier.appear(i)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.padding(top = 5.dp).size(10.dp).clip(CircleShape).background(when (c.level) { 0 -> Good; 1 -> Warn; else -> Bad }))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(c.title, color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(c.detail, color = p.sub, fontSize = 13.sp, lineHeight = 18.sp)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Text(
            "Банки и другие сервисы могут проверять IP, регион и сам факт включённого VPN. Маршрутизация по приложениям " +
                "направляет трафик банка напрямую, но не гарантирует, что конкретный банк его примет.",
            color = p.sub, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 10.dp),
        )
    }
}
