package cc.slokker.goatlauncher.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Os fundos em vídeo: os que vêm com a app (vídeos do Wikimedia Commons em domínio público ou CC0, sem som, em
 * ciclo) e um ficheiro da box. Cada vídeo da app descarrega-se uma vez, ao ser escolhido, na versão 1080p VP9 que o
 * Commons faz de cada vídeo (a SHIELD descodifica-a no hardware); só fica guardado o que está escolhido.
 */
object VideoWallpapers {
    /** Um vídeo da app: [id] é o que se guarda (nunca muda); [file] é o nome no Commons. */
    data class Entry(
        val id: String,
        val file: String,
        val title: (cc.slokker.goatlauncher.ui.Strings) -> String,
        val author: String,
        val license: String,
        /** O pedaço que se vê, em segundos (0 = do início / até ao fim): fora ficam títulos e logótipos do original. */
        val startSec: Int = 0,
        val endSec: Int = 0,
        /** Quanto aumentar além de encher o ecrã, para cortar barras pretas que vêm no próprio vídeo. */
        val zoom: Float = 1f,
    )

    val ALL = listOf(
        Entry("earth", "Ultra High Definition (4K) View of Planet Earth.webm", { it.videoEarth }, "NASA Johnson Space Center", "Public domain", startSec = 6, endSec = 66, zoom = 1.13f),
        Entry("night", "Ocean Moon Glint and City Night Lights in 4K.webm", { it.videoNight }, "NASA Johnson Space Center", "Public domain"),
        Entry("aurora", "Alaskan Aurora Time Lapse (SVS15077).webm", { it.videoAurora }, "NASA Scientific Visualization Studio", "Public domain"),
        Entry("peak", "Lenticular cloud over Longs Peak, Colorado (time lapse).ogv", { it.videoPeak }, "Stepleton", "CC0"),
        // O último segundo do original é preto.
        Entry("clouds", "Time Lapse Clouds above Steens Mountain (36203941112).webm", { it.videoClouds }, "BLM Oregon & Washington", "Public domain", endSec = 28),
        Entry("fog", "Morning Fog on Lake BRoll 10s.webm", { it.videoFog }, "Alabama Extension", "CC0"),
    )

    fun byId(id: String): Entry? = ALL.firstOrNull { it.id == id }

    /**
     * O pedaço a ver de [file] em µs (início, fim; fim 0 = até ao fim do ficheiro). Só os vídeos da app guardados na
     * box (`wallpaper_videos/<id>.webm`) têm um; os outros veem-se inteiros.
     */
    fun clipOf(file: File): Pair<Long, Long> {
        val entry = entryOf(file) ?: return 0L to 0L
        return entry.startSec * 1_000_000L to entry.endSec * 1_000_000L
    }

    /** O aumento extra de [file] (ver Entry.zoom); 1 para os que não são da app. */
    fun zoomOf(file: File): Float = entryOf(file)?.zoom ?: 1f

    /** O vídeo da app que [file] é, se for um dos guardados na box (`wallpaper_videos/<id>.webm` ou `aerial_videos/<id>.webm`). */
    private fun entryOf(file: File): Entry? = when (file.parentFile?.name) {
        VideoCache.DIR -> ALL.firstOrNull { file.name == "${it.id}.webm" }
        AerialCache.DIR -> AerialVideos.ALL.firstOrNull { file.name == "${it.id}.webm" }
        else -> null
    }

    /** Um ficheiro da box (o valor é o caminho) em vez de um dos da app. */
    fun isFile(value: String) = value.startsWith("/")

    /**
     * Um vídeo de um endereço posto pelo utilizador (o valor é o endereço): cada TV da conta descarrega-o para si e
     * toca-o de lá. Ao servidor só vai o endereço, nunca o vídeo.
     */
    fun isLink(value: String) = value.startsWith("https://", ignoreCase = true) || value.startsWith("http://", ignoreCase = true)

    /**
     * O endereço escrito (sem espaços à volta; sem "https://", junta-se: no comando ninguém o escreve), ou null se não
     * for um endereço web com servidor.
     */
    fun cleanLink(text: String): String? {
        val typed = text.trim()
        val link = if (!typed.contains("://") && typed.contains('.')) "https://$typed" else typed
        if (!isLink(link)) return null
        return link.toHttpUrlOrNull()?.takeIf { it.host.isNotBlank() }?.toString()
    }

    /** O nome a mostrar de um endereço: o do ficheiro (sem %), ou o servidor. */
    fun linkName(link: String): String {
        val url = link.toHttpUrlOrNull() ?: return link
        return url.pathSegments.lastOrNull { it.isNotBlank() } ?: url.host
    }

    /** O maior vídeo que se descarrega de um endereço (um fundo não precisa de mais; protege o espaço da box). */
    const val MAX_LINK_BYTES = 500L * 1024 * 1024

    /** O vídeo 1080p que o Commons faz de cada original. */
    fun videoUrl(entry: Entry): String {
        val (path, name) = commonsPath(entry.file)
        return "$UPLOAD/transcoded/$path/$name.1080p.vp9.webm"
    }

    /** Uma imagem do vídeo em [width] px (só as larguras-padrão do Commons: 330, 960, 1920…) (o que se vê enquanto o vídeo carrega, no vidro e nas listas). */
    fun posterUrl(entry: Entry, width: Int = 1920): String {
        val (path, name) = commonsPath(entry.file)
        return "$UPLOAD/thumb/$path/${width}px-$name.jpg"
    }

    /** O caminho de um ficheiro no Commons ("a/ab/Nome") e o nome com % (ver FreePhotos). */
    private fun commonsPath(file: String): Pair<String, String> {
        val name = file.replace(' ', '_')
        val hash = FreePhotos.md5(name)
        val encoded = FreePhotos.encode(name)
        return "${hash.take(1)}/${hash.take(2)}/$encoded" to encoded
    }

