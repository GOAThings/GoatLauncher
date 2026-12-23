package cc.slokker.goatlauncher.ui.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** OK curto e OK mantido: a pressão longa só conta ao largar o botão. */
class OkPressTest {
    private val press = OkPress(longPressMs = 400)

    @Test
    fun aShortPressIsAClick() {
        press.down(1_000, repeat = 0)
        assertEquals(false, press.up(1_200))
    }

    @Test
    fun aHeldPressArmsAndCountsWhenReleased() {
        press.down(1_000, repeat = 0)
        press.down(1_300, repeat = 1)
        assertFalse(press.armed)
        press.down(1_400, repeat = 2)
        assertTrue(press.armed)
        assertEquals(true, press.up(2_000))
        assertFalse(press.armed)
    }

    @Test
    fun aHeldPressWithoutRepeatsStillCounts() {
        // Há comandos que não repetem a tecla enquanto está em baixo.
        press.down(1_000, repeat = 0)
        assertEquals(true, press.up(1_400))
    }

    @Test
    fun theSystemMaySayItIsALongPressSooner() {
        press.down(1_000, repeat = 0)
        press.down(1_050, repeat = 1, longPress = true)
        assertEquals(true, press.up(1_100))
    }

    @Test
    fun aReleaseOfAPressThatStartedElsewhereDoesNothing() {
        assertNull(press.up(1_000))
        // O foco chegou com o botão em baixo: as repetições também não contam.
        press.down(1_500, repeat = 9, longPress = true)
        assertFalse(press.armed)
        assertNull(press.up(1_600))
        // O foco saiu com o botão em baixo.
        press.down(2_000, repeat = 0)
        press.reset()
        assertNull(press.up(3_000))
    }
}
