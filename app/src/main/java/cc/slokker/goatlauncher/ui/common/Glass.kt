package cc.slokker.goatlauncher.ui.common

import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.layout.LayoutCoordinates
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.composed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.theme.GoatColors
import cc.slokker.goatlauncher.ui.home.LocalAccent
import cc.slokker.goatlauncher.ui.theme.GoatShapes
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import kotlin.math.roundToInt

/**
 * Vidro limpo (o "Clear" da GoatTV), sem desfocagem: um véu translúcido que se ajusta ao brilho do que está por trás
 * (ver [GlassScene]), um reflexo de luz no topo, um contorno fino e, nos painéis grandes, uma sombra suave por fora. O
 * vidro fica numa camada própria, que só se volta a desenhar quando o fundo, a posição ou o tamanho mudam: não copia o
 * ecrã nem desfoca nada, por isso é leve mesmo nas boxes mais fracas.
 */
fun Modifier.glass(shape: Shape = GoatShapes.Panel, tint: Color = GoatColors.GlassTint): Modifier = composed {
    clearGlass(LocalGlassScene.current, shape, tint, light = false)
}

/**
 * O vidro claro das Definições: o branco translúcido de sempre (14%), um pouco mais claro sobre fundos escuros e, sobre
 * fundos claros, com um véu escuro por baixo para o texto branco se ler; com a sombra e o contorno do [glass].
 */
fun Modifier.lightGlass(shape: Shape): Modifier = composed {
    clearGlass(LocalGlassScene.current, shape, GoatColors.GlassTint, light = true)
}

/**
 * O que está por trás do vidro: o brilho do fundo do ecrã inteiro numa grelha [LUMA_COLS]×[LUMA_ROWS] (do papel de
 * parede ou da imagem do destaque; ver GlassLumaSource no ecrã inicial). Sem ela, o véu fica no valor de base.
 */
@Stable
class GlassScene {
    var luma by mutableStateOf<FloatArray?>(null)

    /** O escurecimento por cima do fundo (0–1): nas Apps e nas Definições o fundo leva um véu preto de 60%. */
    var dim by mutableStateOf(0f)
}

val LocalGlassScene = staticCompositionLocalOf<GlassScene?> { null }

const val LUMA_COLS = 16
const val LUMA_ROWS = 9

/** O véu conforme o brilho por trás (o da GoatTV): nunca passa de [base]; numa cena escura fica até 0.15 mais leve. */
fun adaptiveVeil(base: Float, luma: Float): Float {
    if (base >= 0.95f) return base
    return (base + (luma - VEIL_PIVOT) * VEIL_GAIN).coerceIn(base - 0.15f, base)
}

private const val VEIL_PIVOT = 0.35f
private const val VEIL_GAIN = 0.5f
private val SHADOW_BLUR = 14.dp
private const val SHADOW_ALPHA = 0.45f
private val SHADOW_MIN = 120.dp

private fun Modifier.clearGlass(scene: GlassScene?, shape: Shape, tint: Color, light: Boolean): Modifier = composed {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val view = LocalView.current
    this
        .onGloballyPositioned { origin = it.positionInWindow() }
        .drawWithCache {
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = Path().apply { addOutline(outline) }
            val highlight = Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.2f),
                0.25f to Color.White.copy(alpha = 0.05f),
                1f to Color.Transparent,
            )
            val rim = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.12f)),
            )
            val stroke = Stroke(width = 1.dp.toPx())
            val shadowPad = SHADOW_BLUR.toPx() * 2
            val shadow = if (minOf(size.width, size.height) < SHADOW_MIN.toPx()) null else
                panelShadow(shape, path, size, shadowPad, SHADOW_BLUR.toPx(), drop = 3.dp.toPx())
            val layer = obtainGraphicsLayer().apply { compositingStrategy = CompositingStrategy.Offscreen }
            var recorded: List<Any?>? = null
            onDrawBehind {
                if (shadow != null) drawPanelShadow(shadow, path, shadowPad)
                val luma = scene?.luma
                val dim = scene?.dim ?: 0f
                val key = listOf(luma, origin, size, tint, dim)
                if (key != recorded) {
                    recorded = key
                    val behind = lumaBehind(luma, origin, size, view.width.toFloat(), view.height.toFloat()) * (1f - dim)
                    val veil = tint.copy(alpha = adaptiveVeil(tint.alpha, behind))
                    layer.record(IntSize(size.width.roundToInt(), size.height.roundToInt())) {
                        clipPath(path) {
                            if (light) {
                                // O vidro claro de sempre (branco a 14%): um pouco mais claro sobre fundos escuros; sobre fundos
                                // claros, um véu escuro por baixo para o texto branco se ler.
                                drawRect(Color.Black.copy(alpha = ((behind - VEIL_PIVOT) * 0.5f).coerceIn(0f, 0.2f)))
                                drawRect(Color.White.copy(alpha = 0.14f + ((VEIL_PIVOT - behind) * 0.1f).coerceIn(0f, 0.04f)))
                            } else {
                                drawRect(veil)
                                drawRect(highlight)
                            }
                        }
                        drawOutline(outline, rim, style = stroke)
                    }
                }
                drawLayer(layer)
            }
        }
        .graphicsLayer()
}

