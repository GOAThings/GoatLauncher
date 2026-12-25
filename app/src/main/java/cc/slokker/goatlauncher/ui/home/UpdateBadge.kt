package cc.slokker.goatlauncher.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import cc.slokker.goatlauncher.ui.common.GoatIcons
import cc.slokker.goatlauncher.ui.theme.GoatColors

/**
 * O símbolo de uma versão nova por instalar, no canto de cima do botão das Definições: um círculo da cor da marca com uma
 * seta. O botão leva um recorte à volta dele ([BadgeNotch]), por onde se vê o fundo.
 */
@Composable
internal fun BoxScope.UpdateBadge() {
    val at = LocalHomeShapes.current.badged
    Box(
        Modifier
            .align(Alignment.TopEnd)
            .offset(x = BadgeSize / 2 - at.fromEnd, y = at.fromTop - BadgeSize / 2)
            .size(BadgeSize)
            .background(GoatColors.Badge, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(GoatIcons.Update, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
    }
}

/**
 * Um botão da barra de cima, com cantos de [radius], e um recorte redondo no sítio do [UpdateBadge]: o centro dele fica a
 * [fromEnd] do lado do botão e a [fromTop] do cimo.
 */
internal class BadgeNotch(private val radius: Dp, val fromEnd: Dp, val fromTop: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val end = fromEnd.toPx()
        val center = Offset(if (layoutDirection == LayoutDirection.Rtl) end else size.width - end, fromTop.toPx())
        val button = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(radius.toPx()))) }
        val gap = Path().apply { addOval(Rect(center, (BadgeSize / 2 + BadgeGap).toPx())) }
        Outline.Generic(Path.combine(PathOperation.Difference, button, gap))
    }
}

private val BadgeSize = 18.dp

/** O que fica à vista do fundo entre o símbolo e o botão. */
private val BadgeGap = 2.5.dp
