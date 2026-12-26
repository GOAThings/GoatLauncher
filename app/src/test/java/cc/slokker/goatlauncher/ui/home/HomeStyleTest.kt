package cc.slokker.goatlauncher.ui.home

import cc.slokker.goatlauncher.data.AccountSettings
import cc.slokker.goatlauncher.data.SecretText
import cc.slokker.goatlauncher.data.Themes
import cc.slokker.goatlauncher.data.TmdbFeed
import cc.slokker.goatlauncher.data.VideoWallpapers
import cc.slokker.goatlauncher.data.Wallpaper
import cc.slokker.goatlauncher.ui.Screen
import cc.slokker.goatlauncher.ui.state.TestStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** As listas de opções do ecrã inicial: estilos, efeitos de foco e fundos, com os ids guardados de sempre. */
class HomeStyleTest {
    private val s = TestStrings.create()

    @Test
    fun theAndroidStylesAreTheStoredOnesInSettingsOrder() {
        assertEquals(AccountSettings.STYLES, HomeStyle.ANDROID.map { it.continueStyle })
    }

    @Test
    fun everyStoredPairReadsAsItsStyle() {
        for (style in HomeStyle.ANDROID) {
            assertEquals(style, HomeStyle.of(AccountSettings.LAYOUT_ANDROID, style.continueStyle!!))
            // Na Apple TV o estilo guardado não conta.
            assertEquals(HomeStyle.AppleTv, HomeStyle.of(AccountSettings.LAYOUT_APPLE_TV, style.continueStyle!!))
        }
        assertEquals(HomeStyle.CardRow, HomeStyle.of(AccountSettings.LAYOUT_ANDROID, "downunder"))
        assertEquals(HomeStyle.Spotlight, HomeStyle.of(AccountSettings().copy(continueStyle = AccountSettings.STYLE_SPOTLIGHT)))
        assertEquals(HomeStyle.AppleTv, HomeStyle.of(AccountSettings().copy(layout = AccountSettings.LAYOUT_APPLE_TV)))
        assertEquals(HomeStyle.CardRow, HomeStyle.of(AccountSettings()))
        // O ecrã inteiro da Apple TV só existe na disposição dela.
        assertEquals(HomeStyle.FullAppleTv, HomeStyle.of(AccountSettings(layout = AccountSettings.LAYOUT_APPLE_TV, fullAppleTv = true)))
        assertEquals(HomeStyle.CardRow, HomeStyle.of(AccountSettings(fullAppleTv = true)))
    }

    @Test
    fun settingsAlwaysGoBackSomewhere() {
        for (style in HomeStyle.entries) {
            assertEquals(Screen.Home, style.afterSettings(Screen.Home))
            // Abertas nas Apps, e lá dentro passou-se à disposição Apple TV: não há Apps para onde voltar.
            assertEquals(if (style.hasAppsTab) Screen.Apps else Screen.Home, style.afterSettings(Screen.Apps))
        }
    }

    @Test
    fun whatEachStyleShows() {
        // O que o ecrã inicial lia de seis booleanos.
        assertEquals(listOf(HomeStyle.Shelf, HomeStyle.Spotlight, HomeStyle.AllApps), HomeStyle.entries.filter { it.shelfHero })
        assertEquals(listOf(HomeStyle.AppleTv, HomeStyle.FullAppleTv), HomeStyle.entries.filterNot { it.hasAppsTab })
        // Com quatro, cinco ou seis favoritos a fila e a doca têm sempre a mesma largura.
        for (n in AccountSettings.DOCK_APPS_OPTIONS) {
            assertEquals(FullTv.RowWidth.value, (FullTv.tileWidth(n) * n + HomeMetrics.TileGap * (n - 1)).value, 0.01f)
            assertEquals(HomeMetrics.TilesRowWidth.value, (HomeMetrics.tileWidth(n) * n + HomeMetrics.TileGap * (n - 1)).value, 0.01f)
        }
        assertEquals(HomeMetrics.TileWidth.value, HomeMetrics.tileWidth(FavoriteCount).value, 0.01f)
    }

    @Test
    fun labels() {
        assertEquals(HomeStyle.APPLE_TV_NAME, HomeStyle.AppleTv.label(s))
        assertEquals(s.layoutAppleFull, HomeStyle.FullAppleTv.label(s))
        assertEquals("Android TV · ${s.styleSpotlightNext}", HomeStyle.Spotlight.label(s))
        assertEquals("Android TV · ${s.styleRow}", HomeStyle.CardRow.label(s))
        assertEquals(
            listOf(s.styleRow, s.styleShelf, s.styleSpotlightNext, s.styleCarousel, s.styleAllApps),
            HomeStyle.ANDROID.map { it.styleLabel(s) },
        )
    }

