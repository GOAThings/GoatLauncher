package cc.slokker.goatlauncher.ui.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import cc.slokker.goatlauncher.data.AerialCache
import cc.slokker.goatlauncher.data.AerialVideos
import cc.slokker.goatlauncher.data.VideoWallpapers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

/**
 * O fundo do modo "Vistas aéreas": os vídeos de [AerialVideos] a rodar, cada um o seu tempo ([AerialVideos.playMs]),
 * com um fade de um para o outro. Primeiro os que já estão na box (arrancam logo); os outros descarregam enquanto o
 * de agora passa. Enquanto o primeiro descarrega (box vazia), vê-se uma imagem dele. Sem rede e sem nada na box, fica
 * essa imagem.
 *
 * [onClip] diz qual está a aparecer (para o sítio e o autor por baixo das horas).
 */
@Composable
fun AerialBackdrop(cache: AerialCache, onClip: (VideoWallpapers.Entry?) -> Unit, modifier: Modifier = Modifier) {
    val report by rememberUpdatedState(onClip)
    // O vídeo a passar (e o ficheiro dele), e o que se está a descarregar quando ainda não há nenhum.
    var playing by remember { mutableStateOf<Pair<VideoWallpapers.Entry, File>?>(null) }
    var waiting by remember { mutableStateOf<VideoWallpapers.Entry?>(null) }

    LaunchedEffect(cache) {
        while (true) {
            // Uma volta: os da box primeiro (sem esperar pela rede), depois os outros, cada grupo baralhado.
            val onBox = cache.cached().shuffled()
            val order = onBox + (AerialVideos.ALL - onBox.toSet()).shuffled()
            var shown = 0
            for ((i, entry) in order.withIndex()) {
                if (playing == null) {
                    waiting = entry
                    report(entry)
                }
                val file = cache.file(entry, keep = setOfNotNull(playing?.first?.id)) ?: continue
                // O anterior já passou o seu tempo (ver em baixo): este entra agora.
                playing = entry to file
                waiting = null
                report(entry)
                shown++
                // O seguinte descarrega enquanto este passa; se demorar mais, este continua (dá voltas) até ele chegar.
                val next = order.getOrNull(i + 1)
                if (next != null) launch { cache.file(next, keep = setOf(entry.id)) }
                delay(AerialVideos.playMs(entry))
            }
            // Nenhum na volta toda (sem rede): tenta outra vez daqui a um bocado.
            if (shown == 0) delay(RETRY_MS)
        }
    }

    Box(modifier.fillMaxSize().background(Color.Black)) {
        // A imagem do vídeo: enquanto o primeiro descarrega, e por baixo de cada um até a primeira imagem chegar.
        val poster = (playing?.first ?: waiting)?.let { VideoWallpapers.posterUrl(it) }
        Crossfade(targetState = poster, animationSpec = tween(FADE_MS), label = "aerialPoster") { url ->
            if (url != null) AsyncImage(url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        // Um ecrã de vídeo por ficheiro: o anterior continua a passar durante o fade para o seguinte.
        Crossfade(targetState = playing?.second, animationSpec = tween(FADE_MS), label = "aerialVideo") { file ->
            if (file != null) VideoWallpaper(file, playing = true, blur = false, modifier = Modifier.fillMaxSize())
        }
    }
}

private const val FADE_MS = 1_500
private const val RETRY_MS = 60_000L
