package cc.slokker.goatlauncher.ui.home

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import cc.slokker.goatlauncher.data.ImageImport
import cc.slokker.goatlauncher.data.Wallpaper
import cc.slokker.goatlauncher.ui.theme.GoatColors
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * O fundo em ecrã inteiro: uma imagem (da box, de uma fonte online, das fotos livres da app ou de um endereço posto
 * na conta) ou um vídeo ([video], já na box). Sem imagem (ou antes de chegar) fica o fundo escuro do ecrã. Ao mudar
 * de imagem (as fotos trocam de tempos a tempos), a nova entra com um fade lento.
 *
 * [blur]: desfocado (as fotos sempre; os vídeos só no Android 12 ou mais novo, que desfoca no GPU). [playing]: o
 * vídeo anda (senão fica parado na imagem em que estava).
 */
@Composable
fun WallpaperView(
    wallpaper: Wallpaper,
    rotating: Any?,
    modifier: Modifier = Modifier,
    video: File? = null,
    playing: Boolean = false,
    blur: Boolean = false,
) {
    Box(modifier.fillMaxSize()) {
        val context = LocalContext.current
        val image = wallpaperImage(context, wallpaper, rotating)
        if (blur) {
            // Desfocar a foto inteira no GPU só existe no Android 12; a SHIELD está no 11. Uma cópia pequena, desfocada
            // e esticada fica igual a uma desfocagem forte, e não custa nada a desenhar.
            val blurred = rememberBlurredImage(image, BIG_BLUR_W, BIG_BLUR_H, BIG_BLUR_RADIUS)
            Crossfade(targetState = blurred, animationSpec = tween(1200), label = "wallpaperBlur") { bitmap ->
                if (bitmap != null) Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        } else {
            // O Crossfade mantém a imagem anterior enquanto a nova aparece (a nova já vem carregada da cache).
            Crossfade(targetState = image, animationSpec = tween(1200), label = "wallpaper") { model ->
                if (model != null) {
                    AsyncImage(
                        // Do tamanho do ecrã, não maior: as fotos online vêm com 3840 px.
                        model = ImageRequest.Builder(context).data(model).precision(Precision.EXACT).crossfade(400).build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        if (video != null) {
            // Um ecrã de vídeo novo para cada ficheiro: o leitor novo só recebe a superfície de um ecrã acabado de criar
            // (com um ficheiro já na box, o anterior passava ao seguinte sem nunca ficar vazio e o vídeo novo não arrancava).
            key(video) {
                VideoWallpaper(video, playing, blur = blur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

/**
 * A imagem do fundo (URL ou ficheiro), ou null sem imagem. Uma imagem da box só existe na TV onde foi escolhida;
 * noutra TV da conta fica o fundo por defeito. Nas fotos online, na pasta e no vídeo, [rotating] é a de agora.
 */
fun wallpaperImage(context: Context, wallpaper: Wallpaper, rotating: Any?): Any? = when (wallpaper.type) {
    Wallpaper.TYPE_URL -> wallpaper.value
    Wallpaper.TYPE_FILE -> ImageImport.wallpaperFile(context, wallpaper.value).takeIf { it.exists() }
    Wallpaper.TYPE_FOLDER, Wallpaper.TYPE_VIDEO -> rotating
    else -> rotating.takeIf { wallpaper.isOnlinePhotos }
}

/**
 * O fundo em miniatura (128×72) e desfocado, para o vidro das Definições: esticado por trás do painel, como o
 * vidro da GoatTV sobre o vídeo (o Android só tem desfocagem nativa a partir do 12, e a SHIELD está no 11).
 * Sem imagem, ou enquanto ela carrega, é a cor do fundo do ecrã.
 */
@Composable
fun rememberWallpaperBlur(wallpaper: Wallpaper, rotating: Any?): ImageBitmap {
    val context = LocalContext.current
    val image = wallpaperImage(context, wallpaper, rotating)
    val plain = remember {
        Bitmap.createBitmap(BLUR_W, BLUR_H, Bitmap.Config.ARGB_8888).apply { eraseColor(GoatColors.Background.toArgb()) }.asImageBitmap()
    }
    // A miniatura é a do vidro da GoatTV (128×72) e é desfocada como lá. Antes era só reduzida a 64×36 e esticada:
    // sem desfocar, viam-se os quadrados.
    return rememberBlurredImage(image, BLUR_W, BLUR_H) ?: plain
}

/** [image] reduzida a [w]×[h] e desfocada (ver blurInPlace); null sem imagem ou enquanto carrega. */
@Composable
private fun rememberBlurredImage(image: Any?, w: Int, h: Int, radius: Int = 3): ImageBitmap? {
    val context = LocalContext.current
    val blurred by produceState<ImageBitmap?>(null, image) {
        value = image?.let {
            val request = ImageRequest.Builder(context).data(it).size(w, h).scale(Scale.FILL).allowHardware(false).build()
            val loaded = (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap() ?: return@let null
            withContext(Dispatchers.Default) {
                blurInPlace(Bitmap.createScaledBitmap(loaded, w, h, true).copy(Bitmap.Config.ARGB_8888, true), radius).asImageBitmap()
            }
        }
    }
    return blurred
}

/** A cópia do fundo desfocado: pequena (esticada fica macia) e com um raio que dá uma desfocagem média no ecrã. */
private const val BIG_BLUR_W = 320
private const val BIG_BLUR_H = 180
private const val BIG_BLUR_RADIUS = 4

/** A cor de destaque automática: uma cor viva do fundo de agora (ver [vividColor]); null sem imagem ou sem cor. */
@Composable
fun rememberWallpaperAccent(wallpaper: Wallpaper, rotating: Any?): Color? {
    val context = LocalContext.current
    val thumb = rememberBlurredImage(wallpaperImage(context, wallpaper, rotating), 32, 18, radius = 1)
    val color by produceState<Color?>(null, thumb) {
        value = thumb?.let { image ->
            withContext(Dispatchers.Default) {
                val bitmap = image.asAndroidBitmap()
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                vividColor(pixels)
            }
        }
    }
    return color
}

/**
 * A grelha de brilhos (ver measureLuma) de [image] (o que enche o fundo agora: o papel de parede
 * ou a imagem do destaque), para o véu do vidro. null sem imagem ou enquanto carrega.
 */
@Composable
fun rememberLumaGrid(image: Any?): FloatArray? {
    val context = LocalContext.current
    val grid by produceState<FloatArray?>(null, image) {
        value = image?.let {
            val request = ImageRequest.Builder(context).data(it).size(LUMA_W, LUMA_H).scale(Scale.FILL).allowHardware(false).build()
            val loaded = (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap() ?: return@let null
            withContext(Dispatchers.Default) {
                val small = Bitmap.createScaledBitmap(loaded, LUMA_W, LUMA_H, true)
                val pixels = IntArray(LUMA_W * LUMA_H)
                small.getPixels(pixels, 0, LUMA_W, 0, 0, LUMA_W, LUMA_H)
                cc.slokker.goatlauncher.ui.common.measureLuma(pixels, LUMA_W, LUMA_H)
            }
        }
    }
    return grid
}

private const val LUMA_W = 32
private const val LUMA_H = 18