    @Test
    fun focusEffectsAreTheStoredOnesInSettingsOrder() {
        assertEquals(AccountSettings.FOCUS_EFFECTS, FocusEffectKind.entries.map { it.id })
        for (kind in FocusEffectKind.entries) assertEquals(kind, FocusEffectKind.of(kind.id))
        assertEquals(FocusEffectKind.BORDER, FocusEffectKind.of("sparkles"))
    }

    @Test
    fun focusEffectRules() {
        assertEquals(listOf(FocusEffectKind.DIM, FocusEffectKind.SHADOW), FocusEffectKind.entries.filterNot { it.takesColor })
        assertEquals(emptyList<String>(), FocusEffectKind.GLASS.animations)
        assertEquals(AccountSettings.FOCUS_ANIMATIONS, FocusEffectKind.AURORA.animations)
        // Uma animação que o efeito não aceita fica "nenhuma".
        assertEquals(AccountSettings.ANIM_NONE, FocusEffectKind.VIEWFINDER.animationOf(AccountSettings.ANIM_SHINE))
        assertEquals(AccountSettings.ANIM_PULSE, FocusEffectKind.VIEWFINDER.animationOf(AccountSettings.ANIM_PULSE))
        assertTrue(FocusEffectKind.GLASS.alwaysAnimated)
        assertFalse(FocusEffectKind.BORDER.alwaysAnimated)
        // Os tempos de sempre.
        assertEquals(FocusEffectKind.GLASS_PERIOD, FocusEffectKind.GLASS.period(AccountSettings.ANIM_NONE))
        assertEquals(1200, FocusEffectKind.RING.period(AccountSettings.ANIM_PULSE))
        assertEquals(3200, FocusEffectKind.AURORA.period(AccountSettings.ANIM_BREATH))
        assertEquals(4000, FocusEffectKind.AURORA.period(AccountSettings.ANIM_SHINE))
        assertEquals(2600, FocusEffectKind.BORDER.period(AccountSettings.ANIM_SHINE))
    }

    @Test
    fun focusEffectLabels() {
        assertEquals(s.animSpin, FocusEffectKind.AURORA.animationLabel(AccountSettings.ANIM_SHINE, s))
        assertEquals(s.animShine, FocusEffectKind.RING.animationLabel(AccountSettings.ANIM_SHINE, s))
        assertEquals(s.animNone, FocusEffectKind.RING.animationLabel(AccountSettings.ANIM_NONE, s))
        // Cada efeito com o seu nome (dez nomes diferentes).
        assertEquals(10, FocusEffectKind.entries.map { it.label(s) }.toSet().size)
    }

    @Test
    fun builtinVideos() {
        // Os ids ficam guardados nas definições da conta: nunca mudam.
        assertEquals(listOf("earth", "night", "aurora", "peak", "clouds", "fog"), VideoWallpapers.ALL.map { it.id })
        assertEquals(6, VideoWallpapers.ALL.map { it.title(s) }.toSet().size)
        assertEquals("fog", VideoWallpapers.byId("fog")?.id)
        assertNull(VideoWallpapers.byId("nebula"))
        assertTrue(VideoWallpapers.isFile("/storage/1234/v.mp4"))
        assertFalse(VideoWallpapers.isFile("clouds"))
        // A Terra: sem o título do início nem o logótipo do fim; um ficheiro da box com o mesmo nome vê-se inteiro.
        assertEquals(6_000_000L to 66_000_000L, VideoWallpapers.clipOf(java.io.File("/data/files/wallpaper_videos/earth.webm")))
        assertEquals(0L to 28_000_000L, VideoWallpapers.clipOf(java.io.File("/data/files/wallpaper_videos/clouds.webm")))
        assertEquals(0L to 0L, VideoWallpapers.clipOf(java.io.File("/storage/Movies/earth.webm")))
        assertEquals(0L to 0L, VideoWallpapers.clipOf(java.io.File("/data/files/wallpaper_videos/fog.webm")))
        assertEquals(1.13f, VideoWallpapers.zoomOf(java.io.File("/data/files/wallpaper_videos/earth.webm")))
        assertEquals(1f, VideoWallpapers.zoomOf(java.io.File("/storage/Movies/earth.webm")))
        // O endereço do Commons: o hash do nome (com _) e % na vírgula e nos parênteses, como os links do Commons.
        assertEquals(
            "https://upload.wikimedia.org/wikipedia/commons/transcoded/a/aa/Lenticular_cloud_over_Longs_Peak%2C_Colorado_%28time_lapse%29.ogv/" +
                "Lenticular_cloud_over_Longs_Peak%2C_Colorado_%28time_lapse%29.ogv.1080p.vp9.webm",
            VideoWallpapers.videoUrl(VideoWallpapers.byId("peak")!!),
        )
    }

