package app.tunned.vpn.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tunned.vpn.data.AppState
import app.tunned.vpn.data.Probe
import app.tunned.vpn.data.Repo
import app.tunned.vpn.data.Server
import app.tunned.vpn.data.Store
import app.tunned.vpn.util.Fmt

private fun arrange(list: List<Server>, sort: String, probes: Map<String, Probe>, favs: Set<String>): List<Server> {
    val base = when (sort) {
        "ping" -> list.sortedBy { probes[it.id]?.takeIf { p -> p.available }?.score ?: Double.MAX_VALUE }
        "name" -> list.sortedBy { it.title.lowercase() }
        else -> list
    }
    return base.sortedByDescending { it.id in favs } // избранные всегда сверху, порядок внутри групп сохраняется
}

@Composable
fun ServersScreen(st: AppState, probes: Map<String, Probe>, onAdd: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("all") } // all / fav / <протокол>
    val labels = st.servers.map { it.label }.distinct()
    val active = if (filter == "all" || filter == "fav" || filter in labels) filter else "all"

    LaunchedEffect(st.servers.size) {
        if (probes.isEmpty() && st.servers.isNotEmpty()) Repo.ping(st.servers)
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(bottom = 130.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Серверы", color = p.text, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            RoundBtn(Icons.Rounded.Refresh, { Repo.refreshAll() })
            Spacer(Modifier.width(8.dp))
            RoundBtn(Icons.Rounded.Speed, { Repo.ping(st.servers) })
            Spacer(Modifier.width(8.dp))
            RoundBtn(Icons.Rounded.Add, onAdd, accent = true)
        }
        val n = st.servers.size
        Text(
            "$n ${Fmt.plural(n, "сервер", "сервера", "серверов")} · пинг — TCP до сервера",
            color = p.sub, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
        )

        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
            placeholder = { Text("Поиск по стране или городу", color = p.sub) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = p.sub) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = p.accent, unfocusedBorderColor = p.border,
                focusedContainerColor = p.card, unfocusedContainerColor = p.card,
                focusedTextColor = p.text, unfocusedTextColor = p.text, cursorColor = p.accent,
            ),
        )

        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Все", active == "all") { filter = "all" }
            Chip("Избранные", active == "fav") { filter = "fav" }
            if (labels.size > 1) labels.forEach { l -> Chip(l, active == l) { filter = l } }
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Сортировка", color = p.sub, fontSize = 13.sp, modifier = Modifier.padding(end = 4.dp))
            listOf("default" to "Порядок", "ping" to "Пинг", "name" to "Имя").forEach { (id, label) ->
                Chip(label, st.settings.sort == id) { Store.updateSettings { it.copy(sort = id) } }
            }
        }

        Spacer(Modifier.height(14.dp))
        PrimaryButton("Выбрать лучший сервер", onClick = { Repo.optimize(ctx, apply = true) }, enabled = st.servers.isNotEmpty(), icon = Icons.Rounded.Bolt)

        if (st.providers.isEmpty()) {
            Spacer(Modifier.height(16.dp))
            TCard {
                Column(Modifier.padding(20.dp)) {
                    Text("Нет серверов", color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text("Нажмите «+» и вставьте ссылку подписки Tunned VPN.", color = p.sub, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }

        var idx = 0
        st.providers.forEach { pr ->
            val shown = arrange(
                pr.servers.filter { s ->
                    (active == "all" || (active == "fav" && s.id in st.favorites) || s.label == active) &&
                        (query.isBlank() || s.title.contains(query, true) || s.location.contains(query, true))
                },
                st.settings.sort, probes, st.favorites,
            )
            var menu by remember { mutableStateOf(false) }
            Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(pr.title, color = p.sub, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(start = 4.dp))
                androidx.compose.foundation.layout.Box {
                    RoundBtn(Icons.Rounded.MoreHoriz, { menu = true })
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Обновить подписку") }, onClick = { menu = false; Repo.refresh(pr.id) })
                        DropdownMenuItem(text = { Text("Удалить подписку") }, onClick = { menu = false; Repo.delete(pr.id) })
                    }
                }
            }
            shown.forEach { s ->
                ServerCard(
                    s, selected = s.id == st.selected()?.id, probe = probes[s.id], fav = s.id in st.favorites, pingMode = st.settings.pingDisplay,
                    onClick = { Repo.select(ctx, s) }, onFav = { Repo.toggleFavorite(s.id) },
                ).also { }
                Spacer(Modifier.height(10.dp))
                idx++
            }
            if (shown.isEmpty()) Text("Ничего не найдено", color = p.sub, fontSize = 14.sp, modifier = Modifier.padding(8.dp))
        }
    }
}
