package cc.slokker.goatlauncher.ui.home

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cc.slokker.goatlauncher.data.AccountSettings
import cc.slokker.goatlauncher.ui.theme.ControlRadius
import cc.slokker.goatlauncher.ui.theme.GoatShapes
import cc.slokker.goatlauncher.ui.theme.SmoothCornerShape

/**
 * Os cantos de tudo o que está no ecrã inicial, conforme os que se escolheram (Definições → Aparência → Cantos). Os
 * redondos são os da Apple TV, nas duas disposições: cartões e painéis de cantos largos, botões em cápsula. Com os outros
 * dois só mudam as apps, e o resto fica com os de sempre. As Definições e os menus têm sempre os seus (GoatShapes).
 */
@Immutable
internal class HomeShapes(
    /** Os banners das apps, e o efeito de foco à volta deles. */
    val tile: Dp,
    /** A doca da Apple TV. */
    val dock: Shape = RoundedCornerShape(30.dp),
    /** Os cartões da fila do "Continuar a ver", e o logo de um canal em destaque. */
    val card: Shape = GoatShapes.Control,
    /** Os cartões grandes da disposição Apple TV, e os do carrossel. */
    val topShelf: Shape = RoundedCornerShape(14.dp),
    val carousel: Shape = RoundedCornerShape(18.dp),
    /** O painel "A seguir" e as imagens dele, e os logos dos últimos canais. */
    val panel: Shape = GoatShapes.Panel,
    val thumb: Shape = GoatShapes.Small,
    val logo: Shape = GoatShapes.Control,
    /** O "Continuar" e os botões da barra de cima; e o das Definições com o símbolo de uma versão nova. */
    val button: Shape = GoatShapes.Control,
    val badged: BadgeNotch = BadgeNotch(ControlRadius, fromEnd = 2.dp, fromTop = 1.dp),
    /** A barra dos separadores, e o destaque que desliza dentro dela. */
    val tabs: Shape = GoatShapes.Bar,
    val tab: Dp = ControlRadius,
) {
    companion object {
        private val Square = HomeShapes(tile = 2.dp)
        private val Rounded = HomeShapes(tile = ControlRadius)

        /** Os da Apple TV. A doca: 70 px num ecrã Full HD, medidos nas imagens do tvOS 27 que a Apple publica. */
        private val Round = HomeShapes(
            tile = 16.dp,
            dock = SmoothCornerShape(35.dp),
            card = RoundedCornerShape(16.dp),
            topShelf = RoundedCornerShape(20.dp),
            carousel = RoundedCornerShape(26.dp),
            panel = RoundedCornerShape(24.dp),
            thumb = RoundedCornerShape(8.dp),
            logo = RoundedCornerShape(12.dp),
            button = CircleShape,
            badged = BadgeNotch(TopButtonSize / 2, fromEnd = 5.dp, fromTop = 5.dp),
            tabs = CircleShape,
            tab = 100.dp,
        )

        fun of(corners: String): HomeShapes = when (corners) {
            AccountSettings.CORNERS_SQUARE -> Square
            AccountSettings.CORNERS_ROUND -> Round
            else -> Rounded
        }
    }
}

internal val LocalHomeShapes = staticCompositionLocalOf { HomeShapes.of(AccountSettings.CORNERS_ROUNDED) }
