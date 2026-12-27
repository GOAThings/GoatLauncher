package cc.slokker.goatlauncher.data

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.core.content.edit
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale

/** Um filme da semana, como o tema Apple TV o mostra: a imagem que enche o ecrã, o logótipo e o que se lê sobre ele. */
@Immutable
data class Film(
    val id: Int,
    val title: String,
    /** O endereço da imagem: o mesmo da foto do fundo (ver TmdbFeed), é por ele que se sabe de que filme ela é. */
    val backdrop: String,
    val year: String? = null,
    val genres: List<String> = emptyList(),
    val minutes: Int? = null,
    /** A nota no TMDB, de 0 a 10; null sem votos. */
    val rating: Float? = null,
    val overview: String = "",
    /** O logótipo do título (um PNG transparente) e a largura a dividir pela altura; null: escreve-se o título. */
    val logo: String? = null,
    val logoRatio: Float = 1f,
    /** O vídeo do trailer no YouTube (o id). */
    val trailer: String? = null,
    /** O id no IMDb ("tt0133093") e o número em cada serviço ([MovieApp.name]): é por eles que se abre noutra app. */
    val imdb: String? = null,
    val services: Map<String, String> = emptyMap(),
)

/** Este filme como foto do fundo. */
val Film.photo: OnlinePhoto
    get() = OnlinePhoto(backdrop, listOfNotNull(title, year?.let { "($it)" }).joinToString(" "), TmdbFeed.CREDIT)

/**
 * O que se sabe dos filmes da semana do TMDB (os mesmos do fundo "Filmes da semana"): dois pedidos por filme e por dia, no
 * máximo, com a chave do próprio utilizador. Fica guardado, para o ecrã inicial abrir já com o filme.
 *
 * O filme do fundo tem de estar sempre aqui (procura-se pela imagem): sem ele não há logótipo nem página. Por isso a lista é
 * uma só: a que o fundo lê chega cá ([listed]), a que aqui se lê passa a ser a dele ([onList]), e o que está no ecrã fica,
 * mesmo que a semana já não o tenha.
 */
