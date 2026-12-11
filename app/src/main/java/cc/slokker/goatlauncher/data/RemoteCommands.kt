package cc.slokker.goatlauncher.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import cc.slokker.goatlauncher.AutoStart
import cc.slokker.goatlauncher.HomeGuardService
import cc.slokker.goatlauncher.data.api.BackendApi
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.NetworkInterface

/** A resposta a um pedido do GoatRemote: JSON, uma imagem, ou o motivo de não dar ([a-z0-9_], até 32). */
sealed interface CommandResult {
    class Json(val text: String) : CommandResult
    class Jpeg(val bytes: ByteArray) : CommandResult
    class Failed(val reason: String) : CommandResult
}

/**
 * Os pedidos do GoatRemote fora de casa, que chegam pela espera longa da conta (`remote_command` em
 * /api/launcher/wait, ver LiveSync) e se respondem com PUT /api/launcher/command. Só os da conta desta TV (o servidor
 * só os entrega a ela). O que a TV faz:
 * - status: a app à frente e, no GoatTV, o canal e o programa;
 * - channels: a lista de canais do GoatTV (a mesma que o telemóvel vê em casa);
 * - play {key}: um canal do GoatTV (abre o GoatTV primeiro, se for preciso);
 * - open_app {package}: uma app instalada (com o controlo parental, como os botões);
 * - sleep: põe a TV a dormir;
 * - screenshot: a imagem do ecrã inicial (só do launcher, como no site).
 * - previous_app: back to the app that was in front before this one;
 * - continue: the launcher's "Continue watching" row; continue_image {id}: its picture; open_continue {id}: opens it;
 * - sleep_timer {minutes}: the TV sleeps in that many minutes (0 cancels);
 * - open_url {url}: an http(s) link (YouTube…) in the TV app that opens it;
 * - family: today's screen time and the parental code state; lock_now: every app asks for the code.
 * The same commands answer at home on port 6470 (`POST /command/<name>?arg=value`, see PhoneRoutes).
 */
