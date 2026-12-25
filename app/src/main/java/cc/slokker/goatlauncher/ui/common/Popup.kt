package cc.slokker.goatlauncher.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.ui.theme.GoatColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * As janelas por cima do ecrã (os menus, mudar o nome ou o ícone, o código, ligar o ecrã inicial), como as da GoatTV: uma só
 * forma preta que sai daquilo em que se carregou e volta para lá. Cantos redondos, e uma cápsula branca que desliza para onde
 * se está. Nada aparece do nada. As molas e os tempos são os dos filmes que o dono escolheu (mockups/goattv-popups).
 *
 * Para a SHIELD manter os 60 fps, só se volta a desenhar o sítio da forma: os menus não escurecem o ecrã (redesenhá-lo inteiro
 * levava-lhe 13 dos 16 ms de cada frame), nada se desfoca nem se compõe à parte, e a janela é uma camada do tamanho do sítio
 * por onde a forma passa ([popupAt]): uma do ecrã inteiro, ao mudar, fazia-o desenhar-se todo.
 */

/** Uma mola que chega ao sítio em cerca de [seconds]; [damping] abaixo de 1 passa um pouco dele e volta. */
internal fun popupSpring(seconds: Float, damping: Float): SpringSpec<Float> = popupSpring(seconds, damping, 0.001f)

/** Onde vai a mesma mola [t] segundos depois de sair do 0 a caminho do 1 (para o que se anima fora do Compose). */
internal fun popupSpringAt(t: Float, seconds: Float, damping: Float): Float {
    val speed = 2 * PI.toFloat() / seconds
    if (t <= 0f) return 0f
    if (damping >= 1f) return 1f - exp(-speed * t) * (1f + speed * t)
    val swing = speed * sqrt(1f - damping * damping)
    return 1f - exp(-damping * speed * t) * (cos(swing * t) + damping * speed / swing * sin(swing * t))
}

internal fun <T> popupSpring(seconds: Float, damping: Float, threshold: T?): SpringSpec<T> {
    val speed = 2 * PI.toFloat() / seconds
    return spring(dampingRatio = damping, stiffness = speed * speed, visibilityThreshold = threshold)
}

/**
 * O movimento de uma janela. [grown]: 0 com a forma no sítio de onde sai, 1 aberta (passa um pouco disso e volta). O que está
 * lá dentro aparece a seguir, uma coisa atrás da outra ([shown]), e é o primeiro a sair.
 */
@Stable
class PopupMotion {
    private val grow = Animatable(0f, 0.001f)
    private val since = Animatable(0f)
    private val leaving = Animatable(0f)

    /** Está aberta, ou a abrir (a fechar já não): só então pode ter o foco. */
    var isOpen by mutableStateOf(false)
        private set

    val grown: Float get() = grow.value

    /** A forma: a abrir vê-se logo; a fechar desfaz-se no fim, já do tamanho do que está por baixo. */
    val seen: Float get() = if (isOpen) 1f else ((grown - PICTURE_LAST) / (FADES_FROM - PICTURE_LAST)).coerceIn(0f, 1f)

    /**
     * A imagem por cima da forma (a app de onde o menu saiu). Só sai depois dela, já por cima da verdadeira, que é igual: ao mesmo
     * tempo, o preto via-se através da imagem, e ela escurecia um instante.
     */
    val pictureSeen: Float get() = if (isOpen) 1f else (grown / PICTURE_LAST).coerceIn(0f, 1f)