class FilmSource(
    context: Context,
    private val http: OkHttpClient,
    private val userAgent: String,
    private val key: () -> String?,
    /** Os serviços que esta TV tem (de [MovieApp.SERVICES]): só desses se procura o número dos filmes. */
    private val services: () -> List<MovieApp> = { emptyList() },
    private val language: () -> String = { Locale.getDefault().toLanguageTag() },
    private val now: () -> Long = System::currentTimeMillis,
    /** Leu-se a lista da semana: o fundo passa a escolher dela (ver PhotoPool.store). */
    private val onList: (List<OnlinePhoto>) -> Unit = {},
) {
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val busy = Mutex()
    private var loaded = false

    /** A imagem que está no fundo. */
    @Volatile private var shown: String? = null

    /** Quantos pedidos seguidos falharam. */
    private var failures = 0
    private val _films = MutableStateFlow(emptyList<Film>())

    /** Os filmes da semana; nenhum até ao primeiro [refresh]. */
    val films: StateFlow<List<Film>> = _films.asStateFlow()

    /**
     * O fundo acabou de ler a lista da semana: os filmes dela ficam já aqui, com o que ela diz deles. O resto vem no próximo
     * [refresh] (a foto nova pede-o).
     */
    fun listed(list: List<Film>) {
        if (list.isEmpty()) return
        _films.update { list.knowing(it) }
        prefs.edit { putLong(KEY_AT, 0) }
    }

    /**
     * Os filmes guardados e, se já passou o tempo, mudou a língua, ou o que está no ecrã ([shown]) não é nenhum deles, os de
     * agora. Devolve daqui a quanto tempo se volta a perguntar: se falhou (ao acordar a TV a rede pode ainda não estar), é pouco.
     */
    suspend fun refresh(shown: String?): Long = busy.withLock {
        this.shown = shown
        if (!loaded) {
            val saved = withContext(Dispatchers.IO) { read(prefs.getString(KEY_FILMS, null)) }
            _films.update { if (it.isEmpty()) saved else it.knowing(saved) }
            // Só depois de lida: quem chama desiste a meio se a foto do fundo mudar, e a lista ficava vazia até o processo acabar.
            loaded = true
        }
        val key = key()?.trim()?.takeIf { it.isNotEmpty() } ?: return@withLock REFRESH_MS
        val lang = language()
        val age = now() - prefs.getLong(KEY_AT, 0)
        val unknown = shown != null && _films.value.none { it.backdrop == shown }
        val due = age !in 0..REFRESH_MS || prefs.getString(KEY_LANGUAGE, null) != lang || (unknown && age > RETRY_MS)
        if (!due) {
            // O fundo ainda escolhia de uma lista mais velha do que esta.
            if (unknown) onList(_films.value.map { it.photo })
            return@withLock (REFRESH_MS - age).coerceAtLeast(FIRST_RETRY_MS)
        }
        val read = withContext(Dispatchers.IO) { runCatching { fetch(key, lang) } }
        val list = read.getOrNull()
        if (list.isNullOrEmpty()) {
            val error = read.exceptionOrNull()
            Log.w(TAG, "Filmes: ${error?.message}")
            // Uma chave recusada não passa a servir daí a um minuto; a rede, sim.
            if (error is FeedHttpException && error.code in 400..499) return@withLock RETRY_MS
            return@withLock (FIRST_RETRY_MS shl failures.coerceAtMost(5)).coerceAtMost(RETRY_MS).also { failures++ }
        }
        failures = 0
        val all = list.keepingShown(_films.value)
        _films.value = all
        prefs.edit {
            putString(KEY_FILMS, Gson().toJson(all))
            putString(KEY_LANGUAGE, lang)
            putLong(KEY_AT, now())
        }
        onList(list.map { it.photo })
        REFRESH_MS
    }

    /** Um dos filmes, para pôr no lugar da imagem [shown] quando ela é do TMDB e não se sabe de que filme; senão null. */
    fun insteadOf(shown: String?): Film? {
        val all = _films.value
        val unknown = shown != null && shown.startsWith(TmdbFeed.IMAGE_BASE) && all.none { it.backdrop == shown }
        return if (unknown) all.randomOrNull() else null
    }

    /** Esta lista com o que já se sabia ([known]) de cada filme dela. */
    private fun List<Film>.knowing(known: List<Film>): List<Film> = map { it.knowing(known) }.keepingShown(known)

    private fun Film.knowing(known: List<Film>): Film = known.firstOrNull { it.id == id }?.copy(title = title, backdrop = backdrop) ?: this

    /** O que está no ecrã continua a ser um dos filmes, até o fundo mudar. */
    private fun List<Film>.keepingShown(known: List<Film>): List<Film> =
        if (any { it.backdrop == shown }) this else this + known.filter { it.backdrop == shown }

    private fun fetch(key: String, lang: String): List<Film> {
        val list = parseList(get(TmdbFeed.API_URL.toHttpUrl().newBuilder().addQueryParameter("language", lang).build(), key))
        // Se um falhar, fica com o que já se sabia dele, ou com o que a lista diz.
        val films = list.map { film ->
            val url = "$MOVIE_URL/${film.id}".toHttpUrl().newBuilder()
                .addQueryParameter("language", lang)
                .addQueryParameter("append_to_response", "images,videos")
                .addQueryParameter("include_image_language", "${lang.take(2)},en,null")
                .addQueryParameter("include_video_language", "${lang.take(2)},en")
                .build()
            runCatching { film.withDetails(get(url, key), lang.take(2)) }.getOrElse { film.knowing(_films.value) }
        }
        val wanted = services()
        if (wanted.isEmpty()) return films
        val numbers = runCatching { numbers(films.map { it.id }, wanted) }.onFailure { Log.w(TAG, "Wikidata: ${it.message}") }.getOrDefault(emptyMap())
        return films.map { it.copy(services = numbers[it.id].orEmpty()) }
    }

    /** O número de cada um destes filmes do TMDB em cada um dos [services], para os que a Wikidata conhece. */
    private fun numbers(ids: List<Int>, services: List<MovieApp>): Map<Int, Map<String, String>> {
        val url = WIKIDATA_URL.toHttpUrl().newBuilder()
            .addQueryParameter("format", "json").addQueryParameter("query", numbersQuery(ids, services)).build()
        val request = Request.Builder().url(url).header("User-Agent", userAgent).build()
        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw FeedHttpException(response.code)
            parseNumbers(response.body.string())
        }
    }

    private fun get(url: HttpUrl, key: String): String {
        val token = TmdbFeed.isReadToken(key)
        val request = Request.Builder()
            .url(if (token) url else url.newBuilder().addQueryParameter("api_key", key).build())
            .header("User-Agent", userAgent)
            .apply { if (token) header("Authorization", "Bearer $key") }
            .build()
        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw FeedHttpException(response.code)
            response.body.string()
        }
    }

    companion object {
        private const val TAG = "Films"
        private const val MOVIE_URL = "https://api.themoviedb.org/3/movie"
        private const val IMAGES = "https://image.tmdb.org/t/p"
        private const val WIKIDATA_URL = "https://query.wikidata.org/sparql"

        /** O ficheiro das preferências e as chaves (nunca mudam de nome: ver PersistedNamesTest). */
        internal const val PREFS = "tmdb_films"
        internal const val KEY_FILMS = "films"
        internal const val KEY_LANGUAGE = "language"
        internal const val KEY_AT = "fetched_at"

        internal const val REFRESH_MS = 12 * 60 * 60_000L
        internal const val RETRY_MS = 30 * 60_000L

        /** Falhou: outra vez daí a um minuto, depois dois, quatro… até [RETRY_MS]. */
        internal const val FIRST_RETRY_MS = 60_000L

        /** Os filmes da lista da semana, com o que ela já diz de cada um. */
        internal fun parseList(json: String): List<Film> {
            val results = runCatching { JsonParser.parseString(json).asJsonObject.getAsJsonArray("results") }.getOrNull() ?: return emptyList()
            return results.mapNotNull { it as? JsonObject }.mapNotNull { m ->
                val id = m.number("id")?.toInt() ?: return@mapNotNull null
                val backdrop = m.text("backdrop_path")?.takeIf { it.startsWith("/") } ?: return@mapNotNull null
                val title = m.text("title") ?: m.text("original_title") ?: return@mapNotNull null
                Film(
                    id, title.trim(), TmdbFeed.IMAGE_BASE + backdrop,
                    year = m.text("release_date")?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) },
                    rating = m.rating(),
                    overview = m.text("overview")?.trim().orEmpty(),
                )
            }.distinctBy { it.backdrop }.take(TmdbFeed.COUNT)
        }

        /** O mesmo filme com os géneros, a duração, o logótipo (na língua [lang], senão em inglês) e o trailer. */
        internal fun Film.withDetails(json: String, lang: String): Film {
            val m = JsonParser.parseString(json).asJsonObject
            // Um logótipo em SVG não se sabe desenhar aqui.
            val logos = (m.get("images") as? JsonObject)?.array("logos").orEmpty()
                .filter { it.text("file_path")?.endsWith(".png", ignoreCase = true) == true }
            val logo = listOf(lang, "en", null).firstNotNullOfOrNull { l -> logos.firstOrNull { it.text("iso_639_1") == l } }
            val videos = (m.get("videos") as? JsonObject)?.array("results").orEmpty()
                .filter { it.text("site") == "YouTube" && it.text("type") == "Trailer" && it.text("key") != null }
            val trailer = videos.minByOrNull { v ->
                (if (v.text("iso_639_1") == lang) 0 else 2) + (if (v.get("official")?.let { it.isJsonPrimitive && it.asBoolean } == true) 0 else 1)
            }
            return copy(
                genres = m.array("genres").mapNotNull { it.text("name") },
                minutes = m.number("runtime")?.toInt()?.takeIf { it > 0 },
                rating = m.rating() ?: rating,
                overview = m.text("overview")?.trim() ?: overview,
                logo = logo?.text("file_path")?.let { "$IMAGES/w500$it" },
                logoRatio = logo?.number("aspect_ratio")?.toFloat()?.takeIf { it > 0f } ?: 1f,
                trailer = trailer?.text("key"),
                imdb = m.text("imdb_id")?.takeIf { it.matches(IMDB) },
            )
        }

        /** O que se pergunta à Wikidata: por id do TMDB (P4947), o número em cada serviço. */
        internal fun numbersQuery(ids: List<Int>, services: List<MovieApp>): String {
            val movies = ids.joinToString(" ") { "\"$it\"" }
            val properties = services.joinToString(" ") { "(wdt:${it.property} \"${it.name}\")" }
            return "SELECT ?t ?s ?n WHERE { VALUES ?t { $movies } VALUES (?p ?s) { $properties } ?m wdt:P4947 ?t; ?p ?n. }"
        }

        /** A resposta: por id do TMDB, o número em cada serviço (com mais do que um, o primeiro). */
        internal fun parseNumbers(json: String): Map<Int, Map<String, String>> {
            val rows = runCatching { JsonParser.parseString(json).asJsonObject.getAsJsonObject("results").getAsJsonArray("bindings") }.getOrNull()
                ?: return emptyMap()
            val found = HashMap<Int, HashMap<String, String>>()
            for (row in rows.mapNotNull { it as? JsonObject }) {
                fun value(name: String) = (row.get(name) as? JsonObject)?.text("value")
                val id = value("t")?.toIntOrNull() ?: continue
                val service = value("s") ?: continue
                // Vai para um endereço: só o que lá pode estar.
                val number = value("n")?.takeIf { it.matches(NUMBER) } ?: continue
                found.getOrPut(id) { HashMap() }.putIfAbsent(service, number)
            }
            return found
        }

        /** Os filmes guardados; o que não se leia conta como nenhum (é só uma cache). */
        internal fun read(json: String?): List<Film> = runCatching {
            JsonParser.parseString(json ?: return emptyList()).asJsonArray.map { e ->
                val o = e.asJsonObject
                Film(
                    o.number("id")!!.toInt(), o.text("title")!!, o.text("backdrop")!!, o.text("year"),
                    (o.get("genres") as? JsonArray)?.map { it.asString }.orEmpty(), o.number("minutes")?.toInt(), o.number("rating")?.toFloat(),
                    o.text("overview").orEmpty(), o.text("logo"), o.number("logoRatio")?.toFloat() ?: 1f, o.text("trailer"),
                    o.text("imdb"), (o.get("services") as? JsonObject)?.let { s -> s.keySet().associateWith { s.text(it).orEmpty() } }.orEmpty(),
                )
            }
        }.getOrDefault(emptyList())

        private fun JsonObject.text(name: String) = get(name)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
        private fun JsonObject.number(name: String): Number? = get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asNumber
        private fun JsonObject.array(name: String) = (get(name) as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()

        private val IMDB = Regex("tt\\d{5,12}")
        private val NUMBER = Regex("[A-Za-z0-9._:-]{1,120}")

        /** Com meia dúzia de votos a nota não diz nada. */
        private fun JsonObject.rating() = number("vote_average")?.toFloat()?.takeIf { it > 0f && (number("vote_count")?.toInt() ?: 0) >= 20 }
    }
}
