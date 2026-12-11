package app.tunned.vpn.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tunned.vpn.data.AppState
import app.tunned.vpn.data.Repo
import app.tunned.vpn.data.Store
import app.tunned.vpn.util.Avatars
import app.tunned.vpn.util.IconSwitcher
import kotlinx.coroutines.launch

@Composable
fun AvatarScreen(st: AppState, onBack: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val applied = st.settings.avatar
    var pick by remember { mutableStateOf(applied) }
    val bump = remember { Animatable(1f) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 40.dp)) {
        ScreenTitle("Аватар", onBack)
        Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
            Crossfade(pick, label = "avatar") { id ->
                Image(
                    painterResource(Avatars.of(id).res), null,
                    Modifier.size(132.dp).scale(bump.value).clip(RoundedCornerShape(36.dp)),
                )
            }
        }
        Text(Avatars.of(pick).title, color = p.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text(
            if (pick == applied) "Сейчас используется" else "Нажмите «Применить»",
            color = if (pick == applied) Good else p.sub, fontSize = 13.sp, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 24.dp),
        )

        Avatars.all.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { a ->
                    val on = a.id == pick
                    Image(
                        painterResource(a.res), null,
                        Modifier.size(92.dp).clip(RoundedCornerShape(26.dp))
                            .border(if (on) 3.dp else 1.dp, if (on) p.accent else p.border, RoundedCornerShape(26.dp))
                            .clickable { pick = a.id },
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        PrimaryButton("Применить", enabled = pick != applied, onClick = {
            Store.updateSettings { it.copy(avatar = pick) }
            IconSwitcher.set(ctx, pick)
            Repo.messages.tryEmit("Аватар применён")
            scope.launch {
                bump.animateTo(1.14f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                bump.animateTo(1f)
            }
        })
        Text(
            "Аватар меняется на главном экране, в настройках, в уведомлении и в иконке приложения на рабочем столе " +
                "(лаунчер может обновить иконку с задержкой).",
            color = p.sub, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 14.dp),
        )
    }
}
