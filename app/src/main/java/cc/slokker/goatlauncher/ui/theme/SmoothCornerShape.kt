package cc.slokker.goatlauncher.ui.theme

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

/**
 * Um retângulo com os cantos da Apple: a curva começa mais cedo do que num arco de círculo e cresce aos poucos, por isso
 * não se vê onde a borda deixa de ser direita. [radius] é o raio como a Apple o conta (a curva ocupa [Reach] vezes esse
 * raio de cada lado, e passa pelo mesmo sítio que o arco a meio do canto).
 */
class SmoothCornerShape(private val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { radius.toPx() }.coerceAtMost(size.minDimension / 2 / Reach)
        val w = size.width
        val h = size.height
        val path = Path()
        path.moveTo(w - Reach * r, 0f)
        // Os quatro cantos, no sentido dos ponteiros: cada um é o mesmo, rodado ([along]: ao longo da borda por onde se
        // chega; [away]: ao longo da borda por onde se sai).
        path.corner(r, w, 0f, alongX = -1f, alongY = 0f, awayX = 0f, awayY = 1f)
        path.lineTo(w, h - Reach * r)
        path.corner(r, w, h, alongX = 0f, alongY = -1f, awayX = -1f, awayY = 0f)
        path.lineTo(Reach * r, h)
        path.corner(r, 0f, h, alongX = 1f, alongY = 0f, awayX = 0f, awayY = -1f)
        path.lineTo(0f, Reach * r)
        path.corner(r, 0f, 0f, alongX = 0f, alongY = 1f, awayX = 1f, awayY = 0f)
        path.close()
        return Outline.Generic(path)
    }

    private companion object {
        /** Quanto a curva ocupa de cada borda, em raios. */
        const val Reach = 1.528665f
    }
}

/** Um canto em ([x], [y]), desde a borda por onde se chega até à por onde se sai (os pontos do UIBezierPath, em raios). */
private fun Path.corner(r: Float, x: Float, y: Float, alongX: Float, alongY: Float, awayX: Float, awayY: Float) {
    fun px(a: Float, b: Float) = x + (alongX * a + awayX * b) * r
    fun py(a: Float, b: Float) = y + (alongY * a + awayY * b) * r
    fun curve(a1: Float, b1: Float, a2: Float, b2: Float, a3: Float, b3: Float) =
        cubicTo(px(a1, b1), py(a1, b1), px(a2, b2), py(a2, b2), px(a3, b3), py(a3, b3))
    curve(1.088493f, 0f, 0.868407f, 0f, 0.631494f, 0.074911f)
    curve(0.372824f, 0.169060f, 0.169060f, 0.372824f, 0.074911f, 0.631494f)
    curve(0f, 0.868407f, 0f, 1.088493f, 0f, 1.528665f)
}