/** O brilho médio da parte do fundo (do ecrã inteiro, [w]×[h]) que está por trás do painel; sem grelha, um valor do meio. */
private fun lumaBehind(luma: FloatArray?, origin: Offset, size: Size, w: Float, h: Float): Float {
    if (luma == null || luma.size != LUMA_COLS * LUMA_ROWS || w <= 0f || h <= 0f) return VEIL_PIVOT
    fun col(x: Float) = (x / w * LUMA_COLS).toInt().coerceIn(0, LUMA_COLS - 1)
    fun row(y: Float) = (y / h * LUMA_ROWS).toInt().coerceIn(0, LUMA_ROWS - 1)
    val c0 = col(origin.x)
    val c1 = col(origin.x + size.width - 1)
    val r0 = row(origin.y)
    val r1 = row(origin.y + size.height - 1)
    var sum = 0f
    for (r in r0..r1) for (c in c0..c1) sum += luma[r * LUMA_COLS + c]
    return sum / ((r1 - r0 + 1) * (c1 - c0 + 1))
}

/**
 * A sombra do painel, já desfocada, com [pad] de margem, feita a metade da resolução (é uma mancha desfocada: não se
 * nota) e guardada: abrir outra vez a mesma janela (o menu da app, sempre do mesmo tamanho) não a refaz. Na SHIELD, a
 * 4K, desfocar no CPU a sombra inteira a cada abertura era um frame perdido. O sítio do painel não se apaga aqui:
 * corta-se ao desenhar (ver [drawPanelShadow]).
 */
private fun panelShadow(shape: Shape, panel: Path, size: Size, pad: Float, blur: Float, drop: Float): ImageBitmap {
    val key = ShadowKey(shape, size.width.roundToInt(), size.height.roundToInt(), pad, blur, drop)
    synchronized(shadowCache) { shadowCache[key]?.let { return it } }
    val k = SHADOW_SCALE
    val bitmap = Bitmap.createBitmap(
        ((size.width + 2 * pad) * k).roundToInt().coerceAtLeast(1),
        ((size.height + 2 * pad) * k).roundToInt().coerceAtLeast(1),
        Bitmap.Config.ARGB_8888,
    )
    val canvas = android.graphics.Canvas(bitmap)
    canvas.scale(k, k)
    canvas.translate(pad, pad + drop)
    canvas.drawPath(panel.asAndroidPath(), android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb((SHADOW_ALPHA * 255).toInt(), 0, 0, 0)
        maskFilter = BlurMaskFilter(blur * k, BlurMaskFilter.Blur.NORMAL)
    })
    val image = bitmap.asImageBitmap()
    synchronized(shadowCache) { shadowCache[key] = image }
    return image
}

/** Desenha a [shadow] do painel ([path]) à volta dele, sem tocar no sítio do painel (o vidro é translúcido). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPanelShadow(shadow: ImageBitmap, path: Path, pad: Float) {
    clipPath(path, androidx.compose.ui.graphics.ClipOp.Difference) {
        drawImage(
            shadow,
            dstOffset = IntOffset(-pad.roundToInt(), -pad.roundToInt()),
            dstSize = IntSize((size.width + 2 * pad).roundToInt(), (size.height + 2 * pad).roundToInt()),
            filterQuality = FilterQuality.Low,
        )
    }
}

private data class ShadowKey(val shape: Shape, val w: Int, val h: Int, val pad: Float, val blur: Float, val drop: Float)

private const val SHADOW_SCALE = 0.5f

/** As últimas sombras feitas (poucas janelas e painéis, de poucos tamanhos). */
private val shadowCache = object : LinkedHashMap<ShadowKey, ImageBitmap>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<ShadowKey, ImageBitmap>?) = size > 12
}