    /** Quanto se vê do que é o [i]º a aparecer (lê-se só ao desenhar). */
    fun shown(i: Int): Float {
        val t = ((since.value - FIRST_MS - i * NEXT_MS) / FADE_MS).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t) * (1f - leaving.value)
    }

    suspend fun open(): Unit = coroutineScope {
        isOpen = true
        // O primeiro frame é o de construir a janela (na SHIELD uns 30 ms): a mola só parte depois dele, para não saltar.
        repeat(2) { withFrameNanos { } }
        leaving.snapTo(0f)
        since.snapTo(0f)
        launch { since.animateTo(ALL_MS, tween(ALL_MS.toInt(), easing = LinearEasing)) }
        grow.animateTo(1f, Open)
    }

    suspend fun close(): Unit = coroutineScope {
        isOpen = false
        launch { leaving.animateTo(1f, tween(LEAVE_MS)) }
        grow.animateTo(0f, Close)
    }

    /** Desaparece já: a janela seguinte começa com a mesma forma, no mesmo sítio. */
    suspend fun vanish() {
        isOpen = false
        leaving.snapTo(1f)
        grow.snapTo(0f)
    }

    private companion object {
        const val FADES_FROM = 0.08f
        const val PICTURE_LAST = 0.03f
        val Open = popupSpring(0.48f, 0.78f)
        val Close = popupSpring(0.38f, 0.94f)
        const val FIRST_MS = 90f
        const val NEXT_MS = 24f
        const val FADE_MS = 190f
        const val ALL_MS = 900f
        const val LEAVE_MS = 120
    }
}

/** A cor de uma janela, a linha fina à volta dela, os cantos, e a folga entre a borda e a cápsula do foco. */
internal val PopupBlack = Color.Black
internal val PopupRadius = 26.dp
internal val PopupPadding = 7.dp
internal val PopupEdge = Color.White.copy(alpha = 0.13f)

/** Põe a janela em [origin] do ecrã (lido ao colocá-la, já medida), numa camada do tamanho dela. */
internal fun Modifier.popupAt(origin: () -> IntOffset): Modifier = layout { measurable, constraints ->
    val popup = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(constraints.maxWidth, constraints.maxHeight) { origin().let { popup.placeWithLayer(it.x, it.y) } }
}

/** O sítio do ecrã por onde passa uma forma que vai de um destes [rects] a outro, com folga para a mola passar do sítio. */
internal fun popupArea(screen: Size, vararg rects: Rect): IntRect {
    val left = rects.minOf { it.left }
    val top = rects.minOf { it.top }
    val right = rects.maxOf { it.right }
    val bottom = rects.maxOf { it.bottom }
    val over = 0.06f * maxOf(right - left, bottom - top)
    return IntRect(
        (left - over).toInt().coerceAtLeast(0), (top - over).toInt().coerceAtLeast(0),
        ceil(right + over).toInt().coerceAtMost(screen.width.toInt()), ceil(bottom + over).toInt().coerceAtMost(screen.height.toInt()),
    )
}

/**
 * Desenha a forma preta a meio do caminho entre [from] e [to] (os dois nas coordenadas deste elemento, lidos só ao desenhar).
 * O conteúdo só se vê dentro dela.
 */
internal fun Modifier.popupShape(motion: PopupMotion, from: () -> Rect, to: () -> Rect, fromRadius: Dp): Modifier =
    drawWithContent {
        val p = motion.grown
        if (p <= 0.002f) return@drawWithContent
        val open = p.coerceAtMost(1f)
        val r = lerpRect(from(), to(), p)
        val radius = lerp(fromRadius.toPx(), PopupRadius.toPx(), open).coerceAtMost(minOf(r.width, r.height) / 2)
        drawPopup(r, radius, edge = open, seen = motion.seen)
        clipRect(r.left, r.top, r.right, r.bottom) { this@drawWithContent.drawContent() }
    }

/** Uma forma preta destas, com a linha fina à volta (que aparece com [edge]). */
internal fun DrawScope.drawPopup(r: Rect, radius: Float, edge: Float = 1f, seen: Float = 1f) {
    drawRoundRect(PopupBlack, r.topLeft, r.size, CornerRadius(radius), alpha = seen)
    val line = 1.dp.toPx()
    drawRoundRect(
        PopupEdge, r.topLeft + Offset(line / 2, line / 2), Size(r.width - line, r.height - line), CornerRadius(radius - line / 2),
        alpha = edge * seen, style = Stroke(line),
    )
}

internal fun lerpRect(a: Rect, b: Rect, p: Float) =
    Rect(lerp(a.left, b.left, p), lerp(a.top, b.top, p), lerp(a.right, b.right, p), lerp(a.bottom, b.bottom, p))

