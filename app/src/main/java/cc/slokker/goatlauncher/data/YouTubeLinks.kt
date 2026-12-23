package cc.slokker.goatlauncher.data

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Os links do YouTube e as apps da TV que os abrem. */
object YouTubeLinks {
    /** A app do YouTube das Fire TV. */
    const val FIRE_TV = "com.amazon.firetv.youtube"

    /** Por ordem de preferência: a oficial já vem com a box, por isso quem tem a TizenTube é essa que usa. */
    val APPS = listOf(
        "io.gh.reisxd.tizentube.cobalt",
        "io.gh.reisxd.tizentube",
        "com.google.android.youtube.tv",
        FIRE_TV,
        "com.teamsmart.videomanager.tv",
        "com.liskovsoft.smarttubetv.beta",
    )

    private val VIDEO_ID = Regex("[A-Za-z0-9_-]{6,20}")

    /** youtube.com/<isto>/<vídeo>, além de youtube.com/watch?v=<vídeo>. */
    private val VIDEO_PATHS = setOf("shorts", "live", "embed", "v")

    /** A app que abre [url] e o endereço a dar-lhe; null se não for do YouTube ou nenhuma o abrir ([opens]). */
    fun pick(url: String, opens: (app: String, url: String) -> Boolean): Pair<String, String>? {
        val link = url.toHttpUrlOrNull()?.takeIf { isYouTube(it.host) } ?: return null
        // O telemóvel partilha youtu.be/…, que nem todas as apps de TV conhecem: a essas dá-se o endereço do vídeo.
        val forms = listOfNotNull(url, watchUrl(link))
        return APPS.firstNotNullOfOrNull { app -> forms.firstOrNull { opens(app, it) }?.let { app to it } }
    }

    private fun isYouTube(host: String) = host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com")

    /** O vídeo de [link] como o site da TV o escreve, com o minuto e a lista se os trouxer; null se não for um vídeo. */
    private fun watchUrl(link: HttpUrl): String? {
        val path = link.pathSegments
        val id = when {
            link.host == "youtu.be" -> path[0]
            path[0] == "watch" -> link.queryParameter("v")
            path[0] in VIDEO_PATHS -> path.getOrNull(1)
            else -> null
        }?.takeIf { VIDEO_ID.matches(it) } ?: return null
        val extras = listOf("t", "list").mapNotNull { key -> link.queryParameter(key)?.let { key to it } }
        return HttpUrl.Builder().scheme("https").host("www.youtube.com").addPathSegment("watch").addQueryParameter("v", id)
            .apply { extras.forEach { (key, value) -> addQueryParameter(key, value) } }
            .build().toString()
    }
}
