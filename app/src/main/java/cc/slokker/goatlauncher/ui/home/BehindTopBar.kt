package cc.slokker.goatlauncher.ui.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/*
 * As filas de apps que sobem (a página da Apple TV, a grelha do separador Apps) passam por trás da barra de cima e
 * apagam-se aí, em vez de ficarem cortadas a direito onde ela acaba. O que rola começa [BehindBar] mais acima ([extend],
 * com o mesmo espaço vazio no princípio), apaga-se nessa faixa ([fadeBehindBar]) e a barra desenha-se por cima; em baixo
 * vai até à borda do ecrã. Parado, há sempre uma fila inteira logo por baixo da barra: a que está por cima da que tem o
 * foco ou, com a última já à vista, a que lá estava ([HomePage], [RowUnderBar]).
 */

/**
 * Quanto se passa para trás da barra. É pouco mais do que o espaço entre filas ([HomeMetrics.RowGap]): o que está por
 * cima da fila encostada à barra (o título da secção, os nomes das apps da fila anterior) já não se vê, senão ficavam
 * letras meio apagadas por trás da data e das horas. E é menos do que a altura da barra: uma caixa de foco que
 * começasse tão acima como os botões dela não estava "abaixo" deles, e o ↓ não encontrava nada.
 */
internal val BehindBar = 22.dp

/** A que distância da barra fica, por baixo dela, a fila de cima. */
internal val UnderBar = 2.dp

/** A última fila pode entrar este tanto na margem de baixo do ecrã: evita descer mais uma fila só por isso. */
private val IntoMargin = 8.dp

/**
 * O espaço vazio no fim do que rola, para a última paragem ser como as outras (uma fila logo por baixo da barra), e não
 * a que calhasse por o conteúdo acabar: uma fila com os nomes das apps, o espaço entre filas e a margem do ecrã.
 */
internal val AfterLastRow = 160.dp

/** Estende o conteúdo [up] para cima e [down] para baixo do sítio dele, sem mudar o espaço que ocupa. */
internal fun Modifier.extend(up: Dp, down: Dp): Modifier = layout { measurable, constraints ->
    val above = up.roundToPx()
    val extra = above + down.roundToPx()
    val maxH = if (constraints.hasBoundedHeight) constraints.maxHeight + extra else constraints.maxHeight
    val placeable = measurable.measure(constraints.copy(minHeight = minOf(constraints.minHeight + extra, maxH), maxHeight = maxH))
    layout(placeable.width, (placeable.height - extra).coerceAtLeast(0)) { placeable.place(0, -above) }
}

/**
 * Apaga o que passa por trás da barra: nada à altura de onde ela acaba, tudo [BehindBar] acima. [scrolled]: se já
 * desceu (lido só ao desenhar); no princípio não há lá nada. Só essa faixa passa por uma camada à parte: uma do ecrã
 * inteiro custava, na SHIELD a 4K, uns 10 ms de GPU por frame.
 */
internal fun Modifier.fadeBehindBar(scrolled: () -> Boolean): Modifier = drawWithCache {
    val h = BehindBar.roundToPx().toFloat()
    // Para os lados não corta nada: os banners aumentados passam das margens.
    val side = FadeSides.toPx()
    val strip = Rect(-side, 0f, size.width + side, h)
    val erase = Brush.verticalGradient(
        0f to Color.Black,
        0.25f to Color.Black.copy(alpha = 0.86f),
        0.5f to Color.Black.copy(alpha = 0.5f),
        0.75f to Color.Black.copy(alpha = 0.14f),
        1f to Color.Transparent,
        startY = 0f,
        endY = h,
    )
    val paint = Paint()
    onDrawWithContent {
        if (!scrolled()) {
            drawContent()
            return@onDrawWithContent
        }
        clipRect(strip.left, strip.bottom, strip.right, size.height) { this@onDrawWithContent.drawContent() }
        drawIntoCanvas { it.saveLayer(strip, paint) }
        clipRect(strip.left, strip.top, strip.right, strip.bottom) { this@onDrawWithContent.drawContent() }
        drawRect(erase, strip.topLeft, strip.size, blendMode = BlendMode.DstOut)
        drawIntoCanvas { it.restore() }
    }
}

private val FadeSides = 48.dp

/**
 * A página da disposição Apple TV: [scroll] desce da doca para as outras apps, e aqui diz-se até onde, conforme onde
 * está o foco (ver [PageSizes.scrollFor]). No tema Apple TV ([full]) não há barra: a página vai até ao cimo do ecrã, e a
 * doca (e depois as filas) pára a [FullTv.Top] dele.
 */
@OptIn(ExperimentalFoundationApi::class)
@Stable
internal class HomePage(val scroll: ScrollState, private val full: Boolean = false) : BringIntoViewSpec {
    /** As medidas de agora. Não são estado: só se leem quando o foco anda, e ao desenhar. */
    private var sizes = PageSizes()

