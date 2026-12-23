package cc.slokker.goatlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tirar um conteúdo do "Continuar a ver": fica de fora até se voltar a ver, e o que se guarda. */
class RemovedTitlesTest {
    private val prefs = FakePrefs()
    private var now = 1_000L
    private val removed = RemovedTitles(prefs) { now }

    private fun item(name: String, position: Long = 0, seen: Long = 0, pkg: String = "tv.a") = WatchNextItem(
        id = name.hashCode().toLong(), packageName = pkg, title = name, episodeTitle = null, season = null, episode = null, imageUri = null,
        aspectRatio = 1f, positionMs = position, durationMs = 9_000, type = WatchNextItem.TYPE_CONTINUE, lastEngagement = seen, intentUri = "x://$name",
    )

    private fun shown(vararg items: WatchNextItem): List<String> {
        val all = items.toList()
        removed.check(all)
        return all.without(removed.titles.value).map { it.title }
    }

    @Test
    fun aRemovedTitleStaysOutUntilItIsPlayedAgain() {
        removed.remove(item("Film", position = 500, seen = 900))
        assertEquals(listOf("Series"), shown(item("Film", position = 500, seen = 900), item("Series")))
        // A app publicou tudo outra vez com a hora de agora, no mesmo ponto: ninguém viu nada.
        assertEquals(emptyList<String>(), shown(item("Film", position = 500, seen = 5_000)))
        // Voltou-se a ver: o ponto é outro.
        assertEquals(listOf("Film"), shown(item("Film", position = 700, seen = 6_000)))
        // E já não está tirado, mesmo que se volte ao mesmo ponto.
        assertEquals(listOf("Film"), shown(item("Film", position = 500, seen = 7_000)))
    }

    @Test
    fun aChannelHasNoPositionSoItsTimeCounts() {
        removed.remove(item("News", seen = 900))
        assertEquals(emptyList<String>(), shown(item("News", seen = 900)))
        // Deixou de ser o último canal: já não diz quando se viu.
        assertEquals(emptyList<String>(), shown(item("News")))
        assertEquals(listOf("News"), shown(item("News", seen = 1_001)))
        // Tornou a não ser o último: continua à vista (fica gravado que se voltou a ver).
        assertEquals(listOf("News"), shown(item("News")))
    }

    @Test
    fun theSameTitleInAnotherAppIsNotTheSame() {
        removed.remove(item("Film", pkg = "tv.a"))
        assertEquals(listOf("Film"), shown(item("Film", pkg = "tv.b")))
    }

    @Test
    fun itIsKeptAfterARestartWithoutNamesOrLinks() {
        val film = item("Film", position = 500)
        removed.remove(film)
        assertEquals(mapOf(film.contentId to RemovedTitle(1_000, 500)), RemovedTitles(prefs).titles.value)
        assertFalse(prefs.values.toString().contains("Film"))
        // Um valor que não se leia não estraga os outros.
        prefs.values["zz"] = "1"
        prefs.values["other"] = 3
        assertEquals(setOf(film.contentId), RemovedTitles(prefs).titles.value.keys)
        shown(item("Film", position = 501))
        assertTrue(RemovedTitles(prefs).titles.value.isEmpty())
    }

    @Test
    fun onlyTheLastOnesAreKept() {
        repeat(RemovedTitles.MAX + 20) {
            now = it.toLong()
            removed.remove(item("t$it"))
        }
        val kept = RemovedTitles(prefs).titles.value
        assertEquals(RemovedTitles.MAX, kept.size)
        assertEquals(20L, kept.values.minOf { it.at })
    }
}
