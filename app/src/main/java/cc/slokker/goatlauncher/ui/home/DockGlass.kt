package cc.slokker.goatlauncher.ui.home

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PathMeasure
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import cc.slokker.goatlauncher.data.AccountSettings
import cc.slokker.goatlauncher.data.wallpaper
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Scale
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

/*
 * O vidro da doca da Apple TV, como o do tvOS 27 (medido nas imagens que a Apple publica): o papel de parede por trás
 * dela um pouco desfocado, o preto levantado só 8 a 12%, uma linha de luz à volta, mais forte em cima, e junto à borda a
 * imagem mais nítida e dobrada para dentro, como na curva de uma lente.
 *
 * Nada disto se calcula em cada frame. As cópias do papel de parede fazem-se uma vez por foto, já com os véus do ecrã
 * inicial e com o tom do vidro; a doca desenha-as com uma malha que as dobra nas bordas. A descer a página só muda o sítio
 * de onde a malha as lê. Num fundo em vídeo não há cópias (copiá-lo em andamento fazia a TV engasgar): o vidro fica só com
 * o tom e a luz.
 */

/** O ecrã inteiro onde a doca se desenha (o da TV, ou o da pré-visualização): para o vidro saber o que tem por trás. */
internal class ScreenPlace {
    var coordinates: LayoutCoordinates? = null
}

internal val LocalScreenPlace = staticCompositionLocalOf { ScreenPlace() }

/**
 * Como fica o vidro: [shade] é o preto por cima do papel de parede (ver [wallpaperShade]), [tint] o branco que o vidro
 * junta, [rim] a força da linha de luz e [blurred] se o papel de parede já está desfocado (Definições → Fundo). [far]: há
 * também a cópia muito desfocada que fica por trás das apps no tema Apple TV (ver [FarBackdrop]).
 */
@Immutable
internal data class DockLook(val shade: Float, val tint: Float, val rim: Float, val blurred: Boolean, val far: Boolean = false) {
    companion object {
        fun of(account: AccountSettings, night: Boolean) = DockLook(
            shade = wallpaperShade(night, account.wallpaperDim),
            tint = if (night) 0.08f else 0.12f,
            rim = if (night) 0.6f else 1f,
            blurred = account.wallpaperBlur,
            far = HomeStyle.of(account) == HomeStyle.FullAppleTv,
        )
    }
}

/**
 * O papel de parede [image] como a doca o mostra: desfocado no meio ([soft]) e nítido junto à borda ([sharp]). No tema Apple
 * TV, também muito desfocado, por trás das apps ([far]) e através do vidro ([farGlass]).
 */
