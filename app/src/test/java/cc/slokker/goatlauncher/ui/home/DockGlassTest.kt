package cc.slokker.goatlauncher.ui.home

import cc.slokker.goatlauncher.data.AccountSettings
import cc.slokker.goatlauncher.ui.theme.SmoothCornerShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** O vidro da doca da Apple TV (a dobra nas bordas e o escuro que a cópia do fundo leva) e os cantos do ecrã inicial. */
class DockGlassTest {
    @Test
    fun roundCornersAreAppleTvsOnTheWholeHomeScreen() {
        val round = HomeShapes.of(AccountSettings.CORNERS_ROUND)
        val rounded = HomeShapes.of(AccountSettings.CORNERS_ROUNDED)
        val square = HomeShapes.of(AccountSettings.CORNERS_SQUARE)
        assertTrue(round.dock is SmoothCornerShape)
        assertNotEquals(rounded.card, round.card)
        assertNotEquals(rounded.button, round.button)
        // Entre os outros dois só mudam as apps.
        assertNotEquals(rounded.tile, square.tile)
        assertEquals(rounded.dock, square.dock)
        assertEquals(rounded.card, square.card)
        assertEquals(rounded.button, square.button)
    }

    @Test
    fun theEdgeFoldsThePictureBack() {
        fun read(depth: Float) = depth + lensShift(depth)
        // Na borda lê-se lá de dentro; onde a dobra acaba, e daí para dentro, o que está mesmo por trás.
        assertEquals(REACH_DP, read(0f), 0.001f)
        assertEquals(BEND_DP, read(BEND_DP), 0.001f)
        assertEquals(40f, read(40f), 0.001f)
        // Pelo meio a leitura volta para trás: a imagem dobra-se sobre si mesma.
        val turn = read(BEND_DP * 0.76f)
        assertTrue(turn < read(0f) && turn < read(BEND_DP) + 0.01f)
    }

    @Test
    fun theCopyIsAsDarkAsTheScreenBehindIt() {
        assertEquals(0.45f, screenVeil(0f), 0.001f)
        assertEquals(0.225f, screenVeil(0.125f), 0.001f)
        assertEquals(0f, screenVeil(0.35f), 0.001f)
        assertEquals(0.39f, screenVeil(0.725f), 0.001f)
        assertEquals(0.78f, screenVeil(1f), 0.001f)
    }

    @Test
    fun nightAndTheChosenDarkeningAddUp() {
        assertEquals(0f, wallpaperShade(night = false, dim = 0), 0.001f)
        assertEquals(0.35f, wallpaperShade(night = true, dim = 0), 0.001f)
        assertEquals(0.4f, wallpaperShade(night = false, dim = 2), 0.001f)
        assertEquals(0.61f, wallpaperShade(night = true, dim = 2), 0.001f)
    }
}