/** Mede [pixels] (w×h) numa grelha [LUMA_COLS]×[LUMA_ROWS] de brilhos (0–1). */
fun measureLuma(pixels: IntArray, w: Int, h: Int): FloatArray {
    val out = FloatArray(LUMA_COLS * LUMA_ROWS)
    for (gr in 0 until LUMA_ROWS) for (gc in 0 until LUMA_COLS) {
        var sum = 0f
        var n = 0
        for (y in gr * h / LUMA_ROWS until maxOf((gr + 1) * h / LUMA_ROWS, gr * h / LUMA_ROWS + 1)) {
            for (x in gc * w / LUMA_COLS until maxOf((gc + 1) * w / LUMA_COLS, gc * w / LUMA_COLS + 1)) {
                val p = pixels[y.coerceIn(0, h - 1) * w + x.coerceIn(0, w - 1)]
                sum += (0.2126f * ((p shr 16) and 0xFF) + 0.7152f * ((p shr 8) and 0xFF) + 0.0722f * (p and 0xFF)) / 255f
                n++
            }
        }
        out[gr * LUMA_COLS + gc] = sum / n
    }
    return out
}

/**
 * O vidro de todas as janelas por cima do ecrã (menu da app, mudar o nome, mudar o ícone, o código, configurar o
 * Home): o mesmo vidro limpo, véu, cantos e fundo escurecido ([PopupBackdrop]) em todas.
 */
fun Modifier.popupGlass(): Modifier = glass(PopupShape, tint = PopupTint)

/** O painel de uma janela por cima do ecrã, com [width] de largura (ver [popupGlass]). */
fun Modifier.dialogPanel(width: Dp): Modifier = width(width).popupGlass()

val PopupShape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp)

/** Um véu forte: por trás pode haver texto grande (o título do destaque), que de outro modo se lia através da janela. */
private val PopupTint = Color(0xFF0A0D16).copy(alpha = 0.8f)

/** Quanto se escurece o ecrã por trás de uma janela. */
private const val POPUP_SCRIM = 0.4f

/**
 * O fundo de uma janela: o ecrã inteiro escurecido por igual em todas; o vidro lá dentro sabe que o fundo ficou mais
 * escuro (o véu adapta-se ao que vê). [alpha] (lido só ao desenhar) faz aparecer o escurecimento sem uma camada do
 * tamanho do ecrã: quem a usa dá a mesma ao seu painel (ver [fadeAlpha]). Com o fade de uma camada inteira por cima, a
 * SHIELD a 4K compunha o ecrã todo duas vezes em cada frame do abrir e fechar do menu.
 */
@Composable
fun PopupBackdrop(
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopStart,
    alpha: () -> Float = { 1f },
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val parent = LocalGlassScene.current
    val scene = remember { GlassScene() }
    androidx.compose.runtime.SideEffect {
        scene.luma = parent?.luma
        scene.dim = 1f - (1f - (parent?.dim ?: 0f)) * (1f - POPUP_SCRIM)
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalGlassScene provides scene) {
        Box(
            Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = POPUP_SCRIM * alpha()) }.then(modifier),
            contentAlignment = contentAlignment,
            content = content,
        )
    }
}

/** Botão só com texto: fundo claro translúcido; com foco fica branco com texto escuro. */
@Composable
fun GlassButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(GoatShapes.Control),
        colors = focusColors(container = GoatColors.ControlFill),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
    ) {
        Text(text, Modifier.padding(horizontal = 28.dp, vertical = 12.dp), style = MaterialTheme.typography.titleSmall)
    }
}

/**
 * Um só destaque para as linhas de uma lista, que desliza até à que tem o foco (como nas Definições da GoatTV e na
 * Apple TV), em vez de cada linha acender e apagar o seu. As [GlassRow] dentro de [slidingFocusHost] dizem onde estão
 * quando têm o foco; o anfitrião desenha o destaque e anima-o até lá.
 */
@Stable
class SlidingFocus {
    /** A linha com foco, em coordenadas da janela; null sem nenhuma (o foco está noutro sítio). */
    internal var target by mutableStateOf<Rect?>(null)
    internal var owner: Any? = null
}

val LocalSlidingFocus = staticCompositionLocalOf<SlidingFocus?> { null }

