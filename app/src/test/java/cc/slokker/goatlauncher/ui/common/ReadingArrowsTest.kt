package cc.slokker.goatlauncher.ui.common

import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.Key
import org.junit.Assert.assertEquals
import org.junit.Test

/** As setas para trás e para a frente: ao contrário nas línguas que se leem da direita para a esquerda. */
class ReadingArrowsTest {
    @Test
    fun backIsOnTheSideWhereReadingStarts() {
        val latin = ReadingArrows(rtl = false)
        assertEquals(listOf(Key.DirectionLeft, FocusDirection.Left, FocusDirection.Right), listOf(latin.backKey, latin.back, latin.forward))
        val arabic = ReadingArrows(rtl = true)
        assertEquals(listOf(Key.DirectionRight, FocusDirection.Right, FocusDirection.Left), listOf(arabic.backKey, arabic.back, arabic.forward))
    }
}
