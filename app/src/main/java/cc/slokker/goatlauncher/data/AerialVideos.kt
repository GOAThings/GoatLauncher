package cc.slokker.goatlauncher.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * O modo ambiente "Vistas aéreas" (como o protetor de ecrã do Apple TV): vídeos filmados do ar que vão rodando, com
 * o sítio e o autor por baixo das horas. Só vídeos do Wikimedia Commons com licença livre (domínio público, CC0 ou
 * CC BY / CC BY-SA, que pedem o nome do autor: aparece sempre no ecrã). Nada da Apple nem de outras apps.
 *
 * Cada um tem o pedaço que se vê ([VideoWallpapers.Entry.startSec]..endSec): fora ficam títulos, logótipos, créditos
 * e partes filmadas no chão. O título ([VideoWallpapers.Entry.title]) é o sítio.
 */
object AerialVideos {
    private fun place(name: String): (cc.slokker.goatlauncher.ui.Strings) -> String = { name }

    // Os pedaços foram escolhidos a ver cada vídeo em vários pontos: sem títulos, marcas de água, créditos nem chão.
    // Os ids nunca mudam (são o nome do ficheiro na box).
    val ALL: List<VideoWallpapers.Entry> = listOf(
        VideoWallpapers.Entry("aerial_madeira", "MADEIRA - Welcome to Paradise - 4K Drone Video.webm", place("Madeira, Portugal"),
            "Swiss Adventure", "CC BY 3.0", startSec = 18, endSec = 125, zoom = 1.32f),
        VideoWallpapers.Entry("aerial_haneji", "Drone flyover video of the Haneji Inland Sea, Okinawa Prefecture.webm", place("Haneji Inland Sea, Okinawa, Japan"),
            "Benlisquare", "CC BY-SA 4.0", startSec = 5, endSec = 125),
        VideoWallpapers.Entry("aerial_myoko", "Drone flyover video of Myoko-Togakushi Renzan National Park.webm", place("Myōkō-Togakushi, Japan"),
            "Benlisquare", "CC BY-SA 4.0", startSec = 15, endSec = 135),
        VideoWallpapers.Entry("aerial_piz_neir", "Piz Neir, aerial video 4k.webm", place("Piz Neir, Switzerland"),
            "Capricorn4049", "CC BY-SA 4.0", startSec = 2, endSec = 122),
        VideoWallpapers.Entry("aerial_norway", "Aerial imagery of fjords and rivers in Arctic Norway.webm", place("Arctic Norway"),
            "anotherview", "CC BY 3.0", startSec = 110, endSec = 230),
        VideoWallpapers.Entry("aerial_virginia", "Fall foliage colors in Virginia - 4k Drone view.webm", place("Virginia, USA"),
            "Sudeep Gowda", "CC BY 3.0", startSec = 10, endSec = 130),
        VideoWallpapers.Entry("aerial_chicago", "Aerial views at sunrise of Chicago, Illinois, USA.webm", place("Chicago, USA"),
            "the Dronalist", "CC BY 3.0", startSec = 125, endSec = 245),
        VideoWallpapers.Entry("aerial_manhattan", "Aerial views of Midtown Manhattan, New York City, USA.webm", place("Midtown Manhattan, New York"),
            "the Dronalist", "CC BY 3.0", startSec = 285, endSec = 375),
        VideoWallpapers.Entry("aerial_liberty", "Statue Of Liberty 4k Drone.webm", place("Statue of Liberty, New York"),
            "the Dronalist", "CC BY 3.0", startSec = 20, endSec = 140),
        VideoWallpapers.Entry("aerial_beach", "Aerial view of sand beach. Top view sea waves. Drone footage.webm", place("Waves on a beach"),
            "Nature video, HD - 4K", "CC BY 3.0", startSec = 0, endSec = 56),
        // Os fundos em vídeo da app que também são vistas do ar (ver VideoWallpapers.ALL): NASA e domínio público.
        VideoWallpapers.ALL.first { it.id == "earth" },
        VideoWallpapers.ALL.first { it.id == "night" },
        VideoWallpapers.ALL.first { it.id == "aurora" },
        VideoWallpapers.ALL.first { it.id == "clouds" },
    )

    fun byId(id: String) = ALL.firstOrNull { it.id == id }

    /** Quanto tempo fica cada vídeo no ecrã: o pedaço dele, entre [MIN_PLAY_MS] e [MAX_PLAY_MS] (os curtos dão voltas). */
    fun playMs(entry: VideoWallpapers.Entry): Long {
        val length = if (entry.endSec > 0) (entry.endSec - entry.startSec) * 1000L else DEFAULT_PLAY_MS
        return length.coerceIn(MIN_PLAY_MS, MAX_PLAY_MS)
    }

