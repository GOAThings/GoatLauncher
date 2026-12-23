package cc.slokker.goatlauncher.data

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID

/** Um pedido de ligação em curso: a pessoa escreve [userCode] em [verificationUrl] (ex.: google.com/device). */
data class YouTubeLogin(val userCode: String, val verificationUrl: String, val deviceCode: String, val intervalSec: Int, val expiresAt: Long)

/** A conta YouTube ligada, para o "Continuar a ver": o [YouTubeSource] (outra nos testes, ver ContinueWatching). */
interface YouTubeAccount {
    val linked: Boolean

    fun unlink()

    /** Pede um código para a pessoa confirmar em google.com/device. */
    suspend fun startLogin(): YouTubeLogin

    /** true: ligada; null: ainda à espera da pessoa; false: o código expirou ou foi recusado. */
    suspend fun poll(login: YouTubeLogin): Boolean?

    /**
     * O que aparece no "Continuar a ver" da app do YouTube ([packageName], a que abre os vídeos), conforme [feed]
     * (AccountSettings.YT_*): os vídeos começados e por acabar (do histórico, com o progresso), as recomendações do
     * Início (como na app de TV), ou os dois (começados primeiro); até [max].
     */
    suspend fun recommendations(packageName: String, feed: String, max: Int = 20): List<WatchNextItem>
}

/**
 * Quando se viu cada vídeo começado. O histórico do YouTube não o diz: só dá a ordem (o último primeiro) e o ponto em que
 * cada um ficou. Um vídeo no mesmo ponto da leitura anterior fica com a hora que tinha; um novo, ou que avançou, viu-se
 * agora. Na primeira leitura não se sabe de nenhum, e ficam atrás de tudo o que as outras apps dizem quando foi.
 */
internal object YouTubeHistory {
    /** Um vídeo já lido: o ponto em que ia ([positionMs]) e quando se viu ([at]). */
    data class Seen(val positionMs: Long, val at: Long)

    private const val MAX = 100

    /** Os [videos] (id e ponto, o último visto primeiro) com a hora de cada um; [known] = os da leitura anterior (null: não houve). */
    fun seen(videos: List<Pair<Long, Long>>, known: Map<Long, Seen>?, now: Long): Map<Long, Seen> {
        val out = HashMap<Long, Seen>()
        var older = 0L
        for ((i, video) in videos.withIndex().reversed()) {
            val (id, position) = video
            val before = known?.get(id)
            val at = when {
                before != null && before.positionMs == position -> before.at
                known == null -> 0L
                else -> now - i
            }
            // A ordem é sempre a do histórico: cada um viu-se depois do que vem a seguir a ele.
            older = maxOf(at, older + 1)
            out[id] = Seen(position, older)
        }
        return out
    }

    /** "<id> <ponto> <hora>", um por linha, só os [MAX] mais recentes. */
    fun format(seen: Map<Long, Seen>): String = seen.entries.sortedByDescending { it.value.at }.take(MAX)
        .joinToString("\n") { (id, s) -> "$id ${s.positionMs} ${s.at}" }

    fun parse(text: String): Map<Long, Seen> = text.lines().mapNotNull { line ->
        val n = line.split(' ').map { it.toLongOrNull() ?: return@mapNotNull null }
        if (n.size == 3) n[0] to Seen(n[1], n[2]) else null
    }.toMap()
}

/**
 * As recomendações da conta YouTube da pessoa, para o "Continuar a ver". Usa a mesma API que a app de TV do
 * YouTube (e a TizenTube): ligação por código em google.com/device (a TV nunca vê a password) e o feed
 * "Início" da TV. Não é uma API pública: se o YouTube a mudar, isto deixa de dar resultados (sem partir nada).
 *
 * As credenciais da app de TV do YouTube não vêm na app: lêem-se de youtube.com/tv, como faz o próprio site.
 */
