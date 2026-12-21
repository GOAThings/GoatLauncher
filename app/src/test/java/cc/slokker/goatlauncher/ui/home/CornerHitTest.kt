package cc.slokker.goatlauncher.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** O protetor de ecrã DVD acerta mesmo num canto a cada 20 minutos, e nunca entre eles. */
class CornerHitTest {
    private val period = 20 * 60.0

    /** Corre [seconds] segundos a ~60 fps (com frames perdidas) e devolve os momentos dos cantos e onde foram. */
    private fun run(path: BouncePath, seconds: Double, seed: Int): List<Triple<Double, Float, Float>> {
        val rnd = Random(seed)
        val corners = mutableListOf<Triple<Double, Float, Float>>()
        var t = 0.0
        var lastX = 0L
        var lastY = 0L
        while (t < seconds) {
            t += if (rnd.nextInt(50) == 0) 2 / 60.0 else 1 / 60.0
            val hx = path.hitsX(t) != lastX
            val hy = path.hitsY(t) != lastY
            lastX = path.hitsX(t)
            lastY = path.hitsY(t)
            if (hx && hy) corners += Triple(t, path.x(t), path.y(t))
        }
        return corners
    }

    @Test
    fun cantoACada20Minutos() {
        // Vários tamanhos de ecrã/logótipo (1080p e 4K), à velocidade de 70 dp a densidade 2 e 4.
        for ((mx, my, speed) in listOf(Triple(1500f, 880f, 140f), Triple(1480f, 860f, 140f), Triple(3000f, 1760f, 280f), Triple(1501f, 803f, 140f))) {
            val path = BouncePath(mx, my, speed, period)
            val corners = run(path, 3 * period + 1, seed = mx.toInt())
            assertEquals("$mx x $my", 3, corners.size)
            corners.forEachIndexed { i, (t, x, y) ->
                assertEquals((i + 1) * period, t, 0.05)
                // Mesmo no canto (a menos de uma frame de caminho).
                assertTrue("x=$x", x <= speed / 30 || x >= mx - speed / 30)
                assertTrue("y=$y", y <= speed / 30 || y >= my - speed / 30)
            }
        }
    }

    @Test
    fun velocidadeQuaseIgual() {
        val path = BouncePath(1500f, 880f, 140f, period)
        val vx = path.crossingsX * 1500 / period
        val vy = path.crossingsY * 880 / period
        assertEquals(140.0, vx, 3.0)
        assertEquals(105.0, vy, 3.0)
    }
}
