package cc.slokker.goatlauncher.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.core.content.edit
import java.net.URLEncoder

/**
 * As apps em que a página de um filme (o tema Apple TV) o sabe abrir, pela ordem em que se oferecem. Cada uma tem o seu
 * endereço para um filme; a que se usa escolhe-se nas Definições, e sem nenhuma escolhida o "Ver" pergunta de cada vez.
 *
 * Os serviços oficiais ([web]) abrem-se pelo endereço do filme no site deles: cada um diz, em /.well-known/assetlinks.json,
 * que esses endereços são da app da TV. O número do filme em cada serviço não vem do TMDB: vem da Wikidata ([property]).
 */
enum class MovieApp(val pkg: String, val property: String? = null, private val web: String? = null) {
    /**
     * Cliente Jellyfin. Não tem endereços: abre um filme como os cartões dele no "Continuar a ver", com o perfil do servidor e
     * o número do filme nesse servidor. O número só se sabe quando o servidor é um AIOStreams (ver [aioStreamsId]).
     */
    REALFIN("dev.realjf.tv"),

    /** `nuvio://movie/<imdb>` ou `nuvio://tmdb/movie/<tmdb>` (ver o DeepLinkParser do NuvioTV). */
    NUVIO("com.nuvio.tv"),

    /** `aiostreams://item/<número>` (ver packages/web/src/lib/app-links.ts do AIOStreams). */
    AIOSTREAMS("io.github.viren070.aiostreams"),

    /** `stremio:///detail/movie/<imdb>/<imdb>` (ver docs/deep-links.md do Stremio). */
    STREMIO("com.stremio.one"),

    /** Sem o número do filme, a pesquisa da app. */
    NETFLIX("com.netflix.ninja", "P1874", "https://www.netflix.com/title/%s"),
    DISNEY("com.disney.disneyplus", "P13902", "https://www.disneyplus.com/browse/%s"),
    PRIME_VIDEO("com.amazon.amazonvideo.livingroom", "P14462", "https://app.primevideo.com/detail?gti=%s"),
    APPLE_TV("com.apple.atve.androidtv.appletv", "P9586", "https://tv.apple.com/movie/%s"),
    ;

    /** Onde está [film] nesta app; null se não há maneira de o dizer (abre-se só a app). [realFin]: de um cartão do RealFin. */
    fun link(film: Film, realFin: RealFinServer?): MovieLink? {
        val imdb = film.imdb
        return when (this) {
            REALFIN -> {
                val id = imdb?.let(::aioStreamsId)
                if (realFin == null || id == null) null else MovieLink(extras = mapOf("profile" to realFin.profile, "play" to id))
            }
            NUVIO -> MovieLink(if (imdb != null) "nuvio://movie/$imdb" else "nuvio://tmdb/movie/${film.id}")
            AIOSTREAMS -> MovieLink(imdb?.let(::aioStreamsId)?.let { "aiostreams://item/$it" } ?: "aiostreams://search?q=${encoded(film.title)}")
            STREMIO -> MovieLink(if (imdb != null) "stremio:///detail/movie/$imdb/$imdb" else "stremio:///search?search=${encoded(film.title)}")
            NETFLIX -> MovieLink(
                page(film) ?: "https://www.netflix.com/search?q=${encoded(film.title)}",
                // Sem isto a app abre no princípio, e não no título.
                extras = mapOf("source" to "30"),
            )
            DISNEY, PRIME_VIDEO, APPLE_TV -> page(film)?.let { MovieLink(it) }
        }
    }

    /** A página de [film] neste serviço; null se a Wikidata não souber o número dele. */
    private fun page(film: Film): String? = film.services[name]?.let { web?.replace("%s", it) }

    companion object {
        fun of(pkg: String?): MovieApp? = entries.firstOrNull { it.pkg == pkg }

        /** Os serviços cujo número de cada filme se procura na Wikidata. */
        val SERVICES: List<MovieApp> = entries.filter { it.property != null }

        private fun encoded(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
    }
}

/** Como se abre um filme numa app: o endereço dele ([uri]; null: só o que vai nos [extras]). */
@Immutable
data class MovieLink(val uri: String? = null, val extras: Map<String, String> = emptyMap())

/** O servidor do RealFin a que pertence um cartão dele: o perfil que a app lhe deu. */
@Immutable
data class RealFinServer(val profile: String) {
    companion object {
        private val PROFILE = Regex(""";S\.profile=([^;]+);""")
        private val PLAY = Regex(""";S\.play=([^;]+);""")

        /**
         * De um cartão do RealFin no "Continuar a ver" ([intentUri]: `intent:#Intent;component=…;S.profile=…;S.play=…;end`), se o
         * servidor for um AIOStreams: só aí se sabe o número de outro filme.
         */
        fun of(intentUri: String?): RealFinServer? {
            val uri = intentUri?.takeIf { "component=${MovieApp.REALFIN.pkg}/" in it } ?: return null
            val play = PLAY.find(uri)?.groupValues?.get(1) ?: return null
            return if (isAioStreamsId(play)) PROFILE.find(uri)?.let { RealFinServer(it.groupValues[1]) } else null
        }
    }
}

/** O último servidor AIOStreams visto num cartão do RealFin: fica guardado para quando ele não tiver nenhum. */
class RealFinMemory(context: Context) {
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }

    val server: RealFinServer? get() = prefs.getString(KEY_PROFILE, null)?.let(::RealFinServer)

    /** Os cartões que ele tem agora (o endereço de cada um). */
    fun see(intentUris: List<String?>) {
        val seen = intentUris.firstNotNullOfOrNull(RealFinServer::of) ?: return
        if (seen != server) prefs.edit { putString(KEY_PROFILE, seen.profile) }
    }

    internal companion object {
        const val PREFS = "realfin"
        const val KEY_PROFILE = "profile"
    }
}

/**
 * O número de um filme num servidor AIOStreams (que se faz passar por um Jellyfin): 16 bytes em hexadecimal, feitos do id dele
 * no IMDb ([imdb], "tt0133093"). O primeiro é sempre a1; depois, "filme com id do IMDb", "do tipo filme", o número e, no sítio
 * da temporada e do episódio, nada (ver packages/core/src/jellyfin/ids.ts do AIOStreams).
 */
internal fun aioStreamsId(imdb: String): String? {
    val number = imdb.removePrefix("tt").toLongOrNull()?.takeIf { imdb.startsWith("tt") && it in 1 until (1L shl 48) } ?: return null
    return "a11101" + "%012x".format(number) + "ffffffff" + "000000"
}

private fun isAioStreamsId(id: String) = id.replace("-", "").lowercase().let { it.length == 32 && it.startsWith("a1") }