internal class DockBackdrop(val image: Any, val soft: Bitmap, val sharp: Bitmap, val far: Bitmap? = null, val farGlass: Bitmap? = null) {
    val softShader = BitmapShader(soft, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    val sharpShader = BitmapShader(sharp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    val farShader = farGlass?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
}

/** As cópias de [image] para os vidros de um ecrã, sempre certas com ele e com o [look]. */
@Composable
internal fun rememberGlassCopies(image: Any?, look: DockLook): GlassCopies {
    val copies = remember { GlassCopies(look) }
    LoadGlassCopies(copies, image, look)
    return copies
}

/** Mantém [copies] com as de [image]. À parte: uma foto nova ou o modo noite não voltam a compor quem as desenha. */
@Composable
internal fun LoadGlassCopies(copies: GlassCopies, image: Any?, look: DockLook) {
    val backdrop = rememberDockBackdrop(image, look)
    SideEffect { if (copies.look != look) copies.look = look }
    LaunchedEffect(backdrop) { copies.to(backdrop) }
}

/** [image] para os vidros (ver [dockBackdropOf]); null sem imagem, e até a primeira estar pronta. */
@Composable
private fun rememberDockBackdrop(image: Any?, look: DockLook): DockBackdrop? {
    val context = LocalContext.current
    val screen = LocalConfiguration.current
    val height = (COPY_W * screen.screenHeightDp.toFloat() / screen.screenWidthDp).roundToInt().coerceIn(1, COPY_W)
    val backdrop by produceState<DockBackdrop?>(null, image, look, height) {
        value = image?.let {
            // Só serve para daqui saírem as cópias: não fica na cache.
            val request = ImageRequest.Builder(context).data(it).wallpaper().size(COPY_W, height).scale(Scale.FILL)
                .allowHardware(false).memoryCachePolicy(CachePolicy.DISABLED).build()
            val photo = (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap() ?: return@let null
            withContext(Dispatchers.Default) { dockBackdropOf(it, photo, COPY_W, height, look) }
        }
    }
    return backdrop
}

/**
 * As cópias de [photo] para a doca: a encher [w]×[h] como enche o ecrã (ao centro, cortada no que sobra), escurecidas como
 * o ecrã inicial a escurece naquele sítio ([DockLook.shade] e o véu de cima e de baixo) e com o branco do vidro.
 */
private fun dockBackdropOf(image: Any, photo: Bitmap, w: Int, h: Int, look: DockLook): DockBackdrop {
    val sharp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val scale = maxOf(w.toFloat() / photo.width, h.toFloat() / photo.height)
    val fill = Matrix().apply {
        setScale(scale, scale)
        postTranslate((w - photo.width * scale) / 2, (h - photo.height * scale) / 2)
    }
    Canvas(sharp).drawBitmap(photo, fill, Paint(Paint.FILTER_BITMAP_FLAG))
    // Com o papel de parede já desfocado, não há nada nítido para mostrar na borda.
    if (look.blurred) blurInPlace(sharp, STRONG_BLUR)
    val soft = if (look.blurred) sharp else blurInPlace(sharp.copy(Bitmap.Config.ARGB_8888, true), LIGHT_BLUR)
    // Pequena: esticada ao ecrã inteiro continua macia, e não pesa nada.
    val far = if (look.far) blurInPlace(Bitmap.createScaledBitmap(soft, w / FAR_SMALLER, h / FAR_SMALLER, true).copy(Bitmap.Config.ARGB_8888, true), FAR_BLUR) else null
    val farGlass = far?.copy(Bitmap.Config.ARGB_8888, true)
    toned(sharp, look.shade, look.tint, ::screenVeil)
    if (soft !== sharp) toned(soft, look.shade, look.tint, ::screenVeil)
    far?.let { toned(it, look.shade, 0f) { FAR_SHADE } }
    farGlass?.let { toned(it, look.shade, look.tint) { FAR_SHADE } }
    val middle = soft.onGpu()
    return DockBackdrop(image, middle, if (soft === sharp) middle else sharp.onGpu(), far?.onGpu(), farGlass?.onGpu())
}

/**
 * A mesma imagem, só na memória da placa gráfica. A normal ocupava as duas, e a passagem de uma para a outra fazia-se a meio do
 * frame em que o fundo muda (uns milissegundos).
 */
private fun Bitmap.onGpu(): Bitmap {
    val copy = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) runCatching { copy(Bitmap.Config.HARDWARE, false) }.getOrNull() else null
    if (copy == null) prepareToDraw() else recycle()
    return copy ?: this
}

/** Escurece [copy] com o preto [shade] e, a cada altura (0 em cima, 1 em baixo), o [veil], e junta-lhe o branco [tint]. */
private fun toned(copy: Bitmap, shade: Float, tint: Float, veil: (Float) -> Float) {
    val w = copy.width
    val h = copy.height
    val row = IntArray(w)
    for (y in 0 until h) {
        val keep = (1f - shade) * (1f - veil((y + 0.5f) / h)) * (1f - tint)
        copy.getPixels(row, 0, w, 0, y, w, 1)
        for (x in 0 until w) {
            // Os valores arredondam-se ora para cima, ora para baixo: sem o grão da foto, um céu liso ficava às faixas.
            val add = tint * 255 + DITHER[(y and 3) * 4 + (x and 3)]
            val p = row[x]
            val r = ((p shr 16 and 0xFF) * keep + add).toInt()
            val g = ((p shr 8 and 0xFF) * keep + add).toInt()
            val b = ((p and 0xFF) * keep + add).toInt()
            row[x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        copy.setPixels(row, 0, w, 0, y, w, 1)
    }
}

/**
 * O vidro, com os cantos [shape]. [moved]: o que faz mudar o sítio dele (quanto a página desceu); lê-se só ao desenhar: a
 * mexer-se, o vidro mostra o que passa a ter por trás. [lowered]: quanto o fundo já está desfocado (ver [FarBackdrop]).
 *
 * Com outro separador aberto, o Início fica guardado longe do ecrã (ver BuildThenFade): uma foto que mudasse entretanto
 * desenhava-se com o que lá não há, e ao voltar ficava um cinzento liso. Por isso volta a desenhar-se sempre que o sítio muda.
 */
@Composable
internal fun DockGlass(copies: GlassCopies, shape: Shape, modifier: Modifier = Modifier, moved: () -> Any = { 0 }, lowered: () -> Float = { 0f }) {
    val screen = LocalScreenPlace.current
    val place = remember { ScreenPlace() }
    var at by remember { mutableStateOf(Offset.Unspecified) }
    Spacer(
        modifier
            .onPlaced { place.coordinates = it }
            .onGloballyPositioned { at = it.positionInWindow() }
            // Numa camada sua: a descer, e quando a cópia muda, só o vidro se volta a desenhar.
            .graphicsLayer()
            .drawWithCache {
                val outline = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@drawWithCache)) }
                val pane = GlassPane(outline.asAndroidPath(), size, density)
                onDrawBehind {
                    moved()
                    if (at.isUnspecified) return@onDrawBehind
                    val low = lowered()
                    val canvas = drawContext.canvas.nativeCanvas
                    val here = place.on(screen)
                    val old = copies.old
                    val new = copies.new
                    val f = copies.progress.value
                    // Sem cópias (um fundo liso ou em vídeo): só o tom, sobre o que lá está.
                    if (here == null || new == null || (old == null && f < 1f)) pane.drawTint(canvas, copies.look.tint)
                    if (here != null) {
                        if (old != null && f < 1f) pane.drawBackdrop(canvas, old, here, if (new == null) 1f - f else 1f, low)
                        if (new != null) pane.drawBackdrop(canvas, new, here, f, low)
                    }
                    pane.drawRim(canvas, copies.look.rim)
                }
            },
    )
}

/**
 * O fundo muito desfocado e escurecido por trás das apps, no tema Apple TV: tapa o papel de parede à medida que se desce
 * ([lowered], de 0 a 1; lê-se só ao desenhar). Sem cópia, só escurece.
 */
@Composable
internal fun FarBackdrop(copies: GlassCopies, lowered: () -> Float) {
    val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    val area = remember { android.graphics.RectF() }
    Spacer(
        Modifier.fillMaxSize().drawBehind {
            val seen = lowered()
            if (seen <= 0f) return@drawBehind
            val canvas = drawContext.canvas.nativeCanvas
            area.set(0f, 0f, size.width, size.height)
            val old = copies.old?.far
            val new = copies.new?.far
            val f = copies.progress.value
            if (new == null || (old == null && f < 1f)) drawRect(androidx.compose.ui.graphics.Color.Black, alpha = seen * FAR_SHADE)
            fun draw(copy: Bitmap, alpha: Float) {
                paint.alpha = (seen * alpha * 255).roundToInt()
                canvas.drawBitmap(copy, null, area, paint)
            }
            if (old != null && f < 1f) draw(old, if (new == null) 1f - f else 1f)
            if (new != null) draw(new, f)
        },
    )
}

/**
 * As cópias do papel de parede para os vidros do ecrã ([look]: como ficam), e a troca de umas para outras: com a foto, ao
 * ritmo do papel de parede; com o dia e a noite, ao do escurecer.
 */
@Stable
internal class GlassCopies(look: DockLook) {
    var look by mutableStateOf(look)
    var old by mutableStateOf<DockBackdrop?>(null)
        private set
    var new by mutableStateOf<DockBackdrop?>(null)
        private set
    val progress = Animatable(1f)

