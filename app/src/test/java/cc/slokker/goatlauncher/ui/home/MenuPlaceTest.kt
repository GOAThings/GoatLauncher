package cc.slokker.goatlauncher.ui.home

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** De onde sai e para onde cresce o menu de uma app ou de um conteúdo (num ecrã de 960 × 540). */
class MenuPlaceTest {
    private fun place(anchor: Rect?, list: Float, button: Boolean = false, rtl: Boolean = false) = menuPlace(
        anchor, button, list, width = 310f, Size(960f, 540f), margin = 22f, padding = 7f, foot = 10f, pictureMax = 110f, rtl = rtl,
    )

    private fun tile(left: Float, top: Float) = Rect(Offset(left, top), Size(148f, 83f))

    private operator fun Rect.contains(o: Rect) = o.left >= left && o.right <= right && o.top >= top && o.bottom <= bottom

    @Test
    fun growsUpAroundTheAppWhenThereIsRoom() {
        val app = tile(234f, 410f)
        val at = place(app, list = 200f)
        assertTrue(at.up)
        // O banner não sai do sítio, e fica dentro da forma, no pé dela.
        assertEquals(app, at.picture)
        assertEquals(app, at.from)
        assertTrue(app in at.panel)
        assertEquals(app.bottom + 10f, at.panel.bottom, 0.01f)
        // As opções acabam logo por cima dele.
        assertEquals(app.top - 10f, at.listTop + 200f, 0.01f)
    }

    @Test
    fun growsDownFromTheTopOfTheScreen() {
        val app = tile(234f, 100f)
        val at = place(app, list = 200f)
        assertFalse(at.up)
        assertEquals(app, at.picture)
        assertEquals(app.bottom + 10f, at.listTop, 0.01f)
        assertTrue(at.panel.bottom <= 540f - 22f)
    }

    @Test
    fun staysOnTheScreenAtTheEdges() {
        for (app in listOf(tile(62f, 410f), tile(750f, 410f), tile(750f, 100f))) {
            val at = place(app, list = 200f)
            assertTrue(at.panel in Rect(22f, 22f, 938f, 518f))
            assertTrue(at.picture!! in at.panel)
            // O nome cabe ao lado do banner, sem o tapar.
            assertTrue(at.nameWidth > 90f)
            assertTrue(at.nameLeft >= at.picture.right || at.nameLeft + at.nameWidth <= at.picture.left)
        }
    }

    @Test
    fun aTallMenuLeansOnTheMarginAndTakesThePictureAlong() {
        // Todas as opções, a partir do meio do ecrã: não cabe para nenhum lado.
        val at = place(tile(234f, 260f), list = 360f)
        assertEquals(22f, at.panel.top, 0.01f)
        assertTrue(at.picture!! in at.panel)
        assertTrue(at.panel.bottom <= 518f)
    }

    @Test
    fun theFirstOptionTakesThePlaceOfAButton() {
        val button = Rect(Offset(48f, 330f), Size(130f, 38f))
        val at = place(button, list = 120f, button = true)
        assertTrue(at.up)
        assertNull(at.picture)
        assertEquals(button.bottom, at.listTop + 120f, 0.01f)
        assertEquals(button.left, at.panel.left + 7f, 0.01f)
    }

    @Test
    fun onABigCardItStaysInItsCorner() {
        val card = Rect(Offset(52f, 110f), Size(390f, 220f))
        val at = place(card, list = 130f)
        assertNull(at.picture)
        assertTrue(at.panel in card)
        assertTrue(at.from in at.panel)
        // Em árabe, no outro canto.
        assertTrue(place(card, list = 130f, rtl = true).panel.right > card.center.x)
    }

    @Test
    fun withoutAPlaceItOpensInTheMiddle() {
        val at = place(null, list = 120f)
        assertEquals(480f, at.panel.center.x, 0.01f)
        assertEquals(270f, at.panel.center.y, 0.01f)
    }
}
