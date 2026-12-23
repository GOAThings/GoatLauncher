package cc.slokker.goatlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Os links do YouTube que o telemóvel manda para a TV (RemoteCommands): a app e o endereço que ela abre. */
class YouTubeLinksTest {
    private val tizenTube = "io.gh.reisxd.tizentube.cobalt"
    private val official = "com.google.android.youtube.tv"
    private val smartTube = "com.teamsmart.videomanager.tv"

    /** As apps instaladas; as de [siteOnly] só abrem www.youtube.com. */
    private fun pick(url: String, vararg installed: String, siteOnly: Set<String> = emptySet()) =
        YouTubeLinks.pick(url) { app, link -> app in installed && (app !in siteOnly || link.startsWith("https://www.youtube.com/watch?")) }

    @Test
    fun tizenTubeComesFirstWhenItIsInstalled() {
        val link = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        assertEquals(tizenTube to link, pick(link, official, tizenTube, smartTube))
        assertEquals(official to link, pick(link, smartTube, official))
        assertEquals(smartTube to link, pick(link, smartTube))
        assertNull(pick(link))
    }

    @Test
    fun aSharedLinkBecomesTheVideoForAnAppThatOnlyKnowsTheSite() {
        fun site(url: String) = pick(url, official, tizenTube, siteOnly = setOf(tizenTube))
        val video = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        assertEquals(tizenTube to video, site("https://youtu.be/dQw4w9WgXcQ?si=abcdef"))
        assertEquals(tizenTube to "$video&t=90", site("https://youtu.be/dQw4w9WgXcQ?t=90"))
        assertEquals(tizenTube to video, site("https://youtube.com/shorts/dQw4w9WgXcQ?feature=share"))
        assertEquals(tizenTube to video, site("https://www.youtube.com/live/dQw4w9WgXcQ"))
        assertEquals(tizenTube to "$video&list=PL123", site("https://m.youtube.com/watch?v=dQw4w9WgXcQ&list=PL123&index=2"))
        // Quem conhece o link partilhado recebe-o tal como veio.
        assertEquals(official to "https://youtu.be/dQw4w9WgXcQ?si=abcdef", pick("https://youtu.be/dQw4w9WgXcQ?si=abcdef", official))
        // Um canal não é um vídeo: abre na primeira que o aceite.
        assertEquals(official to "https://www.youtube.com/@canal", site("https://www.youtube.com/@canal"))
    }

    @Test
    fun otherLinksAreNotForTheYouTubeApps() {
        val everything = YouTubeLinks.APPS.toTypedArray()
        assertNull(pick("https://example.com/watch?v=dQw4w9WgXcQ", *everything))
        assertNull(pick("https://notyoutube.com/watch?v=dQw4w9WgXcQ", *everything))
        assertNull(pick("not a link", *everything))
    }
}