    suspend fun to(next: DockBackdrop?) {
        if (next === new) return
        val before = new
        progress.snapTo(0f)
        old = before
        new = next
        progress.animateTo(1f, tween(if (before != null && next != null && before.image != next.image) PHOTO_MS else SHADE_MS))
        old = null
    }
}

/** Onde a doca está no ecrã e o tamanho dele, em px dela. */
private class GlassPlace(val offset: Offset, val screen: Size)

private fun ScreenPlace.on(screen: ScreenPlace): GlassPlace? {
    val mine = coordinates?.takeIf { it.isAttached } ?: return null
    val all = screen.coordinates?.takeIf { it.isAttached } ?: return null
    return GlassPlace(all.localPositionOf(mine, Offset.Zero), Size(all.size.width.toFloat(), all.size.height.toFloat()))
}

/**
 * A forma da doca ([path], de tamanho [size]), já medida, e o que se desenha nela, de baixo para cima. O meio é uma figura
 * só; a borda é a malha da lente ([LensMesh]), que antes do Android 10 a placa gráfica não sabe desenhar: aí não há dobra.
 */
private class GlassPane(private val path: android.graphics.Path, size: Size, density: Float) {
    private val lens = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) LensMesh(path, size, density) else null
    private val fill = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        // Centrada na borda: metade fica de fora.
        strokeWidth = RIM_DP * density
        shader = LinearGradient(0f, 0f, 0f, size.height, IntArray(RIM_LIGHT.size) { white(RIM_LIGHT[it]) }, null, Shader.TileMode.CLAMP)
    }
    private val matrix = Matrix()

    /** As cópias do ecrã, lidas no sítio [at] onde a doca está. [low]: quanto o fundo já está muito desfocado. */
    fun drawBackdrop(canvas: Canvas, backdrop: DockBackdrop, at: GlassPlace, alpha: Float, low: Float) {
        val far = backdrop.farShader?.takeIf { low > 0f }
        if (far == null || low < 1f) {
            read(backdrop.soft, backdrop.softShader, at)
            draw(canvas, backdrop.softShader, alpha)
            if (lens != null) {
                read(backdrop.sharp, backdrop.sharpShader, at)
                lens.drawEdge(canvas, backdrop.sharpShader, alpha)
            }
        }
        if (far != null) {
            read(backdrop.farGlass!!, far, at)
            draw(canvas, far, alpha * low)
        }
    }

    /** Põe [shader] a ler [copy], esticada ao ecrã inteiro, no sítio da doca. */
    private fun read(copy: Bitmap, shader: BitmapShader, at: GlassPlace) {
        matrix.setScale(at.screen.width / copy.width, at.screen.height / copy.height)
        matrix.postTranslate(-at.offset.x, -at.offset.y)
        shader.setLocalMatrix(matrix)
    }

    private fun draw(canvas: Canvas, shader: Shader, alpha: Float) {
        fill.shader = shader
        fill.alpha = (alpha * 255).roundToInt()
        canvas.drawPath(path, fill)
    }

    /** Só o branco do vidro. */
    fun drawTint(canvas: Canvas, alpha: Float) {
        fill.shader = null
        fill.color = white(alpha)
        canvas.drawPath(path, fill)
    }

    fun drawRim(canvas: Canvas, strength: Float) {
        if (lens != null) return lens.drawRim(canvas, strength)
        line.alpha = (strength * 255).roundToInt()
        canvas.drawPath(path, line)
    }
}

