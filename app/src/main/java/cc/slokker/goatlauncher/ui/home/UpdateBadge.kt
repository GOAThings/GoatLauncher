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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import cc.slokker.goatlauncher.ui.common.GoatIcons
import cc.slokker.goatlauncher.ui.theme.ControlRadius
import cc.slokker.goatlauncher.ui.theme.GoatColors

/**
 * O símbolo de uma versão nova por instalar, no canto de cima do botão das Definições: um círculo da cor da marca com uma
 * seta. O botão leva um recorte à volta dele ([BadgeNotch]), por onde se vê o fundo.
 */
@Composable
internal fun BoxScope.UpdateBadge() {
    Box(
        Modifier
            .align(Alignment.TopEnd)
            .offset(x = BadgeSize / 2 - BadgeFromEnd, y = BadgeFromTop - BadgeSize / 2)
            .size(BadgeSize)
            .background(GoatColors.Badge, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(GoatIcons.Update, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
    }
}

/** Os cantos dos botões da barra de cima, com um recorte redondo no sítio do [UpdateBadge]. */
internal object BadgeNotch : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val fromEnd = BadgeFromEnd.toPx()
        val center = Offset(if (layoutDirection == LayoutDirection.Rtl) fromEnd else size.width - fromEnd, BadgeFromTop.toPx())
        val button = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(ControlRadius.toPx()))) }
        val gap = Path().apply { addOval(Rect(center, (BadgeSize / 2 + BadgeGap).toPx())) }
        Outline.Generic(Path.combine(PathOperation.Difference, button, gap))
    }
}

private val BadgeSize = 18.dp

/** O centro do símbolo: a esta distância do lado do botão e do cimo dele. */
private val BadgeFromEnd = 2.dp
private val BadgeFromTop = 1.dp

/** O que fica à vista do fundo entre o símbolo e o botão. */
private val BadgeGap = 2.5.dp
