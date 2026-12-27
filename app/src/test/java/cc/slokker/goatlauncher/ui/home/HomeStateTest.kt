package cc.slokker.goatlauncher.ui.home

import androidx.compose.ui.graphics.Color
import cc.slokker.goatlauncher.data.LauncherApp
import cc.slokker.goatlauncher.data.WatchNextItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** O que está por cima do Início e para onde o foco volta; a tabela das teclas do Início. */
class HomeStateTest {
    private fun app(pkg: String) = LauncherApp(pkg, pkg, null, null, Color.Black, null)
    private val a = app("a")
    private val b = app("b")

    @Test
    fun closingTheMenuFocusesItsApp() {
        val s = HomeState("b")
        s.open(Overlay.Menu(a))
        assertEquals(a, s.menu)
        val before = s.focusRequest
        s.closeMenu()
        assertNull(s.menu)
        assertNull(s.overlay)
        assertEquals("a", s.targetPkg)
        assertEquals(before + 1, s.focusRequest)
    }

    @Test
    fun theMenuOpenedByTheRightCodeKeepsTheFocus() {
        // Pressão longa com as definições protegidas: o código, e o código certo abre o menu antes de o código fechar.
        val s = HomeState("a")
        s.open(Overlay.Pin)
        s.open(Overlay.Menu(a))
        val before = s.focusRequest
        s.close(Overlay.Pin, onSettings = false) { "x" }
        assertEquals(before, s.focusRequest)
        assertEquals(a, s.menu)
    }

    @Test
    fun aCancelledCodeGivesTheFocusBackToTheLastApp() {
        val s = HomeState(null)
        s.focusedPkg = "b"
        s.open(Overlay.Pin)
        s.close(Overlay.Pin, onSettings = false) { "first" }
        assertEquals("b", s.targetPkg)
        // Sem app com foco ainda: o último favorito.
        val t = HomeState(null)
        t.open(Overlay.Pin)
        t.close(Overlay.Pin, onSettings = false) { "first" }
        assertEquals("first", t.targetPkg)
    }

    @Test
    fun aCodeOverTheSettingsGivesTheFocusBackToTheSettings() {
        val s = HomeState("a")
        s.open(Overlay.Pin)
        val request = s.focusRequest
        s.close(Overlay.Pin, onSettings = true)
        assertEquals(1, s.settingsRefocus)
        assertEquals(request, s.focusRequest)
    }

    @Test
    fun theLockFromTheMenu() {
        // Menu → "Bloquear com código": o menu fecha (foco ao banner) e o código abre; cancelado, o foco volta à app.
        val s = HomeState("a")
        s.open(Overlay.Menu(a))
        s.closeMenu()
        s.open(Overlay.Pin)
        s.close(Overlay.Pin) { null }
        assertEquals("a", s.targetPkg)
        assertNull(s.overlay)
    }

    private fun title(name: String) = WatchNextItem(
        id = name.hashCode().toLong(), packageName = "a", title = name, episodeTitle = null, season = null, episode = null, imageUri = null,
        aspectRatio = 1f, positionMs = 0, durationMs = 0, type = 0, lastEngagement = 0, intentUri = null,
    )

    @Test
    fun closingATitlesMenuGivesTheFocusBackToTheSection() {
        val s = HomeState("b")
        val film = title("Film")
        s.open(Overlay.Title(film, MenuAnchor(null)))
        assertEquals(film, s.titleMenu?.item)
        assertTrue(s.menuOpen)
        assertNull(s.menu)
        val apps = s.focusRequest
        s.closeMenu()
        assertFalse(s.menuOpen)
        assertEquals(1, s.sectionRequest)
        // Não é o banner da app que fica com o foco.
        assertEquals(apps, s.focusRequest)
        assertNull(s.removedTitle)
        assertEquals(0, s.returnCard)
    }

    @Test
    fun afterRemovingATitleTheFocusStaysInItsPlace() {
        val s = HomeState("b")
        val film = title("Film")
        s.open(Overlay.Title(film, MenuAnchor(null)))
        s.closeRemoved(film.id, 3)
        assertFalse(s.menuOpen)
        assertEquals(1, s.sectionRequest)
        assertEquals(film.id, s.removedTitle)
        assertEquals(3, s.returnCard)
        s.returned()
        assertNull(s.removedTitle)
        assertEquals(0, s.returnCard)
    }

    @Test
    fun theHomeButtonClosesATitlesMenuWithoutAskingForTheFocus() {
        val s = HomeState("b")
        s.open(Overlay.Title(title("Film"), MenuAnchor(null)))
        s.dismissForHome()
        assertFalse(s.menuOpen)
        assertEquals(0, s.sectionRequest)
    }

