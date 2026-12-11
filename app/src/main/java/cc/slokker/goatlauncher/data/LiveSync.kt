package cc.slokker.goatlauncher.data

import android.util.Log
import cc.slokker.goatlauncher.data.api.BackendApi
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import kotlin.random.Random

/** A imagem do ecrã para o site: um JPEG, ou o motivo de não haver (`app`, `locked`, `screensaver`). */
sealed interface ScreenPicture {
    class Jpeg(val bytes: ByteArray) : ScreenPicture
    class Unavailable(val reason: String) : ScreenPicture
}

/**
 * As mudanças da conta ao vivo: com a TV acordada e ligada a uma conta, fica à espera no servidor ([LiveWait]). Quando o
 * site ou outra TV grava, sincroniza logo (em vez de só ao voltar ao ecrã inicial, de 5 em 5 minutos); quando a pessoa
 * pede "Tirar da TV" no site, manda a imagem do ecrã inicial ([capture]) ou o motivo de não poder.
 */
class LiveSync(
    /** O cliente da espera (tempo de leitura de 70 s). */
    private val waitApi: BackendApi,
    private val api: BackendApi,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope,
    /** A TV está acordada (com o ecrã ligado; o protetor de ecrã conta como acordada). */
    private val awake: () -> Boolean,
    private val capture: suspend () -> ScreenPicture,
    /** Um pedido do GoatRemote fora de casa (id, nome, argumentos), ver RemoteCommands. */
    private val command: suspend (String, String, JsonObject?) -> Unit = { _, _, _ -> },
    private val random: () -> Double = { Random.nextDouble() },
) {
    private var job: Job? = null
    /** Os pedidos de imagem já respondidos (os ids só servem uma vez; um que falhou a enviar não se repete). */
    private val answered = ArrayDeque<String>()

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch { loop() }
    }

    private suspend fun loop() {
        var failures = 0
        while (true) {
            val token = settings.session.value?.token
            val revs = settings.revisions()
            // Sem conta, sem as revisões (a primeira leitura ainda não acabou, ou servidor antigo) ou a dormir.
            if (token == null || revs == null || !awake()) {
                delay(IDLE_MS)
                continue
            }
            val (status, body) = try {
                val res = waitApi.waitChanges(revs.first, revs.second)
                res.code() to res.body()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                -1 to null
            }
            if (status != 204) Log.i(TAG, "wait: $status")
            when (LiveWait.next(status)) {
                LiveWait.Next.CHANGED -> {
                    failures = 0
                    val request = body?.get("screenshot_request")?.takeIf { it.isJsonPrimitive }?.asString
                    var fresh = request != null && request !in answered
                    if (fresh) {
                        remember(request!!)
                        scope.launch { answer(request) }
                    }
                    // Um pedido do GoatRemote (um por resposta; pede-se logo outra vez, pode haver mais).
                    val remote = body?.get("remote_command")?.takeIf { it.isJsonObject }?.asJsonObject
                    val remoteId = remote?.get("id")?.takeIf { it.isJsonPrimitive }?.asString
                    val remoteName = remote?.get("name")?.takeIf { it.isJsonPrimitive }?.asString
                    if (remoteId != null && remoteName != null && remoteId !in answered) {
                        remember(remoteId)
                        fresh = true
                        val args = remote.get("args")?.takeIf { it.isJsonObject }?.asJsonObject
                        scope.launch { command(remoteId, remoteName, args) }
                    }
                    val changed = body.long("account_rev") != revs.first || body.long("device_rev") != revs.second
                    if (changed) settings.sync()
                    // Nada de novo para fazer (a leitura falhou, ou só um pedido já respondido): o servidor responderia
                    // logo outra vez.
                    if (!fresh && settings.revisions() == revs) delay(LiveWait.retryDelayMs(1, random()))
                }
                LiveWait.Next.AGAIN -> failures = 0
                LiveWait.Next.STOP -> {
                    // 404: servidor antigo, fica como antes. 401: a TV saiu da conta. 403: até haver outra sessão.
                    if (status == 404) return
                    if (status == 401) settings.rejected(token)
                    while (settings.session.value?.token == token) delay(IDLE_MS)
                }
                LiveWait.Next.RETRY -> delay(LiveWait.retryDelayMs(++failures, random()))
            }
        }
    }

    private fun remember(id: String) {
        answered.addLast(id)
        while (answered.size > 20) answered.removeFirst()
    }

    /** Responde ao pedido de imagem [id]: o JPEG, ou o motivo. 410 (já expirou ou foi usado) ignora-se. */
    private suspend fun answer(id: String) {
        val picture = runCatching { capture() }.getOrElse { ScreenPicture.Unavailable("app") }
        val code = try {
            when (picture) {
                is ScreenPicture.Jpeg -> api.putScreenshot(id, null, picture.bytes.toRequestBody(JPEG))
                is ScreenPicture.Unavailable ->
                    api.putScreenshot(id, "unavailable; reason=${picture.reason}", ByteArray(0).toRequestBody(null))
            }.code()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "screenshot: ${e.message}")
            return
        }
        val what = (picture as? ScreenPicture.Jpeg)?.let { "${it.bytes.size / 1024} KB" } ?: (picture as ScreenPicture.Unavailable).reason
        Log.i(TAG, "screenshot ($what): $code")
    }

    private fun JsonObject?.long(key: String): Long? = this?.get(key)?.takeIf { it.isJsonPrimitive }?.asLong

    private companion object {
        const val TAG = "LiveSync"
        /** Sem nada por que esperar (sem conta, a dormir): volta a ver de tanto em tanto. */
        const val IDLE_MS = 10_000L
        val JPEG = "image/jpeg".toMediaType()
    }
}