    private const val UPLOAD = "https://upload.wikimedia.org/wikipedia/commons"

    /** Extensões dos vídeos da box que se podem escolher. */
    val EXTENSIONS = setOf("mp4", "m4v", "webm", "mkv", "mov", "3gp", "ts")
}

/**
 * Os vídeos da app na box: descarrega o escolhido (uma vez) para `files/wallpaper_videos` e apaga os outros. Também
 * tira uma imagem de um vídeo da box, para o vidro e enquanto o vídeo arranca.
 */
class VideoCache(private val context: Context, http: OkHttpClient, private val userAgent: String) {
    private val http = http.newBuilder().callTimeout(10, TimeUnit.MINUTES).readTimeout(60, TimeUnit.SECONDS).build()
    private val lock = Mutex()
    private val dir get() = File(context.filesDir, DIR)

    /** O vídeo de [entry] na box (descarrega-o se ainda não estiver); null se falhar (sem rede, por exemplo). */
    suspend fun file(entry: VideoWallpapers.Entry): File? = lock.withLock {
        withContext(Dispatchers.IO) {
            val target = File(dir.apply { mkdirs() }, "${entry.id}.webm")
            if (!target.exists()) {
                val part = File(dir, "${entry.id}.part")
                try {
                    val request = Request.Builder().url(VideoWallpapers.videoUrl(entry)).header("User-Agent", userAgent).build()
                    http.newCall(request).execute().use { res ->
                        if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
                        part.outputStream().use { out -> res.body.byteStream().copyTo(out) }
                    }
                    if (!part.renameTo(target)) throw IOException("rename")
                } catch (e: IOException) {
                    Log.w(TAG, "Vídeo ${entry.id}: ${e.message}")
                    part.delete()
                    return@withContext null
                }
            }
            // Só fica o escolhido (cada um tem dezenas de MB).
            dir.listFiles()?.filter { it.name != target.name }?.forEach { it.delete() }
            target
        }
    }

    /** Se o vídeo de [link] já está na box (não é preciso descarregar). */
    fun hasLink(link: String) = linkFile(link).exists()

    private fun linkFile(link: String) = File(dir, "link_${FreePhotos.md5(link).take(16)}.video")

    /**
     * O vídeo de [link] na box (descarrega-o se ainda não estiver); null se falhar: sem rede, uma página em vez de um
     * vídeo (um link do YouTube, por exemplo) ou maior que [VideoWallpapers.MAX_LINK_BYTES]. Só fica o escolhido.
     */
    suspend fun link(link: String): File? = lock.withLock {
        withContext(Dispatchers.IO) {
            dir.mkdirs()
            val target = linkFile(link)
            if (!target.exists()) {
                val part = File(dir, target.name + ".part")
                try {
                    val request = Request.Builder().url(link).header("User-Agent", userAgent).build()
                    http.newCall(request).execute().use { res ->
                        if (!res.isSuccessful) throw IOException("HTTP ${res.code}")
                        val type = res.header("Content-Type").orEmpty().lowercase()
                        if (type.startsWith("text/") || type.contains("html") || type.contains("json")) throw IOException("não é um vídeo: $type")
                        if (res.body.contentLength() > VideoWallpapers.MAX_LINK_BYTES) throw IOException("grande demais")
                        part.outputStream().use { out ->
                            val input = res.body.byteStream()
                            val buffer = ByteArray(64 * 1024)
                            var total = 0L
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                total += n
                                if (total > VideoWallpapers.MAX_LINK_BYTES) throw IOException("grande demais")
                                out.write(buffer, 0, n)
                            }
                        }
                    }
                    if (!isVideo(part)) throw IOException("não é um vídeo")
                    if (!part.renameTo(target)) throw IOException("rename")
                } catch (e: Exception) {
                    Log.w(TAG, "Vídeo do endereço: ${e.message}")
                    part.delete()
                    return@withContext null
                }
            }
            dir.listFiles()?.filter { it.name != target.name }?.forEach { it.delete() }
            target
        }
    }

    /** Se [file] tem uma pista de vídeo que o Android lê (um ficheiro qualquer com outro nome não passa). */
    private fun isVideo(file: File): Boolean = runCatching {
        val extractor = android.media.MediaExtractor()
        try {
            extractor.setDataSource(file.path)
            (0 until extractor.trackCount).any { extractor.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("video/") == true }
        } finally {
            extractor.release()
        }
    }.getOrDefault(false)

    /** Apaga os vídeos da app guardados na box (com um vídeo da box escolhido, nenhum faz falta). */
    suspend fun clear() = lock.withLock {
        withContext(Dispatchers.IO) { dir.listFiles()?.forEach { it.delete() } }
    }

    /** Uma imagem do início de [video] (um ficheiro da box) em `cache/`, para o vidro e o arranque; null se falhar. */
    suspend fun poster(video: File): File? = withContext(Dispatchers.IO) {
        val out = File(context.cacheDir, "video_poster_${video.path.hashCode()}_${video.lastModified()}.jpg")
        if (out.exists()) return@withContext out
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(video.path)
                val frame = retriever.getFrameAtTime(1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return@runCatching null
                context.cacheDir.listFiles()?.filter { it.name.startsWith("video_poster_") }?.forEach { it.delete() }
                out.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                out
            } finally {
                retriever.release()
            }
        }.onFailure { Log.w(TAG, "Imagem do vídeo: ${it.message}") }.getOrNull()
    }

    companion object {
        private const val TAG = "VideoCache"
        const val DIR = "wallpaper_videos"
    }
}
