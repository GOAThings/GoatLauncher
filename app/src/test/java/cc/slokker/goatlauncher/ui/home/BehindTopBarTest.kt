package cc.slokker.goatlauncher.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test

/** Até onde desce a página da Apple TV com o foco em cada sítio: há sempre uma fila inteira logo por baixo da barra. */
class BehindTopBarTest {
    // As medidas do ecrã (960 × 540 dp), com 1 px por dp: o primeiro ecrã acaba na doca (83 de favoritos + 2 × 18).
    private fun page(rows: Int) = PageSizes(
        screen = 438f, dock = 119f, dockPadding = 18f, beforeRows = 28f, rows = rows, row = 83f, rowGap = 20f,
        intoMargin = 8f, underBar = 2f, behindBar = 22f,
    )

    private val favorites = 337f
    private val step = 103f

    /** Onde começa a fila [i] (0: a primeira) das outras apps. */
    private fun row(i: Int) = 466f + i * step

    @Test
    fun cardsAndDockShowTheFirstScreen() {
        assertEquals(0f, page(8).scrollFor(40f), 0f)
        assertEquals(0f, page(8).scrollFor(favorites), 0f)
    }

    @Test
    fun theFirstRowKeepsTheDockUnderTheBar() {
        assertEquals(favorites - 2, page(8).scrollFor(row(0)), 0f)
        assertEquals(favorites - 2, page(1).scrollFor(row(0)), 0f)
    }

    @Test
    fun otherRowsKeepTheRowAboveUnderTheBar() {
        assertEquals(row(0) - 2, page(8).scrollFor(row(1)), 0f)
        assertEquals(row(1) - 2, page(8).scrollFor(row(2)), 0f)
    }

    @Test
    fun withTheLastRowInViewThePageStaysStill() {
        // Três filas cabem por baixo da doca: descer por elas não mexe a página.
        for (i in 0..2) assertEquals(favorites - 2, page(3).scrollFor(row(i)), 0f)
        // Com cinco, a última já se vê com a segunda logo por baixo da barra.
        assertEquals(row(1) - 2, page(5).scrollFor(row(2)), 0f)
        assertEquals(row(1) - 2, page(5).scrollFor(row(3)), 0f)
        assertEquals(row(1) - 2, page(5).scrollFor(row(4)), 0f)
    }

    @Test
    fun theLastRowIsAlwaysWhole() {
        for (rows in 1..12) {
            val bottom = row(rows - 1) + 83f - page(rows).scrollFor(row(rows - 1))
            assertEquals("$rows rows", true, bottom <= 438f + 8f)
        }
    }

    @Test
    fun theAppleTvThemeStopsWithTheDockAtTheTopOfTheScreen() {
        // Sem barra de cima: a doca (110, acaba aos 505) pára inteira a 29 do cimo do ecrã, e depois as filas (70, com 36 entre elas).
        val page = PageSizes(screen = 505f, dock = 110f, beforeRows = 39f, rows = 6, row = 70f, rowGap = 36f, intoMargin = 8f, underBar = 29f)
        assertEquals(366f, page.firstStop, 0f)
        assertEquals(0f, page.scrollFor(415f), 0f)
        // Antes de descer, a primeira fila está mais acima (a espreitar no fundo do ecrã): dá o mesmo.
        assertEquals(366f, page.scrollFor(544f), 0f)
        assertEquals(366f, page.scrollFor(544f - 18f), 0f)
        assertEquals(544f - 29f, page.scrollFor(544f + 106f), 0f)
    }

    @Test
    fun aPositionReadHalfwayThroughTheSlideGivesTheSamePlace() {
        val page = page(8)
        assertEquals(page.scrollFor(row(0)), page.scrollFor(row(0) - 30), 0f)
        assertEquals(page.scrollFor(row(0)), page.scrollFor(row(0) + 30), 0f)
        assertEquals(page.scrollFor(row(1)), page.scrollFor(row(1) + 40), 0f)
        assertEquals(0f, page.scrollFor(favorites + 40), 0f)
    }

    @Test
    fun beforeTheRowsAreMeasuredItStillGoesSomewhereSane() {
        assertEquals(favorites - 2, page(8).copy(row = 0f, rowGap = 0f).scrollFor(row(0)), 0f)
    }
}