    /** O crédito a mostrar: "autor · licença" (as CC BY pedem o nome do autor e a licença). */
    fun credit(entry: VideoWallpapers.Entry) = "${entry.author} · ${entry.license}"

    private const val MIN_PLAY_MS = 45_000L
    private const val MAX_PLAY_MS = 120_000L
    private const val DEFAULT_PLAY_MS = 60_000L
}

/**
 * Os vídeos aéreos na box (`files/aerial_videos/<id>.webm`, a versão 1080p VP9 que o Commons faz de cada um). Cada um
 * descarrega-se na primeira vez que vai aparecer; ficam no máximo [MAX_FILES] (ao descarregar outro, sai o
 * visto há mais tempo), para as voltas seguintes gastarem menos rede sem encher a box. Um de cada vez (o seguinte descarrega enquanto o de agora passa).
 */
class AerialCache(private val context: Context, http: OkHttpClient, private val userAgent: String) {
    private val http = http.newBuilder().callTimeout(15, TimeUnit.MINUTES).readTimeout(60, TimeUnit.SECONDS).build()
    private val lock = Mutex()
    private val dir get() = File(context.filesDir, DIR)

    private fun fileOf(entry: VideoWallpapers.Entry) = File(dir, "${entry.id}.webm")

    /** Os que já estão na box (aparecem logo, sem esperar pela rede). */
    fun cached(): List<VideoWallpapers.Entry> = AerialVideos.ALL.filter { fileOf(it).exists() }

    /**
     * O vídeo de [entry] na box (descarrega-o se ainda não estiver; null se falhar). Antes de descarregar, apaga os
     * vistos há mais tempo para ficarem no máximo [MAX_FILES] com ele, sem tocar nos de [keep] (o que está a passar).
     */
    suspend fun file(entry: VideoWallpapers.Entry, keep: Set<String> = emptySet()): File? = lock.withLock {
        withContext(Dispatchers.IO) {
            val target = fileOf(entry)
            if (!target.exists()) {
                dir.mkdirs()
                trim(keep + entry.id)
                val part = File(dir, "${entry.id}.part")
                try {
                    val request = Request.Builder().url(VideoWallpapers.videoUrl(entry)).header("User-Agent", userAgent).build()
                    http.newCall(request).execute().use { res ->
                        if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
                        part.outputStream().use { out -> res.body.byteStream().copyTo(out) }
                    }
                    if (!part.renameTo(target)) throw IOException("rename")
                } catch (e: IOException) {
                    Log.w(TAG, "Vídeo aéreo ${entry.id}: ${e.message}")
                    part.delete()
                    return@withContext null
                }
            }
            // Visto agora: é dos últimos a sair (ver trim).
            target.setLastModified(System.currentTimeMillis())
            target
        }
    }

    /** Apaga os restos de descargas a meio e os vídeos vistos há mais tempo, para caber mais um (ver [oldest]). */
    private fun trim(keep: Set<String>) {
        val files = dir.listFiles().orEmpty()
        files.filter { it.name.endsWith(".part") }.forEach { it.delete() }
        val videos = files.filter { it.name.endsWith(".webm") }
        val gone = oldest(videos.map { it.nameWithoutExtension to it.lastModified() }, keep, MAX_FILES - 1).toSet()
        videos.filter { it.nameWithoutExtension in gone }.forEach { it.delete() }
    }

    /** Apaga todos (o modo ambiente deixou de ser "Vistas aéreas"). */
    suspend fun clear() = lock.withLock {
        withContext(Dispatchers.IO) { dir.listFiles()?.forEach { it.delete() } }
    }

    companion object {
        private const val TAG = "AerialCache"
        const val DIR = "aerial_videos"

        /** Quantos vídeos aéreos ficam na box, no máximo (cada um tem de 10 a 160 MB). */
        const val MAX_FILES = 3

        /**
         * Os ids a apagar de [videos] (id e quando foi visto) para ficarem [room]: os vistos há mais tempo primeiro,
         * nunca os de [keep].
         */
        internal fun oldest(videos: List<Pair<String, Long>>, keep: Set<String>, room: Int): List<String> {
            val extra = videos.size - room
            if (extra <= 0) return emptyList()
            return videos.filter { it.first !in keep }.sortedBy { it.second }.take(extra).map { it.first }
        }
    }
}
