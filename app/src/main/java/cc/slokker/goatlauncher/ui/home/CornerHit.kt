package cc.slokker.goatlauncher.ui.home

import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * O caminho do logótipo DVD, calculado a partir do tempo (e não somando passos de cada frame, para que uma frame
 * perdida não o desvie). As velocidades são escolhidas para que, partindo do canto de cima à esquerda, o logótipo
 * acerte mesmo num canto de [periodSeconds] em [periodSeconds] segundos, e nunca antes: em cada período faz
 * [crossingsX] travessias na horizontal e [crossingsY] na vertical, números sem divisores comuns, por isso as duas
 * bordas só coincidem no fim do período.
 *
 * [maxX] e [maxY] são o espaço livre (ecrã menos o logótipo); [speed] é a velocidade horizontal aproximada, em px/s.
 */
internal class BouncePath(val maxX: Float, val maxY: Float, speed: Float, val periodSeconds: Double) {
    val crossingsX: Long
    val crossingsY: Long

    init {
        val a = (speed * periodSeconds / maxX).roundToLong().coerceAtLeast(1)
        // Na vertical a 3/4 da velocidade horizontal, como antes; acerta-se o número para não ter divisores com [a].
        var b = (speed * 0.75 * periodSeconds / maxY).roundToLong().coerceAtLeast(1)
        var step = 1L
        while (gcd(a, b) != 1L) {
            b += if (step % 2 == 1L) step else -step
            if (b < 1) b = 1
            step++
        }
        crossingsX = a
        crossingsY = b
    }

    /** Quantas bordas laterais (em x) e de cima/baixo (em y) já bateu ao fim de [t] segundos. */
    fun hitsX(t: Double): Long = floor(t * crossingsX / periodSeconds).toLong()
    fun hitsY(t: Double): Long = floor(t * crossingsY / periodSeconds).toLong()

    fun x(t: Double): Float = triangle(t * crossingsX / periodSeconds) * maxX
    fun y(t: Double): Float = triangle(t * crossingsY / periodSeconds) * maxY

    /** Vai de 0 a 1 e volta a 0, uma travessia por unidade de [u]. */
    private fun triangle(u: Double): Float {
        val n = floor(u)
        val f = (u - n).toFloat()
        return if (n.toLong() % 2 == 0L) f else 1f - f
    }

    private fun gcd(a: Long, b: Long): Long = if (b == 0L) a else gcd(b, a % b)
}