    /** O primeiro ecrã passou a ter [screen] de altura. */
    fun fit(screen: Dp, density: Density) = with(density) {
        sizes = sizes.copy(
            screen = screen.toPx(),
            // Sem barra, o que pára em cima é a doca inteira, e não os favoritos dela.
            dockPadding = if (full) 0f else HomeMetrics.DockPadding.toPx(),
            beforeRows = (if (full) FullTv.BelowDock else HomeMetrics.BelowDock).toPx(),
            rowGap = (if (full) FullTv.RowGap else HomeMetrics.RowGap).toPx(),
            intoMargin = IntoMargin.toPx(),
            underBar = (if (full) FullTv.Top else UnderBar).toPx(),
            behindBar = if (full) 0f else BehindBar.toPx(),
        )
    }

    /** Quanto já se desceu até à primeira paragem, a doca no cimo do ecrã: de 0 a 1 (lê-se só ao desenhar). */
    fun lowered(): Float {
        val stop = sizes.firstStop
        return if (stop > 0f) (scroll.value / stop).coerceIn(0f, 1f) else 0f
    }

    fun dockHeight(px: Int) {
        sizes = sizes.copy(dock = px.toFloat())
    }

    /** Quantas filas têm as outras apps. */
    fun rows(count: Int) {
        sizes = sizes.copy(rows = count)
    }

    /** A altura de uma delas (são todas iguais). */
    fun rowHeight(px: Int) {
        sizes = sizes.copy(row = px.toFloat())
    }

    // [offset] conta a partir do princípio da área que rola, [BehindBar] acima da página.
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
        sizes.scrollFor(offset + scroll.value - sizes.behindBar) - scroll.value
}

/** As medidas da página da Apple TV, em px. */
internal data class PageSizes(
    /** O primeiro ecrã: os cartões e, encostada a baixo, a doca. */
    val screen: Float = 0f,
    /** A doca inteira, e a folga por cima e por baixo dos favoritos dela. */
    val dock: Float = 0f,
    val dockPadding: Float = 0f,
    /** As outras apps: o espaço antes da primeira fila, quantas são, a altura de uma e o espaço entre elas. */
    val beforeRows: Float = 0f,
    val rows: Int = 0,
    val row: Float = 0f,
    val rowGap: Float = 0f,
    val intoMargin: Float = 0f,
    val underBar: Float = 0f,
    val behindBar: Float = 0f,
) {
    /** Quanto a página desce até a doca ficar em cima. */
    val firstStop: Float get() = screen - dock + dockPadding - underBar

    /**
     * Quanto a página desce com o foco num elemento que começa em [y] (a contar do princípio dela): nada nos cartões e
     * na doca; numa das outras apps, até à paragem dela (ver [lastStop]): a fila de cima (para a primeira, a doca) logo
     * por baixo da barra. A conta é feita com a fila, e não com o [y], para a meio do deslize dar sempre o mesmo sítio.
     */
    fun scrollFor(y: Float): Float {
        val favorites = screen - dock + dockPadding
        val firstRow = screen + beforeRows
        if (y < (favorites + firstRow) / 2) return 0f
        val step = row + rowGap
        val index = if (step > 0f) ((y - firstRow) / step).roundToInt().coerceAtLeast(0) else 0
        val stops = List(index + 1) { i -> (if (i == 0) favorites else firstRow + (i - 1) * step) - underBar }
        return lastStop(stops, end = firstRow + rows * step - rowGap - screen - intoMargin).coerceAtLeast(0f)
    }
}

/**
 * Onde pára o que rola: na última das [stops] (as paragens até à fila com o foco, de cima para baixo), ou antes, na
 * primeira em que a última fila já se vê inteira ([end]). Daí para baixo só anda o foco.
 */
internal fun lastStop(stops: List<Float>, end: Float): Float = stops.firstOrNull { it >= end } ?: stops.last()

/** A linha dos favoritos no separador Apps: ocupa a largura toda, mas é uma fila de apps, e não um título. */
internal const val FAVORITES_ROW = "favorites"

/** O mesmo na grelha do separador Apps, com o que se vê de [grid] (as outras filas não existem). */
@OptIn(ExperimentalFoundationApi::class)
internal class RowUnderBar(private val grid: LazyGridState, density: Density) : BringIntoViewSpec {
    private val line = with(density) { (BehindBar + UnderBar).toPx() }
    private val rowGap = with(density) { HomeMetrics.RowGap.toPx() }
    private val margin = with(density) { (SafeV - IntoMargin).toPx() }

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val info = grid.layoutInfo
        val seen = info.visibleItemsInfo
        // A posição de cada elemento conta a partir do fim da margem de cima da grelha.
        fun top(item: LazyGridItemInfo) = (item.offset.y - info.viewportStartOffset).toFloat()
        val stops = buildList {
            seen.firstOrNull()?.let { if (it.index == 0) add(it.offset.y.toFloat()) }
            // As filas por cima da que tem o foco (os títulos das secções ocupam a linha toda).
            seen.filter { (it.span < info.maxSpan || it.key == FAVORITES_ROW) && top(it) < offset - size / 2 }.map(::top).distinct().forEach { add(it - line) }
        }
        // A fila de cima ainda não está no ecrã (a subir depressa): perto disso, e acerta-se quando ela aparecer.
        if (stops.isEmpty()) return offset - (line + size + rowGap)
        val last = seen.last().takeIf { it.index == info.totalItemsCount - 1 }
        return lastStop(stops, end = last?.let { top(it) + it.size.height - (containerSize - margin) } ?: Float.MAX_VALUE)
    }
}