/**
 * A borda da doca em triângulos, em anéis desde a borda até onde a cópia nítida acaba ([EDGE_DP]). Cada ponto lê a cópia no
 * sítio dele, mais [lensShift] para dentro. A linha de luz é outra malha, estreita, por dentro da borda. Uma malha não tem
 * as bordas suavizadas: os anéis de fora desfazem-se num píxel.
 */
@RequiresApi(Build.VERSION_CODES.Q)
private class LensMesh(path: android.graphics.Path, size: Size, density: Float) {
    private val outline = outlineOf(path, size, density)
    private val around = outline.size / 4
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    private val points: FloatArray
    private val reads: FloatArray

    /** Quanto se vê da cópia em cada ponto: toda até ao fim da dobra, e cada vez menos daí para dentro. */
    private val shown: FloatArray
    private val triangles: ShortArray

    private val rimPoints: FloatArray
    private val rimShown: FloatArray
    private val rimTriangles: ShortArray

    init {
        val depths = floatArrayOf(-0.5f, 0.5f) + RINGS.map { it * density }
        points = ringsAt(depths)
        reads = ringsAt(FloatArray(depths.size) { depths[it] + lensShift(depths[it].coerceAtLeast(0f) / density) * density })
        shown = FloatArray(points.size / 2) {
            val depth = depths[it / around]
            if (depth < 0) 0f else ((EDGE_DP - depth / density) / (EDGE_DP - BEND_DP)).coerceIn(0f, 1f)
        }
        triangles = between(depths.size)

        val line = RIM_DP * density
        val rimDepths = floatArrayOf(-0.5f, 0.5f, line - 0.5f, line + 0.5f)
        rimPoints = ringsAt(rimDepths)
        rimShown = FloatArray(rimPoints.size / 2) {
            val ring = it / around
            if (ring == 0 || ring == rimDepths.size - 1) 0f else rimLight(rimPoints[it * 2 + 1] / size.height)
        }
        rimTriangles = between(rimDepths.size)
    }

