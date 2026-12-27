package cc.slokker.goatlauncher.data

import android.content.ContextWrapper
import android.content.SharedPreferences
import cc.slokker.goatlauncher.data.FilmSource.Companion.withDetails
import com.google.gson.Gson
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** O que o tema Apple TV lê do TMDB sobre os filmes da semana. */
class FilmsTest {
    @Test
    fun aReadThatIsInterruptedIsDoneAgain() = runBlocking {
        val reading = CountDownLatch(1)
        val go = CountDownLatch(1)
        val saved = FakePrefs().apply { values["films"] = Gson().toJson(listOf(Film(1, "Um", "https://image/1.jpg", null))) }
        val slow = object : SharedPreferences by saved {
            override fun getString(key: String, defValue: String?): String? {
                if (key == "films") {
                    reading.countDown()
                    go.await()
                }
                return saved.getString(key, defValue)
            }
        }
        val context = object : ContextWrapper(null) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = slow
        }
        val source = FilmSource(context, OkHttpClient(), "test", key = { null })
        // A foto do fundo mudou a meio: quem pediu desistiu.
        val first = launch(Dispatchers.Default) { source.refresh(null) }
        reading.await()
        first.cancel()
        go.countDown()
        first.join()
        source.refresh(null)
        assertEquals(listOf(1), source.films.value.map { it.id })
    }

    /** Um TMDB a fingir: a lista da semana ([week]) e nada sobre cada filme; [up] = false: sem rede. */
    private class FakeTmdb(var week: List<Int>) {
        var up = true
        var lists = 0
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            if (!up) throw java.io.IOException("sem rede")
            val list = "/trending/" in chain.request().url.encodedPath
            if (list) lists++
            val body = if (!list) "{\"runtime\":90}" else week.joinToString(",", "{\"results\":[", "]}") { "{\"id\":$it,\"title\":\"F$it\",\"backdrop_path\":\"/$it.jpg\"}" }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK").body(body.toResponseBody()).build()
        }.build()
    }

    private val prefs = FakePrefs()
    private var clock = 1_000_000_000L
    private var stored = emptyList<OnlinePhoto>()
    private fun source(tmdb: FakeTmdb) = FilmSource(
        object : ContextWrapper(null) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = prefs
        },
        tmdb.http, "test", key = { "k" }, now = { clock }, onList = { stored = it },
    )

    private fun image(id: Int) = "${TmdbFeed.IMAGE_BASE}/$id.jpg"
    private fun FilmSource.knows(id: Int) = films.value.any { it.backdrop == image(id) }

    @Test
    fun theFilmOnScreenStaysKnownWhenTheWeekNoLongerHasIt() = runBlocking {
        val tmdb = FakeTmdb(listOf(1, 2))
        val source = source(tmdb)
        source.refresh(null)
        assertEquals(FilmSource.REFRESH_MS, source.refresh(image(1)))
        clock += FilmSource.REFRESH_MS + 1
        tmdb.week = listOf(2, 3)
        source.refresh(image(1))
        assertTrue(source.knows(1) && source.knows(3))
        assertNull(source.insteadOf(image(1)))
        // O fundo passa a escolher da lista nova, só dela.
        assertEquals(listOf(image(2), image(3)), stored.map { it.url })
        // Outro processo: continua a saber-se.
        assertTrue(source(tmdb).also { it.refresh(image(1)) }.knows(1))
    }

    @Test
    fun theListTheWallpaperReadIsKnownAtOnceEvenWithoutNetwork() = runBlocking {
        val tmdb = FakeTmdb(listOf(1, 2))
        val source = source(tmdb)
        source.refresh(image(1))
        assertEquals(90, source.films.value.first().minutes)
        tmdb.up = false
        source.listed(listOf(Film(2, "F2", image(2)), Film(3, "F3", image(3))))
        assertTrue(source.knows(1) && source.knows(3))
        // O que já se sabia do 2 não se perde.
        assertEquals(90, source.films.value.first { it.id == 2 }.minutes)
        // Falhou: outra vez daí a um minuto, dois, quatro…
        assertEquals(listOf(1L, 2L, 4L), List(3) { source.refresh(image(3)) / 60_000 })
        tmdb.up = true
        tmdb.week = listOf(2, 3)
        assertEquals(FilmSource.REFRESH_MS, source.refresh(image(3)))
        assertEquals(90, source.films.value.first { it.id == 3 }.minutes)
    }

    @Test
    fun anImageNobodyKnowsIsReplacedByAKnownFilm() = runBlocking {
        val tmdb = FakeTmdb(listOf(1, 2))
        val source = source(tmdb)
        assertNull(source.insteadOf(image(9)))
        source.refresh(image(9))
        val before = tmdb.lists
        stored = emptyList()
        source.refresh(image(9))
        assertEquals(before, tmdb.lists)
        // A seguinte já sai desta lista.
        assertEquals(listOf(image(1), image(2)), stored.map { it.url })
        assertTrue(source.insteadOf(image(9))!!.id in listOf(1, 2))
        // As fotos de outra fonte (o fundo está a mudar) não são com isto.
        assertNull(source.insteadOf("https://upload.wikimedia.org/a.jpg"))
        assertNull(source.insteadOf(null))
    }

    private val list = """{"results":[
        {"id":133701,"title":"Tears of Steel","backdrop_path":"/steel.jpg","release_date":"2012-09-26","vote_average":6.1,"vote_count":250,"overview":" Robots. "},
        {"id":2,"title":"No picture","backdrop_path":null},
        {"id":3,"original_title":"Só original","backdrop_path":"/o.jpg","release_date":"","vote_average":9.9,"vote_count":3}
    ]}"""

    @Test
    fun theListAlreadyTellsTheBasics() {
        val films = FilmSource.parseList(list)
        assertEquals(listOf(133701, 3), films.map { it.id })
        val steel = films.first()
        // O mesmo endereço da foto do fundo: é assim que se sabe de que filme ela é.
        assertEquals(TmdbFeed.parse(list).first().url, steel.backdrop)
        assertEquals("2012", steel.year)
        assertEquals("Robots.", steel.overview)
        assertEquals(6.1f, steel.rating!!, 0.001f)
        // Com três votos a nota não diz nada.
        assertNull(films.last().rating)
        assertNull(films.last().year)
        assertTrue(FilmSource.parseList("<html>").isEmpty())
    }

    @Test
    fun theDetailsBringLogoAndTrailerInTheRightLanguage() {
        val json = """{"runtime":12,"vote_average":6.2,"vote_count":251,"overview":"Robôs.","genres":[{"id":878,"name":"Ficção científica"}],
            "images":{"logos":[{"file_path":"/en.png","iso_639_1":"en","aspect_ratio":3.5},{"file_path":"/pt.svg","iso_639_1":"pt","aspect_ratio":2},{"file_path":"/pt.png","iso_639_1":"pt","aspect_ratio":2.5}]},
            "videos":{"results":[{"site":"YouTube","type":"Teaser","key":"teaser","iso_639_1":"pt","official":true},
                {"site":"YouTube","type":"Trailer","key":"english","iso_639_1":"en","official":true},
                {"site":"Vimeo","type":"Trailer","key":"vimeo","iso_639_1":"pt","official":true},
                {"site":"YouTube","type":"Trailer","key":"portuguese","iso_639_1":"pt","official":false}]}}"""
        val film = FilmSource.parseList(list).first()
        val pt = film.withDetails(json, "pt")
        assertEquals(12, pt.minutes)
        assertEquals(listOf("Ficção científica"), pt.genres)
        assertEquals("Robôs.", pt.overview)
        // O SVG não se sabe desenhar.
        assertTrue(pt.logo!!.endsWith("/pt.png"))
        assertEquals(2.5f, pt.logoRatio, 0.001f)
        assertEquals("portuguese", pt.trailer)
        // Sem nada na língua, em inglês.
        val fr = film.withDetails(json, "fr")
        assertTrue(fr.logo!!.endsWith("/en.png"))
        assertEquals("english", fr.trailer)
    }

    @Test
    fun theNumbersThatOpenItInOtherApps() {
        val film = FilmSource.parseList(list).first()
        assertEquals("tt2285752", film.withDetails("""{"imdb_id":"tt2285752"}""", "en").imdb)
        // Um filme acabado de anunciar vem sem id, ou com um vazio.
        assertNull(film.withDetails("""{"imdb_id":""}""", "en").imdb)
        assertNull(film.withDetails("""{"imdb_id":null}""", "en").imdb)
        fun row(tmdb: Int, service: String, number: String) = """{"t":{"value":"$tmdb"},"s":{"value":"$service"},"n":{"value":"$number"}}"""
        val rows = listOf(
            row(133701, "NETFLIX", "70261674"), row(133701, "NETFLIX", "99999999"), row(133701, "DISNEY", "entity-0f9b"), row(3, "NETFLIX", "a b?c"),
        )
        assertEquals(
            mapOf(133701 to mapOf("NETFLIX" to "70261674", "DISNEY" to "entity-0f9b")),
            FilmSource.parseNumbers("""{"results":{"bindings":[${rows.joinToString()}]}}"""),
        )
        assertTrue(FilmSource.parseNumbers("<html>").isEmpty())
        assertEquals(
            """SELECT ?t ?s ?n WHERE { VALUES ?t { "603" "7" } VALUES (?p ?s) { (wdt:P1874 "NETFLIX") (wdt:P9586 "APPLE_TV") } ?m wdt:P4947 ?t; ?p ?n. }""",
            FilmSource.numbersQuery(listOf(603, 7), listOf(MovieApp.NETFLIX, MovieApp.APPLE_TV)),
        )
    }

    @Test
    fun aFilmWithoutExtrasKeepsWhatTheListSaid() {
        val film = FilmSource.parseList(list).first()
        assertEquals(film, film.withDetails("{}", "en"))
    }

    @Test
    fun whatIsStoredReadsBackTheSame() {
        val films = listOf(
            Film(
                1, "Um", "https://image/1.jpg", "2026", listOf("Drama", "Ação"), 101, 7.4f, "Texto", "https://image/logo.png", 2.2f, "abc123", "tt0133093",
                mapOf("NETFLIX" to "80100172"),
            ),
            Film(2, "Dois", "https://image/2.jpg"),
        )
        assertEquals(films, FilmSource.read(Gson().toJson(films)))
        assertTrue(FilmSource.read("[{}]").isEmpty())
        assertTrue(FilmSource.read(null).isEmpty())
    }
}