    @Test
    fun theHeroGoesBackToTheStartWhenSomethingElseWasWatched() {
        val list = listOf("A", "B", "C").map(::title)
        val pick = ShelfPick.of(list, 2)
        assertEquals(2, pick.indexIn(list))
        // Viu-se o C: passou para o princípio, e o destaque vai com ele.
        assertEquals(0, pick.indexIn(listOf("C", "A", "B").map(::title)))
        // Tirou-se o último: fica o que passou a ser o último. Outra lista, ou nenhuma: o princípio.
        assertEquals(1, pick.indexIn(list.dropLast(1)))
        assertEquals(0, pick.indexIn(listOf(title("Z"))))
        assertEquals(0, pick.indexIn(emptyList()))
        assertEquals(0, ShelfPick.Start.indexIn(list))
    }

    @Test
    fun steppingThroughTheHero() {
        assertEquals(1, ShelfPick.step(0, 3, by = 1, wrap = false))
        assertEquals(2, ShelfPick.step(2, 3, by = 1, wrap = false))
        assertEquals(0, ShelfPick.step(0, 3, by = -1, wrap = false))
        // Os últimos canais dão a volta.
        assertEquals(0, ShelfPick.step(2, 3, by = 1, wrap = true))
        assertEquals(2, ShelfPick.step(0, 3, by = -1, wrap = true))
        assertEquals(0, ShelfPick.step(0, 0, by = 1, wrap = true))
    }

    @Test
    fun dialogsAreSeparateWindows() {
        val s = HomeState("a")
        s.open(Overlay.Menu(a))
        s.closeMenu()
        s.open(Overlay.Rename(a))
        assertTrue(s.dialogOpen)
        assertEquals(a, s.renaming)
        val request = s.focusRequest
        // A janela do Início volta a ter o foco onde estava: nada a pedir.
        s.close(Overlay.Rename(a))
        assertFalse(s.dialogOpen)
        assertEquals(request, s.focusRequest)
        s.open(Overlay.Icon(b))
        assertEquals(b, s.choosingIcon)
        assertTrue(s.dialogOpen)
        s.dismissForHome()
        assertNull(s.choosingIcon)
        // Fechar o que já não está aberto não faz nada.
        s.close(Overlay.Icon(b))
        assertEquals(request, s.focusRequest)
    }

    @Test
    fun theCodeHoldsTheFocusWhileTheViewModelShowsIt() {
        var shown = false
        val s = HomeState("a") { shown }
        assertFalse(s.holdsFocus)
        shown = true
        assertTrue(s.holdsFocus)
    }

    @Test
    fun theOkThatEndsAMoveDoesNotOpenTheApp() {
        val s = HomeState("a")
        assertFalse(s.endMove(1_000))
        s.startMove("a")
        assertEquals("a", s.moving)
        assertTrue(s.endMove(10_000))
        assertNull(s.moving)
        assertFalse(s.clickOpensApp(10_000 + HomeState.MOVE_CLICK_GUARD_MS))
        assertTrue(s.clickOpensApp(10_001 + HomeState.MOVE_CLICK_GUARD_MS))
    }

    @Test
    fun theNeighbourTakesTheFocusWhenAnAppLeavesTheRow() {
        val row = listOf("a", "b", "c")
        assertEquals("b", HomeState.neighbour(row, "a"))
        assertEquals("c", HomeState.neighbour(row, "b"))
        assertEquals("b", HomeState.neighbour(row, "c"))
        assertNull(HomeState.neighbour(listOf("a"), "a"))
    }

    // ---- Teclas ----

    private val home = HomeKeyContext(moving = false, pinOpen = false, menuOpen = false, onApps = false, onSettings = false, appleTv = false, scrolled = false)

    private fun both(key: HomeKey, c: HomeKeyContext) = homeKey(key, down = true, up = false, c) to homeKey(key, down = false, up = true, c)

    @Test
    fun keysOutsideTheOpenSettingsPullTheFocusIntoThem() {
        val lost = home.copy(onSettings = true, settingsFocused = false)
        for (key in listOf(HomeKey.Left, HomeKey.Right, HomeKey.Up, HomeKey.Down, HomeKey.Ok)) {
            assertEquals(key.name, HomeAction.FocusSettings to HomeAction.Swallow, both(key, lost))
            assertEquals(key.name, HomeAction.Pass to HomeAction.Pass, both(key, lost.copy(settingsFocused = true)))
            // O código por cima das Definições tem o foco dele.
            assertEquals(key.name, HomeAction.Pass to HomeAction.Pass, both(key, lost.copy(pinOpen = true)))
            // Fora das Definições não há nada a puxar.
            assertEquals(key.name, HomeAction.Pass to HomeAction.Pass, both(key, lost.copy(onSettings = false)))
        }
        assertEquals(HomeAction.Pass to HomeAction.Pass, both(HomeKey.Back, lost))
        assertEquals(HomeAction.Pass to HomeAction.Pass, both(HomeKey.Other, lost))
    }

