package cc.slokker.goatlauncher.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale

/**
 * Os fundos (backdrops) dos 10 filmes mais vistos da semana no TMDB (`/trending/movie/week`), um de cada vez. Precisa
 * da chave da API do TMDB do próprio utilizador ([key]: a da conta, ver AccountSettings.tmdbKey); sem ela não pede
 * nada. As imagens são dos estúdios: o crédito diz sempre que vêm do TMDB, como pedem as regras da API.
 */
class TmdbFeed(
    private val http: OkHttpClient,
    private val userAgent: String,
    private val key: () -> String?,
    private val language: () -> String = { Locale.getDefault().toLanguageTag() },
    /** O que a lista lida diz dos filmes (ver FilmSource.listed): sem isso, o fundo novo não tinha logótipo nem página. */
    private val onFilms: (List<Film>) -> Unit = {},
) : PhotoFeed {
    override val name = "TMDB"

    /** A lista muda ao longo da semana: duas leituras por dia chegam. */
    override val refreshMs = 12 * 60 * 60_000L

    override fun fetch(id: String): List<OnlinePhoto> {
        val key = key()?.trim()?.takeIf { it.isNotEmpty() } ?: throw MissingKeyException()
        val url = API_URL.toHttpUrl().newBuilder().addQueryParameter("language", language()).apply {
            // Chave da API v3 (32 caracteres) no endereço; o token de leitura da v4 (longo) vai no cabeçalho.
            if (!isReadToken(key)) addQueryParameter("api_key", key)
        }.build()
        val request = Request.Builder().url(url).header("User-Agent", userAgent).apply {
            if (isReadToken(key)) header("Authorization", "Bearer $key")
        }.build()
        val body = http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw FeedHttpException(response.code)
            response.body.string()
        }
        onFilms(FilmSource.parseList(body))
        return parse(body)
    }

    companion object {
        /** O [Wallpaper.value] deste fundo (só há uma lista). */
        const val ID = "trending_week"
        const val API_URL = "https://api.themoviedb.org/3/trending/movie/week"

        /** O tamanho original: os backdrops do TMDB vão de Full HD a 4K. */
        const val IMAGE_BASE = "https://image.tmdb.org/t/p/original"
        const val CREDIT = "TMDB"
        const val COUNT = 10

        /** A chave como o utilizador a colou: sem espaços nem "Bearer " à frente. */
        fun cleanKey(text: String): String = text.trim().removePrefix("Bearer ").trim()

        /** O token de leitura da v4 é longo; a chave da v3 tem 32 caracteres. */
        internal fun isReadToken(key: String) = key.length > 40

        /** Os primeiros [COUNT] filmes com backdrop: o título (com o ano) e a imagem. */
        fun parse(json: String): List<OnlinePhoto> {
            val results = runCatching { JsonParser.parseString(json).asJsonObject.getAsJsonArray("results") }.getOrNull()
                ?: return emptyList()
            return results.mapNotNull { it as? JsonObject }
                .mapNotNull(::photo)
                .distinctBy { it.url }
                .take(COUNT)
        }

        private fun photo(movie: JsonObject): OnlinePhoto? {
            val path = movie.string("backdrop_path")?.takeIf { it.startsWith("/") } ?: return null
            val title = (movie.string("title") ?: movie.string("original_title"))?.trim().orEmpty()
            val year = movie.string("release_date")?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) }
            return OnlinePhoto("$IMAGE_BASE$path", if (year != null && title.isNotEmpty()) "$title ($year)" else title, CREDIT)
        }

        private fun JsonObject.string(name: String): String? =
            get(name)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
    }
}

/** Ainda não há chave do TMDB na conta. */
class MissingKeyException : Exception("no TMDB key")