class RemoteCommands(
    private val context: Context,
    private val api: BackendApi,
    private val launchable: (String) -> Boolean,
    private val capture: suspend () -> ScreenPicture,
    private val watchNext: suspend () -> List<WatchNextItem> = { emptyList() },
    private val http: OkHttpClient? = null,
    private val device: () -> DeviceSettings = { DeviceSettings() },
    private val usedMs: () -> Long = { 0L },
    private val appLocked: suspend (String) -> Boolean = { false },
    private val sleepTimer: SleepTimer? = null,
) {
    suspend fun answer(id: String, name: String, args: JsonObject?) {
        val result = runCatching { run(name, args) }.getOrElse {
            if (it is CancellationException) throw it
            Log.w(TAG, "$name: ${it.javaClass.simpleName}")
            CommandResult.Failed("error")
        }
        val code = try {
            when (result) {
                is CommandResult.Json -> api.putCommand(id, null, result.text.toRequestBody(JSON))
                is CommandResult.Jpeg -> api.putCommand(id, null, result.bytes.toRequestBody(JPEG))
                is CommandResult.Failed -> api.putCommand(id, "failed; reason=${result.reason}", ByteArray(0).toRequestBody(null))
            }.code()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "$name: ${e.message}")
            return
        }
        Log.i(TAG, "$name (${(result as? CommandResult.Failed)?.reason ?: "ok"}): $code")
    }

    internal suspend fun run(name: String, args: JsonObject?): CommandResult = when (name) {
        "status" -> status()
        "channels" -> bridge(CHANNELS, null)
        "play" -> play(args?.string("key"))
        "open_app" -> openApp(args?.string("package"))
        "sleep" -> {
            val guard = HomeGuardService.instance ?: return CommandResult.Failed("no_accessibility")
            if (withContext(Dispatchers.Main) { guard.sleep() }) ok() else CommandResult.Failed("cant_sleep")
        }
        "screenshot" -> when (val picture = capture()) {
            is ScreenPicture.Jpeg -> CommandResult.Jpeg(picture.bytes)
            is ScreenPicture.Unavailable -> CommandResult.Failed(picture.reason)
        }
        "previous_app" -> previousApp()
        "continue" -> continueList()
        "continue_image" -> continueImage(args?.string("id"))
        "open_continue" -> openContinue(args?.string("id"))
        "sleep_timer" -> sleepTimer(args?.string("minutes"))
        "open_url" -> openUrl(args?.string("url"))
        "family" -> family()
        "lock_now" -> lockNow()
        else -> CommandResult.Failed("unknown")
    }

    private suspend fun previousApp(): CommandResult {
        val pkg = HomeGuardService.instance?.previousApp() ?: return CommandResult.Failed("no_previous")
        withContext(Dispatchers.Main) { AutoStart.open(context, pkg) }
        return ok()
    }

    /** The "Continue watching" row, newest first: what the phone needs to show it and open each one. */
    private suspend fun continueList(): CommandResult {
        val items = continueItems()
        val now = System.currentTimeMillis()
        val list = JSONArray()
        for (item in items) {
            val o = JSONObject()
                .put("id", item.phoneId)
                .put("package", item.packageName)
                .put("title", item.title)
                .put("channel", item.isChannel)
                .put("image", item.imageUri != null)
            label(item.packageName)?.let { o.put("app", it) }
            subtitle(item, now)?.let { o.put("subtitle", it) }
            item.progress?.let { o.put("progress", it.toDouble()) }
            item.remainingMinutes?.let { o.put("remaining_min", it) }
            list.put(o)
        }
        return CommandResult.Json(JSONObject().put("items", list).toString())
    }

    private fun subtitle(item: WatchNextItem, now: Long): String? {
        if (item.isChannel) return item.onAir(now)?.title ?: item.airing
        val numbers = listOfNotNull(item.season?.let { "S$it" }, item.episode?.let { "E$it" }).joinToString(" ")
        return listOf(numbers, item.episodeTitle.orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { null }
    }

    /**
     * The row as the phone shows it: newest first, one card per title of each app (an app may publish the same
     * channel many times), at most [MAX_CONTINUE].
     */
    private suspend fun continueItems(): List<WatchNextItem> =
        watchNext().sortedByDescending { it.lastEngagement }.distinctBy { it.packageName to it.title }.take(MAX_CONTINUE)

    /** Ids are only unique within an app (each publisher counts from 1): the phone gets "<package>:<id>". */
    private val WatchNextItem.phoneId: String get() = "$packageName:$id"

    private suspend fun findContinue(id: String?): WatchNextItem? {
        if (id.isNullOrEmpty() || id.length > 300) return null
        return continueItems().firstOrNull { it.phoneId == id }
    }

    /** The card's picture, small (480 wide) and in JPEG, as the phone shows it. */
    private suspend fun continueImage(id: String?): CommandResult {
        val item = findContinue(id) ?: return CommandResult.Failed("no_item")
        val uri = item.imageUri ?: return CommandResult.Failed("no_image")
        val bytes = withContext(Dispatchers.IO) { runCatching { readImage(uri) }.getOrNull() } ?: return CommandResult.Failed("no_image")
        return withContext(Dispatchers.Default) { smallJpeg(bytes) }?.let { CommandResult.Jpeg(it) } ?: CommandResult.Failed("no_image")
    }

    private fun readImage(uri: String): ByteArray? {
        val parsed = Uri.parse(uri)
        return when (parsed.scheme?.lowercase()) {
            "http", "https" -> http?.newCall(Request.Builder().url(uri).build())?.execute()?.use { r ->
                r.body?.takeIf { r.isSuccessful && (it.contentLength() in 0..MAX_IMAGE_BYTES || it.contentLength() < 0) }?.bytes()
            }
            "content", "android.resource" -> context.contentResolver.openInputStream(parsed)?.use { it.readBytes() }
            else -> null
        }?.takeIf { it.size <= MAX_IMAGE_BYTES }
    }

    private fun smallJpeg(bytes: ByteArray): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= IMAGE_WIDTH) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val scaled = if (decoded.width > IMAGE_WIDTH) {
            Bitmap.createScaledBitmap(decoded, IMAGE_WIDTH, (decoded.height * IMAGE_WIDTH / decoded.width).coerceAtLeast(1), true)
                .also { decoded.recycle() }
        } else decoded
        val out = ByteArrayOutputStream().also { scaled.compress(Bitmap.CompressFormat.JPEG, 75, it) }.toByteArray()
        scaled.recycle()
        return out
    }

    /** Opens the card in its app (with the parental code, like the home screen: a locked app asks for it first). */
    private suspend fun openContinue(id: String?): CommandResult {
        val item = findContinue(id) ?: return CommandResult.Failed("no_item")
        if (appLocked(item.packageName)) {
            withContext(Dispatchers.Main) { AutoStart.open(context, item.packageName) }
            return CommandResult.Failed("locked")
        }
        val intent = item.intent() ?: return openApp(item.packageName)
        withContext(Dispatchers.Main) { AutoStart.start(context, intent) }
        return ok()
    }

    private fun sleepTimer(minutes: String?): CommandResult {
        val timer = sleepTimer ?: return CommandResult.Failed("unknown")
        val m = minutes?.toIntOrNull()?.takeIf { it in 0..SleepTimer.MAX_MINUTES } ?: return CommandResult.Failed("bad_minutes")
        if (m > 0 && HomeGuardService.instance == null) return CommandResult.Failed("no_accessibility")
        val at = timer.set(m)
        return CommandResult.Json(JSONObject().apply { if (at != null) put("sleep_at", at) }.toString())
    }

    /** An http(s) link in the app that opens it on the TV (YouTube links in a YouTube app when there is one). */
    private suspend fun openUrl(url: String?): CommandResult {
        if (url.isNullOrEmpty() || url.length > MAX_URL) return CommandResult.Failed("bad_url")
        val uri = Uri.parse(url.trim())
        if (uri.scheme?.lowercase() !in setOf("http", "https") || uri.host.isNullOrEmpty()) return CommandResult.Failed("bad_url")
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val youtube = uri.host!!.lowercase().let { h -> h == "youtu.be" || h == "youtube.com" || h.endsWith(".youtube.com") }
        if (youtube) YOUTUBE_APPS.firstOrNull { launchable(it) }?.let { intent.setPackage(it) }
        val target = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
            .map { it.activityInfo.packageName }.distinct()
        if (target.isEmpty()) return CommandResult.Failed("no_app")
        if (intent.`package` == null && target.size == 1) intent.setPackage(target[0])
        val pkg = intent.`package`
        if (pkg != null && appLocked(pkg)) {
            withContext(Dispatchers.Main) { AutoStart.open(context, pkg) }
            return CommandResult.Failed("locked")
        }
        withContext(Dispatchers.Main) { AutoStart.start(context, intent) }
        return ok()
    }

    /** Today's screen time and the parental lock, for the phone's Family page. */
    private fun family(): CommandResult {
        val d = device()
        val o = JSONObject()
            .put("pin", d.pin != null)
            .put("used_min", usedMs() / 60_000L)
            .put("locked_now", d.pin != null && ParentalLock.lockedNow && !ParentalLock.unlocked())
            .put("time_up", ParentalLock.timeUp(d, usedMs()))
        d.dailyLimit?.let { o.put("limit_min", it) }
        return CommandResult.Json(o.toString())
    }

    /** Every app asks for the code until it is entered on the TV; the app in front gives way to the code screen. */
    private suspend fun lockNow(): CommandResult {
        if (device().pin == null) return CommandResult.Failed("no_pin")
        ParentalLock.lockNow()
        val current = HomeGuardService.instance?.currentApp
        if (current != null && current != context.packageName) {
            withContext(Dispatchers.Main) { AutoStart.start(context, AutoStart.unlockIntent(context, current)) }
        }
        return ok()
    }

    /** The TV's network card address, for waking it from the phone (Wake-on-LAN). Many TVs don't let apps read it. */
    private fun macAddress(): String? {
        val fromInterfaces = runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && (it.name.startsWith("eth") || it.name.startsWith("wlan")) }
                .sortedBy { if (it.name.startsWith("eth")) 0 else 1 }
                .firstNotNullOfOrNull { n -> n.hardwareAddress?.takeIf { validMac(it) } }
        }.getOrNull()?.joinToString(":") { "%02x".format(it) }
        return fromInterfaces ?: listOf("eth0", "wlan0").firstNotNullOfOrNull { name ->
            runCatching { File("/sys/class/net/$name/address").readText().trim().lowercase() }.getOrNull()
                ?.takeIf { MAC.matches(it) && it != "00:00:00:00:00:00" && it != "02:00:00:00:00:00" }
        }
    }

    private fun validMac(a: ByteArray) = a.size == 6 && a.any { it != 0.toByte() } && !(a[0] == 2.toByte() && a.drop(1).all { it == 0.toByte() })

    private suspend fun status(): CommandResult {
        val pkg = HomeGuardService.instance?.currentApp
        val o = JSONObject()
        if (pkg != null) {
            o.put("app", pkg)
            label(pkg)?.let { o.put("label", it) }
        }
        HomeGuardService.instance?.previousApp()?.let { prev ->
            o.put("previous", JSONObject().put("app", prev).apply { label(prev)?.let { put("label", it) } })
        }
        sleepTimer?.at?.let { o.put("sleep_at", it) }
        macAddress()?.let { o.put("mac", it) }
        o.put("pin", device().pin != null)
        if (pkg != null && pkg in PREFERRED) {
            (bridge(STATUS, null) as? CommandResult.Json)?.let { tv ->
                val json = runCatching { JSONObject(tv.text) }.getOrNull()
                json?.optString("channel")?.ifEmpty { null }?.let { o.put("channel", it) }
                json?.optString("programme")?.ifEmpty { null }?.let { o.put("programme", it) }
            }
        }
        return CommandResult.Json(o.toString())
    }

    /** Troca o canal; com o GoatTV atrás de outra app (ou fechado), abre-o e tenta outra vez até ~12 s. */
    private suspend fun play(key: String?): CommandResult {
        if (key.isNullOrEmpty() || key.length > 1000) return CommandResult.Failed("bad_key")
        val arg = JSONObject().put("key", key).toString()
        var result = bridge(PLAY, key)
        if ((result as? CommandResult.Failed)?.reason !in setOf("not_in_front", "no_list")) return result
        val goatTv = goatTv() ?: return CommandResult.Failed("no_goattv")
        AutoStart.open(context, goatTv)
        repeat(8) {
            delay(1_500)
            result = bridge(PLAY, key)
            if ((result as? CommandResult.Failed)?.reason !in setOf("not_in_front", "no_list")) return result
        }
        Log.i(TAG, "play: GoatTV not ready ($arg)")
        return result
    }

    private suspend fun openApp(pkg: String?): CommandResult {
        if (pkg.isNullOrEmpty() || pkg.length > 255 || !launchable(pkg)) return CommandResult.Failed("no_app")
        withContext(Dispatchers.Main) { AutoStart.open(context, pkg) }
        return ok()
    }

    /** Pede ao GoatTV (LauncherBridge, só para apps com a mesma assinatura). */
    private suspend fun bridge(method: String, arg: String?): CommandResult = withContext(Dispatchers.IO) {
        val reply = try {
            val pkg = goatTv() ?: return@withContext CommandResult.Failed("no_goattv")
            context.contentResolver.call(Uri.parse("content://$pkg.launcher"), method, arg, null)
        } catch (e: SecurityException) {
            return@withContext CommandResult.Failed("no_goattv")
        } catch (e: IllegalArgumentException) {
            return@withContext CommandResult.Failed("no_goattv")
        } ?: return@withContext CommandResult.Failed("no_goattv")
        reply.getString("json")?.let { CommandResult.Json(it) }
            ?: CommandResult.Failed(reply.getString("error")?.takeIf { REASON.matches(it) } ?: "goattv")
    }

    /** O GoatTV instalado que já tem a LauncherBridge (a versão normal primeiro; as de teste também). */
    private fun goatTv(): String? = PREFERRED.firstOrNull { launchable(it) && hasBridge(it) }

    private fun hasBridge(pkg: String): Boolean =
        runCatching { context.packageManager.resolveContentProvider("$pkg.launcher", 0) != null }.getOrDefault(false)

    private fun label(pkg: String): String? = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrNull()

    private fun ok() = CommandResult.Json("{\"ok\":true}")

    private fun JsonObject.string(key: String): String? = get(key)?.takeIf { it.isJsonPrimitive }?.asString

    companion object {
        private const val TAG = "RemoteCommands"
        private val PREFERRED = listOf("cc.slokker.itv", "cc.slokker.itv.staging", "cc.slokker.itv.debug")
        private const val STATUS = "status"
        private const val CHANNELS = "channels"
        private const val PLAY = "play"
        private val REASON = Regex("[a-z0-9_]{1,32}")
        private val MAC = Regex("[0-9a-f]{2}(:[0-9a-f]{2}){5}")
        private const val MAX_CONTINUE = 20
        private const val IMAGE_WIDTH = 480
        private const val MAX_IMAGE_BYTES = 8L * 1024 * 1024
        private const val MAX_URL = 2048
        /** YouTube on Android TV, Fire TV and SmartTube, in that order. */
        private val YOUTUBE_APPS = listOf(
            "com.google.android.youtube.tv", "com.amazon.firetv.youtube",
            "com.teamsmart.videomanager.tv", "com.liskovsoft.smarttubetv.beta",
        )
        private val JSON = "application/json".toMediaType()
        private val JPEG = "image/jpeg".toMediaType()
    }
}
