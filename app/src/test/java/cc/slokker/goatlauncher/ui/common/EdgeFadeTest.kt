package cc.slokker.goatlauncher.ui.common

import org.junit.Assert.assertEquals
import org.junit.Test

/** Quanto de uma lista está escondido para lá de cada ponta: só aí ela se apaga. */
class EdgeFadeTest {
    @Test
    fun aListAtTheTopShowsItsFirstRowWhole() {
        assertEquals(0f, hiddenAbove(first = 0, offset = 0), 0f)
    }

    @Test
    fun aboveGrowsWithTheScroll() {
        assertEquals(12f, hiddenAbove(first = 0, offset = 12), 0f)
        assertEquals(Float.MAX_VALUE, hiddenAbove(first = 2, offset = 0), 0f)
    }

    @Test
    fun belowUntilTheLastRowIsWhole() {
        assertEquals(Float.MAX_VALUE, hiddenBelow(last = 5, count = 9, end = 700, viewportEnd = 640), 0f)
        assertEquals(60f, hiddenBelow(last = 8, count = 9, end = 700, viewportEnd = 640), 0f)
        assertEquals(0f, hiddenBelow(last = 8, count = 9, end = 640, viewportEnd = 640), 0f)
        // Uma lista mais curta do que a caixa.
        assertEquals(0f, hiddenBelow(last = 1, count = 2, end = 120, viewportEnd = 640), 0f)
    }
}
