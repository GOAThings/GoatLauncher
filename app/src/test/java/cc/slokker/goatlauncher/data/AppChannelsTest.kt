package cc.slokker.goatlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AppChannelsTest {
    private fun item(id: Long, pkg: String, intent: String = "u$id") = WatchNextItem(
        id = id, packageName = pkg, title = "t$id", episodeTitle = null, season = null, episode = null, imageUri = null,
        aspectRatio = 1f, positionMs = 0, durationMs = 0, type = WatchNextItem.TYPE_RECOMMENDED, lastEngagement = 0,
        intentUri = intent,
    )

    @Test
    fun soEnchemAsAppsSemWatchNext() {
        val watchNext = mapOf("a" to listOf(item(1, "a")))
        val previews = listOf(item(10, "a"), item(11, "b"), item(12, "b"))
        val all = WatchNextRows.withChannels(watchNext, previews)
        // "a" tem Watch Next: fica só com ele. "b" fica com os programas dos canais, pela ordem da app.
        assertEquals(listOf(1L), all.getValue("a").map { it.id })
        assertEquals(listOf("t11", "t12"), all.getValue("b").map { it.title })
    }

    @Test
    fun theChannelRowsKeepTheirIdWhenTheAppPublishesThemAgain() {
        // As apps apagam a fila e publicam-na outra vez: os ids do sistema mudam, o do conteúdo não.
        val before = WatchNextRows.withChannels(emptyMap(), listOf(item(1, "b", "x"), item(2, "b", "y"))).getValue("b")
        val after = WatchNextRows.withChannels(emptyMap(), listOf(item(7, "b", "x"), item(8, "b", "y"))).getValue("b")
        assertEquals(before.map { it.id }, after.map { it.id })
        assertEquals(2, before.map { it.id }.distinct().size)
        // E ficam longe dos ids do Watch Next, que contam a partir de 1 noutra tabela.
        assertTrue(before.all { it.id > 1L shl 40 })
    }

    private val goat = "cc.slokker.itv"

    private fun channel(id: Long, name: String, live: String? = null, end: Long = 0, seen: Long = 0) = item(id, goat, "itv://play?channel=$name").copy(
        title = name, isChannel = true, airing = live, airEnd = end, lastEngagement = seen,
        type = if (seen > 0) WatchNextItem.TYPE_CONTINUE else WatchNextItem.TYPE_RECOMMENDED,
    )

    @Test
    fun oneListForAllAppsTheNewestFirst() {
        fun seen(id: Long, pkg: String, at: Long) = item(id, pkg).copy(type = WatchNextItem.TYPE_CONTINUE, lastEngagement = at)
        val watchNext = mapOf(
            "a" to listOf(seen(1, "a", 300), seen(2, "a", 100)),
            "b" to listOf(seen(3, "b", 200), item(4, "b")),
            "hidden" to listOf(seen(5, "hidden", 900)),
            goat to listOf(channel(6, "News", seen = 250), channel(7, "Sport").copy(type = WatchNextItem.TYPE_CONTINUE)),
        )
        // Sem as recomendações ("b"), sem as apps escondidas do Início e, do GoatTV, só o último canal.
        assertEquals(listOf(1L, 6L, 3L, 2L), WatchNextRows.ofAllApps(watchNext, setOf("a", "b", goat)).map { it.id })
        assertEquals(emptyList<WatchNextItem>(), WatchNextRows.ofAllApps(emptyMap(), setOf("a")))
    }

    @Test
    fun aListOfLastChannelsIsOnlyChannelsAlreadySeen() {
        val a = channel(1, "News", seen = 5)
        val b = channel(2, "Sport", seen = 4)
        assertTrue(listOf(a, b).areLastChannels)
        // Um só canal não é uma lista; com um filme ou uma recomendação pelo meio também não.
        assertFalse(listOf(a).areLastChannels)
        assertFalse(listOf(a, b, item(3, goat)).areLastChannels)
        assertFalse(listOf(a, channel(4, "Films")).areLastChannels)
    }

    @Test
    fun goatTvShowsItsLastChannelsAfterTheOneInWatchNext() {
        val watchNext = mapOf(goat to listOf(channel(1, "News", "Bulletin", end = 900, seen = 500)))
        // A fila do GoatTV começa pelo mesmo canal; um programa sem horas não se mostra (podia já ter acabado).
        val row = listOf(channel(1, "News", "Bulletin"), channel(2, "Sport", "Cycling", end = 800), channel(3, "Films", "Old programme"))
        val all = WatchNextRows.withChannels(watchNext, row).getValue(goat)
        assertEquals(listOf("News", "Sport", "Films"), all.map { it.title })
        assertEquals(listOf("Bulletin", "Cycling", null), all.map { it.airing })
        // São canais já vistos, não recomendações.
        assertTrue(all.all { it.type == WatchNextItem.TYPE_CONTINUE })
        assertEquals(500L, all.first().lastEngagement)
    }

    @Test
    fun aGoatTvChannelIsTheSameCardWhetherItIsTheLastOneOrNot() {
        val sport = channel(2, "Sport")
        val before = WatchNextRows.withChannels(mapOf(goat to listOf(channel(1, "News", seen = 5))), listOf(channel(1, "News"), sport)).getValue(goat)
        // Viu-se o Sport: passa a ser ele no Watch Next (com o id que era do News), e o News desce.
        val after = WatchNextRows.withChannels(mapOf(goat to listOf(channel(1, "Sport", seen = 9))), listOf(channel(8, "Sport"), channel(9, "News"))).getValue(goat)
        assertEquals(listOf("Sport", "News"), after.map { it.title })
        assertEquals(before.map { it.id }.reversed(), after.map { it.id })
    }

    @Test
    fun goatTvWithoutAWatchNextEntryStillShowsItsChannels() {
        val all = WatchNextRows.withChannels(emptyMap(), listOf(channel(4, "Sport"), channel(5, "Films"))).getValue(goat)
        assertEquals(listOf("Sport", "Films"), all.map { it.title })
        assertTrue(all.all { it.type == WatchNextItem.TYPE_CONTINUE })
    }

    @Test
    fun semCanaisFicaOWatchNextTalComoEra() {
        val watchNext = mapOf("a" to listOf(item(1, "a")))
        assertSame(watchNext, WatchNextRows.withChannels(watchNext, emptyList()))
    }

    @Test
    fun repetidosSaemENaoPassamDoMaximoPorApp() {
        // O mesmo programa em dois canais da app aparece uma vez.
        val previews = listOf(item(1, "b", "x"), item(2, "b", "x")) + (3L..100L).map { item(it, "b") }
        val b = WatchNextRows.withChannels(emptyMap(), previews).getValue("b")
        assertEquals(WatchNextRows.MAX_PER_APP, b.size)
        assertEquals(1, b.count { it.intentUri == "x" })
    }
}