/** Desenha o destaque de [focus] por baixo e o contorno por cima do conteúdo, a deslizar para a linha com foco. */
fun Modifier.slidingFocusHost(focus: SlidingFocus): Modifier = composed {
    var origin by remember { mutableStateOf(Offset.Zero) }
    val x = remember { Animatable(0f) }
    val y = remember { Animatable(0f) }
    val w = remember { Animatable(0f) }
    val h = remember { Animatable(0f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(focus) {
        snapshotFlow { focus.target }.collect { r ->
            if (r == null) {
                alpha.animateTo(0f, tween(120))
                return@collect
            }
            // Primeira vez (ou depois de sair da lista): aparece já no sítio, sem vir de longe.
            if (alpha.value == 0f) {
                x.snapTo(r.left); y.snapTo(r.top); w.snapTo(r.width); h.snapTo(r.height)
                alpha.animateTo(1f, tween(120))
            } else {
                launch { x.animateTo(r.left, HighlightSpring) }
                launch { y.animateTo(r.top, HighlightSpring) }
                launch { w.animateTo(r.width, HighlightSpring) }
                launch { h.animateTo(r.height, HighlightSpring) }
                launch { alpha.animateTo(1f, tween(120)) }
            }
        }
    }
    onGloballyPositioned { origin = it.positionInWindow() }
        .drawWithContent {
            val a = alpha.value
            if (a <= 0f || h.value <= 0f) return@drawWithContent drawContent()
            val outline = GoatShapes.Control.createOutline(Size(w.value, h.value), layoutDirection, this)
            translate(left = x.value - origin.x, top = y.value - origin.y) {
                drawOutline(outline, Color.White.copy(alpha = 0.14f * a))
            }
            drawContent()
            translate(left = x.value - origin.x, top = y.value - origin.y) {
                drawOutline(outline, Color.White.copy(alpha = a), style = Stroke(2.dp.toPx()))
            }
        }
}

/** O destaque que desliza: rápido o bastante para acompanhar o comando carregado, sem ressaltar (o da GoatTV). */
private val HighlightSpring = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)

/**
 * Linha de lista (definições, menus). Com foco, como nas Definições da GoatTV: mais clara, com um contorno branco;
 * dentro de [slidingFocusHost] é o destaque do anfitrião que desliza até ela.
 */
@Composable
fun GlassRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable RowScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    subtitle: String? = null,
    title: String,
) {
    val sliding = LocalSlidingFocus.current
    var focused by remember { mutableStateOf(false) }
    val token = remember { Any() }
    // Onde a linha está agora: ao ganhar o foco diz-se logo (sem esperar que ela mexa).
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (sliding == null) Modifier else Modifier
                    .onFocusChanged {
                        focused = it.isFocused
                        val c = coords
                        if (it.isFocused && c != null && c.isAttached) {
                            sliding.owner = token
                            sliding.target = c.boundsInWindow()
                        } else if (!it.isFocused && sliding.owner === token) {
                            sliding.owner = null
                            sliding.target = null
                        }
                    }
                    .onGloballyPositioned { c ->
                        coords = c
                        if (focused) {
                            sliding.owner = token
                            sliding.target = c.boundsInWindow()
                        }
                    },
            ),
        shape = ClickableSurfaceDefaults.shape(GoatShapes.Control),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = GoatColors.Text,
            focusedContainerColor = if (sliding != null) Color.Transparent else GoatColors.ControlFill,
            focusedContentColor = GoatColors.Text,
            pressedContainerColor = Color.White.copy(alpha = 0.22f),
            pressedContentColor = GoatColors.Text,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = if (sliding != null) Border.None else Border(BorderStroke(2.dp, Color.White), inset = 0.dp, shape = GoatShapes.Control),
        ),
        // Sem aumentar (como na GoatTV): o contorno não sai da lista, que desvanece nas pontas.
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalContentColor.current.copy(alpha = 0.82f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(10.dp))
                trailing()
            }
        }
    }
}

/** Interruptor pequeno para as linhas de definições (só desenho: a linha é que recebe o clique). */
@Composable
fun Toggle(checked: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(width = 40.dp, height = 22.dp)
            .clip(CircleShape)
            // Desligado: a cor do texto da linha, translúcida (escura na linha com foco, que é branca).
            .background(if (checked) LocalAccent.current.brush else SolidColor(LocalContentColor.current.copy(alpha = 0.25f))),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.padding(3.dp).size(16.dp).clip(CircleShape).background(if (checked) LocalAccent.current.on else Color.White))
    }
}

/** O foco de toda a interface (como o menu em cápsula): branco com texto escuro, sem contorno nem brilho. */
@Composable
fun focusColors(container: Color) = ClickableSurfaceDefaults.colors(
    containerColor = container,
    contentColor = GoatColors.Text,
    focusedContainerColor = Color.White,
    focusedContentColor = Color.Black,
    pressedContainerColor = Color.White.copy(alpha = 0.8f),
    pressedContentColor = Color.Black,
)

/** Título de secção pequeno, em maiúsculas (as da língua: em turco, "stili" fica "STİLİ"). */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(LocalStrings.current.locale),
        modifier = modifier.fillMaxWidth().padding(start = 12.dp, top = 14.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelSmall,
        color = GoatColors.TextFaint,
    )
}

/** A transparência [alpha] (lida só ao desenhar) num painel, na camada dele: para o fade das janelas (ver [PopupBackdrop]). */
// ModulateAlpha: a transparência vai a cada desenho, sem pôr o painel numa camada à parte (que cortaria a sombra, por fora
// dele). Nos 120 ms do fade nota-se o vidro por cima da sombra; parado (alpha 1) não muda nada.
fun Modifier.fadeAlpha(alpha: () -> Float): Modifier = graphicsLayer {
    this.alpha = alpha()
    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
}
