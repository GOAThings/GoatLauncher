package cc.slokker.goatlauncher.ui.common

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** O movimento das janelas e dos avisos: as molas dos filmes que se escolheram. */
class PopupTest {
    @Test
    fun aSpringStartsStillAndEndsInItsPlace() {
        for (damping in listOf(0.7f, 0.78f, 0.94f, 1f)) {
            assertEquals(0f, popupSpringAt(0f, 0.5f, damping), 0f)
            assertEquals(0f, popupSpringAt(-1f, 0.5f, damping), 0f)
            // Arranca devagar (parada), e ao fim de umas voltas está no sítio.
            assertTrue(popupSpringAt(0.01f, 0.5f, damping) < 0.02f)
            assertEquals(1f, popupSpringAt(1.6f, 0.5f, damping), 0.002f)
        }
    }

    @Test
    fun onlyASoftSpringGoesPastItsPlace() {
        fun highest(damping: Float) = (0..200).maxOf { popupSpringAt(it / 100f, 0.48f, damping) }
        // 0,78 passa uns 2% e volta; sem folga nenhuma, nunca passa.
        assertTrue(highest(0.78f) in 1.01f..1.04f)
        assertTrue(highest(0.7f) > highest(0.78f))
        assertTrue(highest(1f) <= 1f)
        // Aos 0,48 s já lá está quase toda.
        assertTrue(popupSpringAt(0.48f, 0.48f, 0.78f) > 0.98f)
    }

    @Test
    fun theLayerHoldsTheWholeWayAndNothingOfTheRestOfTheScreen() {
        val screen = Size(960f, 540f)
        val tile = Rect(62f, 410f, 210f, 493f)
        val menu = Rect(52f, 260f, 362f, 503f)
        val area = popupArea(screen, tile, menu)
        for (p in listOf(0f, 0.4f, 1f, 1.03f)) {
            val r = lerpRect(tile, menu, p)
            assertTrue("$p", r.left >= area.left && r.top >= area.top && r.right <= area.right && r.bottom <= area.bottom)
        }
        // Menos de um quinto do ecrã, e nunca fora dele.
        assertTrue(area.width * area.height < 960 * 540 / 5)
        assertEquals(IntRect(0, 0, 960, 540), popupArea(screen, Rect(0f, 0f, 960f, 540f)))
    }

    @Test
    fun theShapeGoesStraightFromOnePlaceToTheOther() {
        val a = Rect(10f, 20f, 30f, 40f)
        val b = Rect(100f, 0f, 300f, 200f)
        assertEquals(a, lerpRect(a, b, 0f))
        assertEquals(b, lerpRect(a, b, 1f))
        assertEquals(Rect(55f, 10f, 165f, 120f), lerpRect(a, b, 0.5f))
        // Um pouco para lá do sítio (a mola): a forma também passa.
        assertTrue(lerpRect(a, b, 1.02f).width > b.width)
    }
}
