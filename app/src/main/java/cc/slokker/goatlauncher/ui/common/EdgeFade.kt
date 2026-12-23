package cc.slokker.goatlauncher.ui.common

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/*
 * As pontas das listas: em vez de cortadas a direito (por baixo de um título, por cima de um rodapé), apagam-se, e só
 * onde há mais para ver, como nas da GoatTV. Quem se apaga é a lista, não a caixa à volta dela: o contorno do foco, que
 * se desenha por cima (ver slidingFocusHost), fica sempre inteiro.
 */

/** Apaga as pontas de uma lista de linhas (ver acima). */
fun Modifier.fadeEdges(state: LazyListState): Modifier = fadeEdges(
    above = { hiddenAbove(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) },
    below = {
        val info = state.layoutInfo
        info.visibleItemsInfo.lastOrNull()
            ?.let { hiddenBelow(it.index, info.totalItemsCount, it.offset + it.size + info.afterContentPadding, info.viewportEndOffset) } ?: 0f
    },
)

/** O mesmo numa grelha. */
fun Modifier.fadeEdges(state: LazyGridState): Modifier = fadeEdges(
    above = { hiddenAbove(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) },
    below = {
        val info = state.layoutInfo
        info.visibleItemsInfo.lastOrNull()
            ?.let { hiddenBelow(it.index, info.totalItemsCount, it.offset.y + it.size.height + info.afterContentPadding, info.viewportEndOffset) } ?: 0f
    },
)

/** O mesmo num texto (ou outra coluna) que rola: antes do verticalScroll. */
fun Modifier.fadeEdges(state: ScrollState): Modifier = fadeEdges(
    above = { state.value.toFloat() },
    // Antes de se medir, o fim é o maior número que há.
    below = { if (state.maxValue == Int.MAX_VALUE) 0f else (state.maxValue - state.value).toFloat() },
)

/** [above] e [below]: quanto há (em px) para lá de cada ponta, lidos só ao desenhar. O apagar entra com os primeiros px. */
private fun Modifier.fadeEdges(above: () -> Float, below: () -> Float): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
        val h = EdgeFade.toPx()
        val band = Size(size.width, h)
        val top = Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = 0f, endY = h)
        val bottom = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = size.height - h, endY = size.height)
        onDrawWithContent {
            drawContent()
            val up = (above() / h).coerceIn(0f, 1f)
            val down = (below() / h).coerceIn(0f, 1f)
            if (up > 0f) drawRect(top, size = band, alpha = up, blendMode = BlendMode.DstOut)
            if (down > 0f) drawRect(bottom, Offset(0f, size.height - h), band, alpha = down, blendMode = BlendMode.DstOut)
        }
    }

/** Quanto há por cima do que se vê: com o primeiro elemento já fora, o bastante para apagar a ponta por inteiro. */
internal fun hiddenAbove(first: Int, offset: Int): Float = if (first > 0) Float.MAX_VALUE else offset.toFloat()

/** Quanto há por baixo: o último à vista é o [last] de [count] e acaba em [end], com a lista a acabar em [viewportEnd]. */
internal fun hiddenBelow(last: Int, count: Int, end: Int, viewportEnd: Int): Float =
    if (last < count - 1) Float.MAX_VALUE else (end - viewportEnd).coerceAtLeast(0).toFloat()

private val EdgeFade = 18.dp
