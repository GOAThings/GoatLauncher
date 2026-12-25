package cc.slokker.goatlauncher.ui.home

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import cc.slokker.goatlauncher.data.AccountSettings
import cc.slokker.goatlauncher.data.ImageImport
import cc.slokker.goatlauncher.data.Wallpaper
import cc.slokker.goatlauncher.data.wallpaper
import cc.slokker.goatlauncher.ui.state.NightClock
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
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
            // Do tamanho do ecrã, não maior: as fotos online vêm com 3840 px.
            val screen = context.resources.displayMetrics
            val request = remember(image, screen.widthPixels, screen.heightPixels) {
                ImageRequest.Builder(context).data(image).wallpaper().size(screen.widthPixels, screen.heightPixels).scale(Scale.FILL).precision(Precision.EXACT).build()
            }
            val state by rememberAsyncImagePainter(request).state.collectAsState()
            // Enquanto a nova carrega fica a anterior; sem imagem nenhuma, o fundo escuro.
            var picture by remember { mutableStateOf<Painter?>(null) }
            when (val s = state) {
                is AsyncImagePainter.State.Success -> picture = s.painter
                is AsyncImagePainter.State.Error -> if (image == null) picture = null
                else -> Unit
            }
            PictureFade(picture, FADE_MS)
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
 * [picture] a encher a caixa; quando muda, a nova entra por cima da anterior em [ms]. As imagens desenham-se já transparentes,
 * sem camadas: o Crossfade do Compose punha o ecrã inteiro em camadas à parte durante a troca, e na SHIELD a 4K isso eram uns
 * 10 ms de GPU por frame. [alpha] lê-se só ao desenhar. [shade]: quanto preto leva por cima (0 = nada).
 */
@Composable
internal fun PictureFade(picture: Painter?, ms: Int, modifier: Modifier = Modifier, shade: Float = 0f, alpha: () -> Float = { 1f }) {
    val dark = remember(shade) { if (shade > 0f) ColorFilter.tint((1f - shade).let { Color(it, it, it) }, BlendMode.Modulate) else null }
    var current by remember { mutableStateOf(picture) }
    var previous by remember { mutableStateOf<Painter?>(null) }
    val mix = remember { Animatable(1f) }
    LaunchedEffect(picture) {
        if (picture === current) return@LaunchedEffect
        // A meio de outra troca, a que se vê mais é a que fica por baixo.
        if (mix.value > 0.5f || previous == null) previous = current
        mix.snapTo(0f)
        current = picture
        mix.animateTo(1f, tween(ms))
        previous = null
    }
    Spacer(
        modifier.fillMaxSize().drawBehind {
            val a = alpha()
            if (a <= 0f) return@drawBehind
            clipRect {
                val m = mix.value
                val now = current
                // A nova cobre a anterior: mostrar as duas a meio deixava ver o fundo, e a imagem escurecia a meio da troca.
                previous?.let { drawCropped(it, a * if (now == null) 1f - m else 1f, dark) }
                if (now != null) drawCropped(now, a * m, dark)
            }
        },
    )
}

/** [painter] a encher a caixa como o ContentScale.Crop (ao centro), com [alpha] e [filter]. */
private fun DrawScope.drawCropped(painter: Painter, alpha: Float, filter: ColorFilter?) {
    if (alpha <= 0f) return
    val intrinsic = painter.intrinsicSize
    if (intrinsic.isUnspecified || intrinsic.width <= 0f || intrinsic.height <= 0f) {
        with(painter) { draw(size, alpha, filter) }
        return
    }
    val scale = maxOf(size.width / intrinsic.width, size.height / intrinsic.height)
    val w = intrinsic.width * scale
    val h = intrinsic.height * scale
    translate((size.width - w) / 2f, (size.height - h) / 2f) {
        with(painter) { draw(Size(w, h), alpha, filter) }
    }
}

/** O papel de parede novo entra devagar. */
private const val FADE_MS = 1200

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

/** Quanto preto fica por cima do fundo: o modo noite e o "Escurecer o fundo" ([dim], ver AccountSettings.DIM_LEVELS) juntam-se. */
fun wallpaperShade(night: Boolean, dim: Int): Float =
    1f - (1f - if (night) NightClock.DIM else 0f) * (1f - AccountSettings.dimAlpha(dim))

/** [image] reduzida a [w]×[h] e desfocada (ver blurInPlace); null sem imagem ou enquanto carrega. */
@Composable
private fun rememberBlurredImage(image: Any?, w: Int, h: Int, radius: Int = 3): ImageBitmap? {
    val context = LocalContext.current
    val blurred by produceState<ImageBitmap?>(null, image) {
        value = image?.let {
            val request = ImageRequest.Builder(context).data(it).wallpaper().size(w, h).scale(Scale.FILL).allowHardware(false).build()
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
            val request = ImageRequest.Builder(context).data(it).wallpaper().size(LUMA_W, LUMA_H).scale(Scale.FILL).allowHardware(false).build()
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
