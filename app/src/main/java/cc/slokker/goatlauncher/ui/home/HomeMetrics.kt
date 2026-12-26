package cc.slokker.goatlauncher.ui.home

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * As medidas do ecrã inicial, num só sítio: o ecrã e a pré-visualização da Aparência usam estas, por isso a
 * pré-visualização não se afasta do ecrã quando uma muda. (O ecrã da TV tem 960 × 540 dp.)
 */
object HomeMetrics {
    /** Os favoritos na fila (e as apps da grelha). */
    val TileWidth = 148.dp
    val TileGap = 24.dp
    val TilesRowWidth = TileWidth * FavoriteCount + TileGap * (FavoriteCount - 1)

    /** Os banners com [count] favoritos: a fila tem sempre a mesma largura, por isso com menos são maiores. */
    fun tileWidth(count: Int): Dp = (TilesRowWidth - TileGap * (count - 1)) / count

    /** A doca da Apple TV: a folga à volta dos favoritos, igual dos quatro lados (40 px num ecrã Full HD, como no tvOS). */
    val DockPadding = 20.dp

    /** As outras apps por baixo da doca: o espaço antes da primeira fila; e entre filas (também no separador Apps). */
    val BelowDock = 28.dp
    val RowGap = 20.dp

    /** A altura dos cartões da fila do "Continuar a ver" (a largura vem da forma da imagem). */
    val CardHeight = 88.dp

    /** Os cartões grandes da Apple TV ocupam a altura que sobra, até esta. */
    val TopShelfCardMax = 230.dp

    /** O carrossel: a altura máxima do cartão do meio, o tamanho dos vizinhos e o espaço entre eles. */
    val CarouselMax = 300.dp
    const val CarouselSideScale = 0.72f
    val CarouselGap = 28.dp
}