    @Test
    fun videoLinks() {
        // Um endereço web é um vídeo de um link (cada TV descarrega-o); um caminho ou um id não.
        assertTrue(VideoWallpapers.isLink("https://example.com/v.mp4"))
        assertTrue(VideoWallpapers.isLink("HTTP://example.com/v.mp4"))
        assertFalse(VideoWallpapers.isLink("/storage/1234/v.mp4"))
        assertFalse(VideoWallpapers.isLink("clouds"))
        assertFalse(VideoWallpapers.isFile("https://example.com/v.mp4"))
        // O que se escreve: espaços à volta saem, sem https:// junta-se; sem servidor (ou outro protocolo) não é um endereço.
        assertEquals("https://example.com/a/b.webm", VideoWallpapers.cleanLink("  https://example.com/a/b.webm \n"))
        assertEquals("https://example.com/v.mp4", VideoWallpapers.cleanLink("example.com/v.mp4"))
        assertNull(VideoWallpapers.cleanLink("holiday video"))
        assertNull(VideoWallpapers.cleanLink("https://"))
        assertNull(VideoWallpapers.cleanLink("ftp://example.com/v.mp4"))
        // O nome nas Definições: o do ficheiro, sem %; sem ficheiro, o servidor.
        assertEquals("my holiday.mp4", VideoWallpapers.linkName("https://example.com/videos/my%20holiday.mp4"))
        assertEquals("example.com", VideoWallpapers.linkName("https://example.com/"))
        assertEquals("v.mp4", linkWallpaperName("https://example.com/v.mp4"))
    }

    private fun linkWallpaperName(link: String) = cc.slokker.goatlauncher.ui.settings.wallpaperName(
        cc.slokker.goatlauncher.data.Wallpaper(cc.slokker.goatlauncher.data.Wallpaper.TYPE_VIDEO, link), s,
    )

    @Test
    fun themesAreDetectedAndAnyChangeMakesThemCustom() {
        for (theme in Themes.ALL) {
            val themed = theme.apply(AccountSettings(clock24h = false, idleMinutes = 10))
            assertEquals(theme.id, Themes.current(themed)?.id)
            // O que o tema não decide fica como estava.
            assertFalse(themed.clock24h)
            assertEquals(10, themed.idleMinutes)
            assertNull(Themes.current(themed.copy(cardCorners = if (themed.cardCorners == AccountSettings.CORNERS_SQUARE) AccountSettings.CORNERS_ROUND else AccountSettings.CORNERS_SQUARE)))
        }
        assertEquals(5, Themes.ALL.map { it.id }.toSet().size)
    }

    @Test
    fun theAppleTvThemeShowsTheFilmsOfTheWeekWhenThereIsAKey() {
        val films = Wallpaper(Wallpaper.TYPE_TMDB, TmdbFeed.ID)
        val without = Themes.APPLE_TV.apply(AccountSettings())
        assertEquals(HomeStyle.FullAppleTv, HomeStyle.of(without))
        assertEquals(Wallpaper.FREE, without.wallpaper)
        val with = Themes.APPLE_TV.apply(AccountSettings(tmdbKey = SecretText("0123456789abcdef0123456789abcdef")))
        assertEquals(films, with.wallpaper)
        assertEquals("appletv", Themes.current(with)?.id)
        // Pôr a chave depois (as Definições passam o fundo aos filmes) continua a ser o tema.
        assertEquals("appletv", Themes.current(without.copy(tmdbKey = SecretText("k"), wallpaper = films))?.id)
        // Nunca um vídeo: nem ao ligá-lo, nem vindo de outro lado.
        val video = Wallpaper(Wallpaper.TYPE_VIDEO, "earth")
        assertEquals(Wallpaper.FREE, AccountSettings(wallpaper = video).withFullAppleTv().wallpaper)
        assertEquals(Wallpaper.FREE, AccountSettings.fromJson(with.copy(wallpaper = video).toJson()).wallpaper)
        assertEquals(video, AccountSettings.fromJson(AccountSettings(wallpaper = video, layout = AccountSettings.LAYOUT_APPLE_TV).toJson()).wallpaper)
    }
}