/** O [i]º elemento de uma janela: aparece a subir uns píxeis, na sua vez. */
internal fun Modifier.popupItem(motion: PopupMotion, i: Int): Modifier = graphicsLayer {
    val seen = motion.shown(i)
    alpha = seen
    translationY = (1f - seen) * 5.dp.toPx()
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/**
 * Uma janela ao centro do ecrã. A forma sai de [from] (em coordenadas da janela do sistema, que enche o ecrã): o banner da app,
 * ou o menu de onde se abriu; sem sítio, de uma ilha pequena no cimo do ecrã. Quando o conteúdo muda de tamanho, a forma vai
 * atrás dele com uma mola. [shake]: a janela inteira a abanar, de -1 a 1 (o código errado; lê-se só ao desenhar).
 */
@Composable
internal fun PopupWindow(
    from: Rect?,
    motion: PopupMotion,
    modifier: Modifier = Modifier,
    shake: () -> Float = { 0f },
    content: @Composable BoxScope.() -> Unit,
) {
    // Tudo em px do ecrã: onde a janela fica ([wanted]), a forma a ir para lá, de onde sai, e a camada onde se desenha.
    var wanted by remember { mutableStateOf(Rect.Zero) }
    val shape = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
    LaunchedEffect(wanted) {
        if (shape.value == Rect.Zero || motion.grown < 0.01f) shape.snapTo(wanted) else shape.animateTo(wanted, popupSpring<Rect>(0.42f, 0.8f, null))
    }
    val out = remember { arrayOf(Rect.Zero) }
    var area by remember { mutableStateOf(IntRect.Zero) }
    fun Rect.inside() = translate(-area.left.toFloat(), -area.top.toFloat())
    Layout(
        content = { Box(modifier.popupItem(motion, 0).padding(22.dp), content = content) },
        modifier = Modifier
            .popupAt { area.topLeft }
            .graphicsLayer { translationX = shake() * 11.dp.toPx() }
            .popupShape(
                motion, from = { out[0].inside() }, to = { (if (shape.value == Rect.Zero) wanted else shape.value).inside() },
                fromRadius = if (from == null) 17.dp else PopupRadius,
            ),
    ) { bodies, constraints ->
        val screen = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val body = bodies.first().measure(Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight - 2 * 22.dp.roundToPx()))
        val to = Rect(Offset(((constraints.maxWidth - body.width) / 2).toFloat(), ((constraints.maxHeight - body.height) / 2).toFloat()), Size(body.width.toFloat(), body.height.toFloat()))
        out[0] = from ?: island(screen)
        // A mudar de tamanho, também o sítio de onde a forma ainda vem.
        val now = Snapshot.withoutReadObservation { shape.value }
        val around = popupArea(screen, out[0], to, if (now == Rect.Zero) to else now)
        // Já aqui, e não ao colocar: a camada (popupAt) lê-o logo a seguir, no mesmo frame.
        area = around
        wanted = to
        layout(around.width, around.height) { body.place(to.left.toInt() - around.left, to.top.toInt() - around.top) }
    }
}

/** Um botão de uma janela: uma cápsula, branca com foco. */
@Composable
internal fun PopupButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = focusColors(container = GoatColors.ControlFill),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
    ) {
        Text(text, Modifier.padding(horizontal = 24.dp, vertical = 11.dp), style = MaterialTheme.typography.titleSmall)
    }
}

/** A ilha de onde sai uma janela que não vem de nada do ecrã. */
private fun island(screen: Size): Rect {
    val h = screen.height * 0.063f
    val w = h * 4.6f
    return Rect(Offset((screen.width - w) / 2, screen.height * 0.028f), Size(w, h))
}

/** O movimento de uma janela à parte (Dialog): abre logo que se constrói, e [leave] só faz o que se pediu depois de ela fechar. */
@Stable
internal class PopupLeave(val motion: PopupMotion, private val scope: CoroutineScope) {
    fun leave(then: () -> Unit) {
        if (!motion.isOpen) return
        scope.launch {
            motion.close()
            then()
        }
    }
}

@Composable
internal fun rememberPopupLeave(): PopupLeave {
    val scope = rememberCoroutineScope()
    val popup = remember { PopupLeave(PopupMotion(), scope) }
    LaunchedEffect(popup) { popup.motion.open() }
    return popup
}