class YouTubeSource(context: Context, private val http: OkHttpClient) : YouTubeAccount {
    private val prefs = context.getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE)
    private val json = "application/json".toMediaType()

    override val linked: Boolean get() = prefs.contains(Prefs.REFRESH)

    /** Os tokens e o segredo guardados, para os tirar dos relatórios (BugReport). */
    fun secrets(): List<String> = listOfNotNull(prefs.getString(Prefs.REFRESH, null), prefs.getString(Prefs.ACCESS, null), prefs.getString(Prefs.CLIENT_SECRET, null))

    override fun unlink() = prefs.edit {
        remove(Prefs.REFRESH)
        remove(Prefs.ACCESS)
        remove(Prefs.ACCESS_UNTIL)
        remove(Prefs.SEEN)
    }

    override suspend fun startLogin(): YouTubeLogin = withContext(Dispatchers.IO) {
        val (clientId, _) = client()
        val body = JsonObject().apply {
            addProperty("client_id", clientId)
            addProperty("scope", SCOPE)
            addProperty("device_id", deviceId())
            addProperty("device_model", "ytlr::")
        }
        val res = post("$BASE/o/oauth2/device/code", body)
        YouTubeLogin(
            userCode = res.get("user_code").asString,
            verificationUrl = res.get("verification_url")?.asString ?: "https://www.google.com/device",
            deviceCode = res.get("device_code").asString,
            intervalSec = res.get("interval")?.asInt ?: 5,
            expiresAt = System.currentTimeMillis() + (res.get("expires_in")?.asLong ?: 1800) * 1000,
        )
    }

    override suspend fun poll(login: YouTubeLogin): Boolean? = withContext(Dispatchers.IO) {
        val (clientId, secret) = client()
        val body = JsonObject().apply {
            addProperty("client_id", clientId)
            addProperty("client_secret", secret)
            addProperty("code", login.deviceCode)
            addProperty("grant_type", "http://oauth.net/grant_type/device/1.0")
        }
        val res = post("$BASE/o/oauth2/token", body, allowError = true)
        when {
            res.has("refresh_token") -> {
                saveTokens(res)
                true
            }
            res.get("error")?.asString in setOf("authorization_pending", "slow_down") -> null
            else -> false
        }
    }

    override suspend fun recommendations(packageName: String, feed: String, max: Int): List<WatchNextItem> = withContext(Dispatchers.IO) {
        val token = accessToken() ?: return@withContext emptyList()
        val home = if (feed != AccountSettings.YT_CONTINUE) browse("default", token, packageName) else null
        val started = if (feed != AccountSettings.YT_RECOMMENDED) {
            // Do histórico, só os que ficaram a meio; se o histórico vier num formato que não se percebe, os
            // começados do Início servem na mesma.
            browse("FEhistory", token, packageName).filter { (it.progress ?: 0f) in 0.01f..0.95f }
                .ifEmpty { (home ?: browse("default", token, packageName)).filter { (it.progress ?: 0f) in 0.01f..0.95f } }
        } else {
            emptyList()
        }
        val videos = (started + home.orEmpty().filter { feed == AccountSettings.YT_RECOMMENDED || (it.progress ?: 0f) == 0f })
            .distinctBy { it.intentUri }
            .take(max)
        val watched = watchedAt(videos.filter { (it.progress ?: 0f) > 0f })
        videos
            .mapIndexed { i, item ->
                val at = watched[item.id]
                // Os que não se começaram ficam pela ordem do YouTube, depois do que as outras apps publicaram.
                item.copy(
                    lastEngagement = at ?: (i.toLong() * -1),
                    type = if (at != null) WatchNextItem.TYPE_CONTINUE else WatchNextItem.TYPE_RECOMMENDED,
                )
            }
            .map { async { it.copy(imageUri = wideThumb(it.intentUri.orEmpty().substringAfter("v=")) ?: it.imageUri) } }
            .awaitAll()
    }

    /** Quando se viu cada um dos vídeos [started] (ver [YouTubeHistory]), por id; fica guardado para a leitura seguinte. */
    private fun watchedAt(started: List<WatchNextItem>): Map<Long, Long> {
        if (started.isEmpty()) return emptyMap()
        val known = prefs.getString(Prefs.SEEN, null)?.let(YouTubeHistory::parse)
        val seen = YouTubeHistory.seen(started.map { it.id to it.positionMs }, known, System.currentTimeMillis())
        prefs.edit { putString(Prefs.SEEN, YouTubeHistory.format(known.orEmpty() + seen)) }
        return seen.mapValues { it.value.at }
    }

    /** Os vídeos de uma página da app de TV do YouTube ("default" = Início, "FEhistory" = histórico). */
    private fun browse(browseId: String, token: String, packageName: String): List<WatchNextItem> {
        val body = JsonObject().apply {
            add("context", JsonObject().apply {
                add("client", JsonObject().apply {
                    addProperty("clientName", "TVHTML5")
                    addProperty("clientVersion", prefs.getString(Prefs.CLIENT_VERSION, null) ?: FALLBACK_VERSION)
                    addProperty("hl", "pt")
                    addProperty("gl", "PT")
                })
            })
            addProperty("browseId", browseId)
        }
        val res = runCatching { post("$BASE/youtubei/v1/browse?prettyPrint=false", body, bearer = token) }
            .onFailure { Log.w(TAG, "$browseId: ${it.message}") }
            .getOrNull() ?: return emptyList()
        val tiles = mutableListOf<JsonObject>()
        collect(res, "tileRenderer", tiles)
        if (tiles.isEmpty()) Log.w(TAG, "$browseId sem tiles: chaves ${res.keySet()}, renderers ${renderers(res)}")
        Log.d(TAG, "$browseId: ${tiles.size} tiles")
        return tiles.mapNotNull { tile(it, packageName) }.distinctBy { it.intentUri }
    }

    /** A miniatura 16:9 em 1280x720; a da API de TV é 4:3 com barras pretas e não enche o destaque. */
    private fun wideThumb(videoId: String): String? {
        val url = "https://i.ytimg.com/vi/$videoId/hq720.jpg"
        val req = Request.Builder().url(url).head().build()
        return runCatching { http.newCall(req).execute().use { if (it.isSuccessful) url else null } }.getOrNull()
    }

    private fun tile(t: JsonObject, packageName: String): WatchNextItem? {
        val videoId = mutableListOf<JsonObject>().also { collect(t, "watchEndpoint", it) }
            .firstNotNullOfOrNull { it.get("videoId").asStringOrNull() } ?: return null
        val meta = t.path("metadata", "tileMetadataRenderer")
        val title = text(meta?.get("title")) ?: return null
        val header = t.path("header", "tileHeaderRenderer")
        val thumbs = header?.path("thumbnail")?.get("thumbnails") as? JsonArray
        val thumb = thumbs?.mapNotNull { it as? JsonObject }?.maxByOrNull { it.get("width")?.asInt ?: 0 }?.get("url")?.asString
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        val overlays = header?.get("thumbnailOverlays") as? JsonArray
        val percent = overlays?.firstNotNullOfOrNull { it.asJsonObject.path("thumbnailOverlayResumePlaybackRenderer")?.get("percentDurationWatched")?.asInt }
        val duration = overlays?.firstNotNullOfOrNull { text(it.asJsonObject.path("thumbnailOverlayTimeStatusRenderer")?.get("text")) }?.let(::parseDuration)
        // A 1.ª linha dos metadados é o canal.
        val lines = meta?.get("lines") as? JsonArray
        val channel = lines?.firstOrNull()?.asJsonObject?.path("lineRenderer")?.get("items")?.let { it as? JsonArray }
            ?.firstOrNull()?.asJsonObject?.path("lineItemRenderer")?.get("text")?.let(::text)
        return WatchNextItem(
            id = stableId(videoId),
            packageName = packageName,
            title = title,
            episodeTitle = channel,
            season = null,
            episode = null,
            imageUri = thumb.substringBefore('?'),
            aspectRatio = 16f / 9f,
            positionMs = if (percent != null && duration != null) duration * percent / 100 else 0,
            durationMs = duration ?: 0,
            type = WatchNextItem.TYPE_CONTINUE,
            lastEngagement = 0,
            intentUri = "https://www.youtube.com/watch?v=$videoId",
        )
    }

    // ---- Tokens e credenciais ----

    private suspend fun accessToken(): String? {
        val refresh = prefs.getString(Prefs.REFRESH, null) ?: return null
        val access = prefs.getString(Prefs.ACCESS, null)
        if (access != null && System.currentTimeMillis() < prefs.getLong(Prefs.ACCESS_UNTIL, 0)) return access
        val (clientId, secret) = client()
        val body = JsonObject().apply {
            addProperty("client_id", clientId)
            addProperty("client_secret", secret)
            addProperty("refresh_token", refresh)
            addProperty("grant_type", "refresh_token")
        }
        val res = post("$BASE/o/oauth2/token", body, allowError = true)
        if (!res.has("access_token")) {
            // invalid_grant: a pessoa tirou o acesso na conta Google. Fica desligada.
            if (res.get("error")?.asString == "invalid_grant") unlink()
            Log.w(TAG, "Renovar token: ${res.get("error")}")
            return null
        }
        saveTokens(res)
        return res.get("access_token").asString
    }

    private fun saveTokens(res: JsonObject) = prefs.edit {
        res.get("refresh_token")?.asString?.let { putString(Prefs.REFRESH, it) }
        putString(Prefs.ACCESS, res.get("access_token").asString)
        putLong(Prefs.ACCESS_UNTIL, System.currentTimeMillis() + ((res.get("expires_in")?.asLong ?: 3600) - 120) * 1000)
    }

    /** As credenciais da app de TV do YouTube (lidas de youtube.com/tv, guardadas uma semana). */
    private fun client(): Pair<String, String> {
        val id = prefs.getString(Prefs.CLIENT_ID, null)
        val secret = prefs.getString(Prefs.CLIENT_SECRET, null)
        if (id != null && secret != null && System.currentTimeMillis() - prefs.getLong(Prefs.CLIENT_AT, 0) < CLIENT_MS) return id to secret
        val html = http.newCall(Request.Builder().url("$BASE/tv").header("User-Agent", TV_UA).build()).execute().use { it.body.string() }
        val m = CLIENT.find(html) ?: error("Não encontrei as credenciais da app de TV do YouTube")
        val version = Regex("\"clientVersion\":\"([^\"]+)\"").find(html)?.groupValues?.get(1)
        prefs.edit {
            putString(Prefs.CLIENT_ID, m.groupValues[1])
            putString(Prefs.CLIENT_SECRET, m.groupValues[2])
            putLong(Prefs.CLIENT_AT, System.currentTimeMillis())
            if (version != null) putString(Prefs.CLIENT_VERSION, version)
        }
        return m.groupValues[1] to m.groupValues[2]
    }

    private fun deviceId(): String = prefs.getString(Prefs.DEVICE_ID, null) ?: UUID.randomUUID().toString().also {
        prefs.edit { putString(Prefs.DEVICE_ID, it) }
    }

    private fun post(url: String, body: JsonObject, bearer: String? = null, allowError: Boolean = false): JsonObject {
        val req = Request.Builder().url(url).header("User-Agent", TV_UA).post(body.toString().toRequestBody(json))
            .apply { if (bearer != null) header("Authorization", "Bearer $bearer") }
            .build()
        return http.newCall(req).execute().use { res ->
            val text = res.body.string()
            if (!res.isSuccessful && !allowError) error("HTTP ${res.code}")
            JsonParser.parseString(text).asJsonObject
        }
    }

    /** As preferências guardadas (nunca mudam de nome: ver PersistedNamesTest). */
    internal object Prefs {
        const val FILE = "youtube"
        const val REFRESH = "refresh"
        const val ACCESS = "access"
        const val ACCESS_UNTIL = "access_until"
        const val CLIENT_ID = "client_id"
        const val CLIENT_SECRET = "client_secret"
        const val CLIENT_AT = "client_at"
        const val CLIENT_VERSION = "client_version"
        const val DEVICE_ID = "device_id"
        const val SEEN = "seen"
    }

    private companion object {
        const val TAG = "YouTube"
        const val BASE = "https://www.youtube.com"
        const val SCOPE = "http://gdata.youtube.com https://www.googleapis.com/auth/youtube-paid-content"
        const val TV_UA = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"
        const val FALLBACK_VERSION = "7.20250101.00.00"
        const val CLIENT_MS = 7 * 24 * 60 * 60_000L
        val CLIENT = Regex("""clientId:"([^"]+\.apps\.googleusercontent\.com)",[A-Za-z_$]{1,3}:"([^"]+)"""")

        fun JsonObject.path(vararg keys: String): JsonObject? {
            var o: JsonObject? = this
            for (k in keys) o = o?.get(k)?.takeIf { it.isJsonObject }?.asJsonObject
            return o
        }

        fun JsonElement?.asStringOrNull() = this?.takeIf { it.isJsonPrimitive }?.asString

        /** Texto de um campo do YouTube: {"simpleText": …} ou {"runs": [{"text": …}, …]}. */
        fun text(e: JsonElement?): String? {
            val o = e?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
            o.get("simpleText").asStringOrNull()?.let { return it }
            val runs = o.get("runs") as? JsonArray ?: return null
            return runs.joinToString("") { it.asJsonObject.get("text").asStringOrNull().orEmpty() }.takeIf { it.isNotBlank() }
        }

        /** "1:02:03" ou "12:34" → ms. */
        fun parseDuration(s: String): Long? {
            val parts = s.trim().split(':').map { it.toLongOrNull() ?: return null }
            return parts.fold(0L) { acc, p -> acc * 60 + p } * 1000
        }

        /** Os tipos de objeto mais comuns na resposta (para perceber o formato quando não há tiles). */
        fun renderers(e: JsonElement): List<Pair<String, Int>> {
            val counts = HashMap<String, Int>()
            fun walk(x: JsonElement) {
                when {
                    x.isJsonObject -> x.asJsonObject.entrySet().forEach { (k, v) ->
                        if (k.endsWith("Renderer") || k.endsWith("ViewModel") || k.endsWith("Endpoint")) counts[k] = (counts[k] ?: 0) + 1
                        walk(v)
                    }
                    x.isJsonArray -> x.asJsonArray.forEach(::walk)
                }
            }
            walk(e)
            return counts.entries.sortedByDescending { it.value }.take(20).map { it.key to it.value }
        }

        /** Junta todos os objetos [key] em qualquer profundidade. */
        fun collect(e: JsonElement, key: String, out: MutableList<JsonObject>) {
            when {
                e.isJsonObject -> e.asJsonObject.entrySet().forEach { (k, v) ->
                    if (k == key && v.isJsonObject) out += v.asJsonObject else collect(v, key, out)
                }
                e.isJsonArray -> e.asJsonArray.forEach { collect(it, key, out) }
            }
        }
    }
}