    @Test
    fun movingOnHomeOnlyLeftAndRightInsideTheFavorites() {
        val c = home.copy(moving = true, movingIndex = 0, appCount = 8)
        assertEquals(HomeAction.Move(1, allowed = true), homeKey(HomeKey.Right, true, false, c))
        assertEquals(HomeAction.Move(-1, allowed = false), homeKey(HomeKey.Left, true, false, c))
        assertEquals(HomeAction.Move(APPS_COLUMNS, allowed = false), homeKey(HomeKey.Down, true, false, c))
        // A quinta não passa para lá dos favoritos.
        assertEquals(HomeAction.Move(1, allowed = false), homeKey(HomeKey.Right, true, false, c.copy(movingIndex = FavoriteCount - 1)))
        // Com seis favoritos, a quinta app ainda anda para a direita.
        assertEquals(HomeAction.Move(1, allowed = true), homeKey(HomeKey.Right, true, false, c.copy(movingIndex = 4, favorites = 6)))
        // ↑ ↓ entre a linha dos favoritos e a primeira de baixo: a app por cima ou por baixo, mesmo com outro número por linha.
        for (n in 4..6) for (m in 4..6) {
            assertEquals(n, rowMove(0, up = false, n, m))
            assertEquals(n + m - 1, n - 1 + rowMove(n - 1, up = false, n, m))
            assertEquals(0, n + rowMove(n, up = true, n, m))
            assertEquals(n - 1, n + m - 1 + rowMove(n + m - 1, up = true, n, m))
            assertEquals(m, rowMove(n + 1, up = false, n, m))
            assertEquals(-m, rowMove(n + m, up = true, n, m))
        }
        // Nas Apps e na Apple TV anda-se pela lista toda, também ↑ ↓.
        assertEquals(HomeAction.Move(-APPS_COLUMNS, allowed = true), homeKey(HomeKey.Up, true, false, c.copy(onApps = true)))
        assertEquals(HomeAction.Move(-1, allowed = true), homeKey(HomeKey.Left, true, false, c.copy(appleTv = true)))
        // A outra metade da tecla fica aqui.
        assertEquals(HomeAction.Swallow, homeKey(HomeKey.Right, false, true, c))
    }

    @Test
    fun inArabicTheNextAppIsOnTheLeft() {
        val c = home.copy(moving = true, movingIndex = 0, appCount = 8, rtl = true)
        assertEquals(HomeAction.Move(1, allowed = true), homeKey(HomeKey.Left, true, false, c))
        assertEquals(HomeAction.Move(-1, allowed = false), homeKey(HomeKey.Right, true, false, c))
        assertEquals(HomeAction.Move(APPS_COLUMNS, allowed = true), homeKey(HomeKey.Down, true, false, c.copy(onApps = true)))
    }

    @Test
    fun okOrBackEndsTheMoveWhenReleased() {
        val c = home.copy(moving = true)
        assertEquals(HomeAction.Swallow to HomeAction.EndMove, both(HomeKey.Ok, c))
        assertEquals(HomeAction.Swallow to HomeAction.EndMove, both(HomeKey.Back, c))
        assertEquals(HomeAction.Pass to HomeAction.Pass, both(HomeKey.Other, c))
    }

    @Test
    fun backClosesWhatIsOnTop() {
        assertEquals(HomeAction.Swallow to HomeAction.CancelPin, both(HomeKey.Back, home.copy(pinOpen = true, menuOpen = true)))
        assertEquals(HomeAction.Swallow to HomeAction.CloseMenu, both(HomeKey.Back, home.copy(menuOpen = true)))
        // As Definições tratam o seu Voltar.
        assertEquals(HomeAction.Pass to HomeAction.Pass, both(HomeKey.Back, home.copy(onSettings = true)))
        // O código fica por cima das Definições.
        assertEquals(HomeAction.Swallow to HomeAction.CancelPin, both(HomeKey.Back, home.copy(onSettings = true, pinOpen = true)))
    }

    @Test
    fun backNeverLeavesTheHomeScreen() {
        assertEquals(HomeAction.Swallow to HomeAction.Swallow, both(HomeKey.Back, home))
        assertEquals(HomeAction.Swallow to HomeAction.BackToHome, both(HomeKey.Back, home.copy(onApps = true)))
        assertEquals(HomeAction.Swallow to HomeAction.BackToDock, both(HomeKey.Back, home.copy(appleTv = true, scrolled = true)))
        assertEquals(HomeAction.Swallow to HomeAction.Swallow, both(HomeKey.Back, home.copy(appleTv = true)))
        // A página do filme fecha-se; um menu ou o código por cima dela, primeiro.
        val film = home.copy(appleTv = true, filmOpen = true)
        assertEquals(HomeAction.Swallow to HomeAction.CloseFilm, both(HomeKey.Back, film))
        assertEquals(HomeAction.Swallow to HomeAction.CancelPin, both(HomeKey.Back, film.copy(pinOpen = true)))
    }

    @Test
    fun otherKeysGoToWhatHasTheFocus() {
        for (key in listOf(HomeKey.Left, HomeKey.Right, HomeKey.Up, HomeKey.Down, HomeKey.Ok, HomeKey.Other)) {
            assertEquals(key.name, HomeAction.Pass to HomeAction.Pass, both(key, home.copy(menuOpen = true, pinOpen = true)))
        }
    }
}