    /** A borda, a cada uma destas distâncias dela (px, para dentro). */
    private fun ringsAt(depths: FloatArray) = FloatArray(depths.size * around * 2) { i ->
        val point = (i / 2 % around) * 4
        val axis = i % 2
        outline[point + axis] + outline[point + 2 + axis] * depths[i / 2 / around]
    }

    /** Os triângulos entre cada um de [count] anéis e o seguinte. */
    private fun between(count: Int) = ShortArray((count - 1) * around * 6) { i ->
        val outer = i / 6 / around * around
        val here = i / 6 % around
        val next = (here + 1) % around
        when (i % 6) {
            0, 3 -> outer + here
            1 -> outer + next
            2, 4 -> outer + around + next
            else -> outer + around + here
        }.toShort()
    }

    fun drawEdge(canvas: Canvas, copy: Shader, alpha: Float) {
        paint.shader = copy
        draw(canvas, points, reads, shown, alpha, triangles)
    }

    fun drawRim(canvas: Canvas, strength: Float) {
        paint.shader = null
        paint.color = Color.WHITE
        draw(canvas, rimPoints, null, rimShown, strength, rimTriangles)
    }

    private fun draw(canvas: Canvas, at: FloatArray, reads: FloatArray?, shown: FloatArray, alpha: Float, triangles: ShortArray) {
        val colors = IntArray(shown.size) { white(shown[it] * alpha) }
        canvas.drawVertices(Canvas.VertexMode.TRIANGLES, at.size, at, 0, reads, 0, colors, 0, triangles, 0, triangles.size, paint)
    }
}

private fun white(alpha: Float): Int = ((alpha * 255).roundToInt() shl 24) or 0xFFFFFF

/** A luz da linha à altura [y] da doca (0 em cima, 1 em baixo). */
private fun rimLight(y: Float): Float {
    val at = y.coerceIn(0f, 1f) * (RIM_LIGHT.size - 1)
    val i = at.toInt().coerceAtMost(RIM_LIGHT.size - 2)
    return RIM_LIGHT[i] + (RIM_LIGHT[i + 1] - RIM_LIGHT[i]) * (at - i)
}

