package cc.slokker.goatlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Quando se viu cada vídeo do YouTube, que só diz a ordem deles e o ponto em que cada um ficou. */
class YouTubeHistoryTest {
    private val now = 1_800_000_000_000L

    private fun order(seen: Map<Long, YouTubeHistory.Seen>) = seen.entries.sortedByDescending { it.value.at }.map { it.key }

    @Test
    fun theFirstReadingPutsThemBehindEverythingElseInYouTubesOrder() {
        val seen = YouTubeHistory.seen(listOf(1L to 10L, 2L to 20L, 3L to 30L), known = null, now = now)
        assertEquals(listOf(1L, 2L, 3L), order(seen))
        assertTrue(seen.values.all { it.at in 1..10 })
    }

    @Test
    fun aVideoAtTheSamePointKeepsItsTimeAndANewOneWasWatchedNow() {
        val known = mapOf(1L to YouTubeHistory.Seen(10, now - 5_000), 2L to YouTubeHistory.Seen(20, now - 9_000))
        val seen = YouTubeHistory.seen(listOf(7L to 70L, 1L to 10L, 2L to 20L), known, now)
        assertEquals(YouTubeHistory.Seen(70, now), seen[7L])
        assertEquals(now - 5_000, seen[1L]?.at)
        assertEquals(now - 9_000, seen[2L]?.at)
    }

    @Test
    fun aVideoThatWentOnWasWatchedNow() {
        val known = mapOf(1L to YouTubeHistory.Seen(10, now - 5_000), 2L to YouTubeHistory.Seen(20, now - 9_000))
        val seen = YouTubeHistory.seen(listOf(2L to 25L, 1L to 10L), known, now)
        assertEquals(YouTubeHistory.Seen(25, now), seen[2L])
        assertEquals(now - 5_000, seen[1L]?.at)
    }

    @Test
    fun theOrderIsAlwaysYouTubes() {
        // Dois novos de uma vez, e um antigo que voltou ao princípio sem avançar.
        val known = mapOf(1L to YouTubeHistory.Seen(10, now - 9_000), 2L to YouTubeHistory.Seen(20, now - 5_000))
        val videos = listOf(8L to 80L, 9L to 90L, 1L to 10L, 2L to 20L)
        assertEquals(videos.map { it.first }, order(YouTubeHistory.seen(videos, known, now)))
    }

    @Test
    fun whatIsKeptReadsBackTheSame() {
        val seen = mapOf(1L to YouTubeHistory.Seen(10, now), 2L to YouTubeHistory.Seen(20, now - 1))
        assertEquals(seen, YouTubeHistory.parse(YouTubeHistory.format(seen)))
        assertEquals(emptyMap<Long, YouTubeHistory.Seen>(), YouTubeHistory.parse("nonsense\n1 2"))
        // Não cresce para sempre: ficam os 100 mais recentes.
        val many = (1L..150L).associateWith { YouTubeHistory.Seen(it, it) }
        assertEquals((51L..150L).toSet(), YouTubeHistory.parse(YouTubeHistory.format(many)).keys)
    }
}
