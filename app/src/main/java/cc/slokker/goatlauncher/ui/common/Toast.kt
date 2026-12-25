package cc.slokker.goatlauncher.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Um aviso curto, em cima ao meio, como a ilha da GoatTV: um ponto preto aparece, abre-se à medida do texto e, quando [text]
 * passa a null, volta a ser um ponto e desaparece. Um aviso a seguir a outro muda no sítio.
 */
@Composable
fun ToastIsland(text: String?, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf<String?>(null) }
    if (text != null) shown = text
    // O ponto a aparecer, a abrir para os lados, e as palavras (que entram a seguir e são as primeiras a sair).
    val dot = remember { Animatable(0f) }
    val open = remember { Animatable(0f) }
    val words = remember { Animatable(0f) }
    LaunchedEffect(text == null) {
        if (text != null) {
            // O primeiro frame é o de construir o aviso.
            repeat(2) { withFrameNanos { } }
            launch { dot.animateTo(1f, popupSpring(0.26f, 0.8f)) }
            launch {
                delay(50)
                open.animateTo(1f, popupSpring(0.5f, 0.7f))
            }
            delay(150)
            words.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
        } else if (shown != null) {
            launch { words.animateTo(0f, tween(130)) }
            launch { open.animateTo(0f, popupSpring(0.36f, 1f)) }
            delay(170)
            dot.animateTo(0f, tween(150))
            shown = null
        }
    }
    val said = shown ?: return
    Box(
        modifier
            .padding(top = 18.dp)
            .height(IslandHeight)
            .graphicsLayer()
            .drawBehind {
                val h = size.height * dot.value
                val w = lerp(h, size.width, open.value).coerceAtLeast(h)
                if (h > 1f) drawPopup(Rect(Offset((size.width - w) / 2, (size.height - h) / 2), Size(w, h)), h / 2)
            }
            .semantics { liveRegion = LiveRegionMode.Polite },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            said,
            Modifier.padding(horizontal = 20.dp).graphicsLayer { alpha = words.value },
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
        )
    }
}

private val IslandHeight = 38.dp