/**
 * Os pontos da borda [path] (x, y e para que lado é dentro): um de cada lado das partes direitas e, nas curvas, um a cada
 * [TURN] graus.
 */
private fun outlineOf(path: android.graphics.Path, size: Size, density: Float): FloatArray {
    val measure = PathMeasure(path, true)
    val out = ArrayList<Float>()
    val pos = FloatArray(2)
    val tan = FloatArray(2)
    var kept = 0f
    var wasStraight = false
    val steps = (measure.length / (STEP_DP * density)).toInt()
    for (i in 0 until steps) {
        if (!measure.getPosTan(i * measure.length / steps, pos, tan)) continue
        val angle = Math.toDegrees(atan2(tan[1], tan[0]).toDouble()).toFloat()
        val straight = abs(angle - (angle / 90f).roundToInt() * 90f) < STRAIGHT
        val turned = abs((angle - kept + 540f) % 360f - 180f)
        if (i == 0 || straight != wasStraight || (!straight && turned >= TURN)) {
            // Dos dois lados da borda, dentro é o que aponta ao centro da doca.
            val side = if ((size.width / 2 - pos[0]) * -tan[1] + (size.height / 2 - pos[1]) * tan[0] >= 0) 1f else -1f
            out += listOf(pos[0], pos[1], -tan[1] * side, tan[0] * side)
            kept = angle
        }
        wasStraight = straight
    }
    return out.toFloatArray()
}

/**
 * Quanto mais para dentro lê o vidro a [depth] dp da borda: na borda [REACH_DP], e cada vez menos até onde a dobra acaba.
 * Junto à borda isto passa a leitura para lá do que se segue: a imagem dobra-se sobre si mesma, como no tvOS.
 */
internal fun lensShift(depth: Float): Float {
    val left = 1f - (depth / BEND_DP).coerceIn(0f, 1f)
    return REACH_DP * left * left
}

/** Até onde vai a dobra, e quanto para dentro lê a borda: 17 e 35 px num ecrã Full HD, medidos no tvOS 27. */
internal const val BEND_DP = 8.4f
internal const val REACH_DP = 17.5f

/** Até onde a imagem é nítida: inteira até ao fim da dobra, e a desfazer-se daí até aqui. */
private const val EDGE_DP = 20f

/** Os anéis da malha: a quantos dp da borda. */
private val RINGS = floatArrayOf(1f, 2f, 3f, 4.2f, 5.5f, 6.9f, BEND_DP, EDGE_DP)

/** A linha de luz: a largura, e a força em cima, a meio e em baixo. */
private const val RIM_DP = 1f
private val RIM_LIGHT = floatArrayOf(0.36f, 0.16f, 0.12f)

/** Os pontos da borda: de quanto em quanto se procuram (dp), a cada quantos graus se guardam e o que conta como direito. */
private const val STEP_DP = 0.5f
private const val TURN = 3f
private const val STRAIGHT = 0.3f

/** As cópias: metade de um ecrã Full HD, com o raio que dá a desfocagem leve da Apple (e a do fundo desfocado). */
private const val COPY_W = 960
private const val LIGHT_BLUR = 2
private const val STRONG_BLUR = 12

/** A cópia muito desfocada, por trás das apps: quantas vezes mais pequena, o raio, e o preto por cima dela. */
private const val FAR_SMALLER = 4
private const val FAR_BLUR = 5
private const val FAR_SHADE = 0.34f

/** O papel de parede muda em 1,2 s (ver WallpaperView) e escurece em 600 ms (ver LauncherRoot). */
private const val PHOTO_MS = 1200
private const val SHADE_MS = 600

/** Os arredondamentos, 4×4 (Bayer): de quase 0 a quase 1. */
private val DITHER = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5).map { (it + 0.5f) / 16f }.toFloatArray()
