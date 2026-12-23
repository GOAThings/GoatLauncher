package cc.slokker.goatlauncher.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

/** Onde abre o menu de uma app: por cima do banner, por baixo, ou onde o tapa menos. */
class MenuTopTest {
    private fun top(top: Int, bottom: Int, height: Int) = menuTop(top, bottom, height, screen = 540, gap = 12, margin = 24)

    @Test
    fun aboveWhenItFits() {
        assertEquals(400 - 12 - 250, top(400, 483, 250))
    }

    @Test
    fun belowWhenItDoesNotFitAbove() {
        assertEquals(163 + 12, top(80, 163, 250))
    }

    @Test
    fun whereItCoversTheBannerTheLeast() {
        // Na doca, com todas as opções: não cabe por cima; em cima do ecrã tapa menos do que em baixo.
        assertEquals(24, top(392, 475, 420))
        assertEquals(540 - 24 - 420, top(80, 163, 420))
    }

    @Test
    fun tallerThanTheScreenStartsAtTheTop() {
        assertEquals(24, top(80, 163, 600))
        assertEquals(24, top(392, 475, 600))
    }
}
