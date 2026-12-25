package cc.slokker.goatlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Como se abre um filme em cada app. */
class MovieAppsTest {
    private val matrix = Film(
        603, "The Matrix", "https://image/matrix.jpg", "1999", imdb = "tt0133093",
        services = mapOf("NETFLIX" to "20557937", "DISNEY" to "entity-0f9b", "PRIME_VIDEO" to "amzn1.dv.gti.f0b6", "APPLE_TV" to "umc.cmc.1abc"),
    )
    private val unknown = Film(7, "A & B: Part 1", "https://image/ab.jpg")

    @Test
    fun theNumberOfAMovieOnAnAioStreamsServer() {
        // a1, "filme" e "id do IMDb", "do tipo filme", 133093 em 6 bytes, sem temporada nem episódio.
        assertEquals("a111010000000207e5ffffffff000000", aioStreamsId("tt0133093"))
        assertEquals("a11101000001e84800ffffffff000000", aioStreamsId("tt32000000"))
        assertNull(aioStreamsId("nm0000206"))
        assertNull(aioStreamsId("tt"))
        assertNull(aioStreamsId("tt0"))
    }

    @Test
    fun everyAppGetsItsOwnLink() {
        fun link(app: MovieApp, film: Film = matrix) = app.link(film, null)?.uri
        assertEquals("nuvio://movie/tt0133093", link(MovieApp.NUVIO))
        assertEquals("nuvio://tmdb/movie/7", link(MovieApp.NUVIO, unknown))
        assertEquals("aiostreams://item/a111010000000207e5ffffffff000000", link(MovieApp.AIOSTREAMS))
        assertEquals("aiostreams://search?q=A%20%26%20B%3A%20Part%201", link(MovieApp.AIOSTREAMS, unknown))
        assertEquals("stremio:///detail/movie/tt0133093/tt0133093", link(MovieApp.STREMIO))
        assertEquals("stremio:///search?search=A%20%26%20B%3A%20Part%201", link(MovieApp.STREMIO, unknown))
        assertEquals("https://www.netflix.com/title/20557937", link(MovieApp.NETFLIX))
        assertEquals("https://www.netflix.com/search?q=A%20%26%20B%3A%20Part%201", link(MovieApp.NETFLIX, unknown))
        // Os outros serviços abrem-se pela página do filme no site deles; sem o número, só a app.
        assertEquals("https://www.disneyplus.com/browse/entity-0f9b", link(MovieApp.DISNEY))
        assertEquals("https://app.primevideo.com/detail?gti=amzn1.dv.gti.f0b6", link(MovieApp.PRIME_VIDEO))
        assertEquals("https://tv.apple.com/movie/umc.cmc.1abc", link(MovieApp.APPLE_TV))
        assertNull(MovieApp.DISNEY.link(unknown, null))
        for (app in MovieApp.entries) assertEquals(app, MovieApp.of(app.pkg))
        assertNull(MovieApp.of("com.example"))
    }

    @Test
    fun realFinNeedsTheServerItsOwnCardsName() {
        val card = "intent:#Intent;component=dev.realjf.tv/.MainActivity;S.profile=4df6-11;S.play=a111010000000207e5ffffffff000000;end"
        val server = RealFinServer.of(card)!!
        assertEquals(RealFinServer("4df6-11"), server)
        assertEquals(
            MovieLink(extras = mapOf("profile" to "4df6-11", "play" to "a111010000000207e5ffffffff000000")),
            MovieApp.REALFIN.link(matrix, server),
        )
        // Sem servidor, ou sem o id do IMDb, não há como: abre-se só a app.
        assertNull(MovieApp.REALFIN.link(matrix, null))
        assertNull(MovieApp.REALFIN.link(unknown, server))
        // Num servidor Jellyfin a sério o número do filme não se adivinha.
        assertNull(RealFinServer.of(card.replace("a11101", "c7f3e2")))
        assertNull(RealFinServer.of(card.replace("dev.realjf.tv", "com.example")))
        assertNull(RealFinServer.of(null))
    }
}
