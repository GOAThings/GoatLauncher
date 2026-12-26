package cc.slokker.goatlauncher.data

import com.google.gson.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A disposição e o estilo do "Continuar a ver" guardados na conta. */
class LayoutSettingTest {
    private fun read(vararg pairs: Pair<String, String>) =
        AccountSettings.fromJson(JsonObject().apply { pairs.forEach { (k, v) -> addProperty(k, v) } })

    @Test
    fun knownStylesAreKept() {
        AccountSettings.STYLES.forEach { assertEquals(it, read("continue_style" to it).continueStyle) }
    }

    @Test
    fun unknownValuesFallBack() {
        val settings = read("layout" to "somethingNew", "continue_style" to "downunder")
        assertEquals(AccountSettings.LAYOUT_ANDROID, settings.layout)
        assertEquals(AccountSettings.STYLE_ROW, settings.continueStyle)
    }

    @Test
    fun aStyleSavedAsALayoutBecomesTheStyle() {
        val settings = read("layout" to "carousel", "continue_style" to "shelf")
        assertEquals(AccountSettings.LAYOUT_ANDROID, settings.layout)
        assertEquals(AccountSettings.STYLE_CAROUSEL, settings.continueStyle)
    }

    @Test
    fun moviesAndContinueWatchingNeverShowTogether() {
        val movies = Wallpaper(Wallpaper.TYPE_TMDB, TmdbFeed.ID)
        for (layout in listOf(AccountSettings.LAYOUT_ANDROID, AccountSettings.LAYOUT_APPLE_TV)) {
            val before = AccountSettings(layout = layout)
            assertTrue(before.continueShown)
            // Escolher os filmes tapa-o; outro fundo devolve-o.
            val picked = before.copy(wallpaper = movies)
            assertFalse(picked.continueShown)
            assertTrue(picked.copy(wallpaper = Wallpaper.FREE).continueShown)
            // Ligá-lo troca os filmes pelas fotos; desligá-lo não mexe no fundo.
            val on = picked.withContinueWatching(true, AccountSettings.STYLE_SHELF)
            assertTrue(on.continueShown)
            assertEquals(Wallpaper.FREE, on.wallpaper)
            assertEquals(AccountSettings.STYLE_SHELF, on.continueStyle)
            assertEquals(movies, picked.withContinueWatching(false).wallpaper)
        }
    }

    @Test
    fun styleSurvivesARoundTrip() {
        val saved = AccountSettings(continueStyle = AccountSettings.STYLE_CAROUSEL).toJson()
        assertEquals(AccountSettings.STYLE_CAROUSEL, AccountSettings.fromJson(saved).continueStyle)
        // "As apps ao lado" saiu na 0.17.2: quem a tinha fica com a fila de cartões.
        saved.addProperty("continue_style", "column")
        assertEquals(AccountSettings.STYLE_ROW, AccountSettings.fromJson(saved).continueStyle)
    }
}
