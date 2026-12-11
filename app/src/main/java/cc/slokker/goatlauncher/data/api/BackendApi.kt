package cc.slokker.goatlauncher.data.api

import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import retrofit2.Response
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

const val BACKEND_URL = "https://thegoat.systems/"

/** A política de privacidade (pública) e o apagar da conta: o site pede o login ele próprio, o token nunca vai no endereço. */
const val PRIVACY_URL = "${BACKEND_URL}privacy"
const val DELETE_ACCOUNT_URL = "${BACKEND_URL}account/delete"

/** Para dúvidas sobre a privacidade ou a conta. */
const val CONTACT_EMAIL = "contact.goathings@gmail.com"

/** Nome desta app na conta Slokker (cada TV fica registada como um dispositivo do Launcher). */
const val BACKEND_APP = "launcher"

/**
 * API da conta Slokker para o GoatLauncher. O login do dispositivo só dá acesso às definições do Launcher
 * (as listas da GoatTV respondem 403). O token vai em `Authorization: <token>` (ver AppContainer).
 */
interface BackendApi {
    @POST("api/devices/start")
    suspend fun deviceStart(@Body body: DeviceStartRequest): DeviceStartResponse

    @POST("api/devices/poll")
    suspend fun devicePoll(@Body body: DevicePollRequest): Response<DevicePollResponse>

    /** Um relatório para a zona admin do site (ver BugReport); com o token, fica ligado à conta. Responde `{id, created_at}`. */
    @POST("api/reports")
    suspend fun sendReport(@Body body: JsonObject): Response<JsonObject>

    /** Renova o token do dispositivo. 401/404: a TV foi desligada na conta. */
    @POST("api/collections/devices/auth-refresh")
    suspend fun authRefresh(): AuthRefreshResponse

    /**
     * Desliga esta TV da conta no servidor: apaga o registo do dispositivo (o token e a renovação deixam de servir;
     * as outras TVs não mudam). Responde sempre 204, mesmo com um token inválido. O token vai à parte porque,
     * quando isto sai, a sessão local já foi apagada (ver AppContainer.logoutDevice).
     */
    @POST("api/devices/logout")
    suspend fun deviceLogout(@Header("Authorization") token: String): Response<Unit>

    /**
     * `{account, account_rev, device, device_rev}`; com [etag] (o `ETag` da última resposta), 304 sem corpo quando
     * nada mudou.
     */
    @GET("api/launcher/settings")
    suspend fun settings(@Header("If-None-Match") etag: String?): Response<JsonObject>

    /**
     * Grava `account_merge` / `device_merge` (JSON Merge Patch) com `account_rev` / `device_rev`, ou `account` /
     * `device` inteiros (servidores antigos). 200 e 409 trazem o estado atual, com as revisões.
     */
    @PATCH("api/launcher/settings")
    suspend fun updateSettings(@Body body: JsonObject): Response<JsonObject>

    /** O índice das apps desta TV, para o site. Responde `{hash, apps, missing: [pacotes sem ícone]}`. */
    @PUT("api/launcher/apps")
    suspend fun putApps(@Body body: JsonObject): Response<JsonObject>

    /**
     * O banner ou ícone (PNG, até 1024×1024 e 200 KB) de uma app do último índice; o SHA-1 tem de ser o `icon_hash`
     * dela. Maior: 400 `icon_too_big`.
     */
    @PUT("api/launcher/apps/{package}/icon")
    suspend fun putAppIcon(@Path("package") pkg: String, @Body png: RequestBody): Response<JsonObject>

    /**
     * Espera até a conta mudar: 200 `{account_rev, device_rev, screenshot_request?}` logo que uma revisão é outra ou há
     * um pedido de imagem do ecrã à espera; 204 aos 55 s. Vai pelo `AppContainer.backendWait` (ver LiveWait).
     */
    @GET("api/launcher/wait")
    suspend fun waitChanges(@Query("account_rev") accountRev: Long, @Query("device_rev") deviceRev: Long): Response<JsonObject>

    /**
     * A imagem do ecrã inicial pedida no site ([request]: o id do pedido, só serve uma vez): um JPEG até 300 KB, ou o
     * corpo vazio com [unavailable] (`unavailable; reason=app|locked|screensaver`). 410: o pedido expirou ou já foi usado.
     */
    @PUT("api/launcher/screenshot")
    suspend fun putScreenshot(
        @Query("request") request: String,
        @Header("X-Goat-Screenshot") unavailable: String?,
        @Body body: RequestBody,
    ): Response<JsonObject>

    /**
     * A resposta a um pedido do GoatRemote fora de casa ([request]: o id do `remote_command`, só serve uma vez): JSON até
     * 256 KB, JPEG até 300 KB, ou o corpo vazio com [failed] (`failed; reason=<a-z0-9_>`). 410: expirou ou já foi usado.
     */
    @PUT("api/launcher/command")
    suspend fun putCommand(
        @Query("request") request: String,
        @Header("X-Goat-Command") failed: String?,
        @Body body: RequestBody,
    ): Response<JsonObject>
}

// Todos os campos são anuláveis: o Gson não respeita a nulidade do Kotlin.

data class DeviceStartRequest(val app: String, @SerializedName("device_name") val deviceName: String)

data class DeviceStartResponse(
    val code: String?,
    @SerializedName("device_secret") val deviceSecret: String?,
    @SerializedName("verification_url") val verificationUrl: String?,
    @SerializedName("verification_url_complete") val verificationUrlComplete: String?,
    @SerializedName("expires_in") val expiresIn: Int?,
    val interval: Int?,
)

data class DevicePollRequest(@SerializedName("device_secret") val deviceSecret: String)

data class DevicePollResponse(val status: String?, val token: String?, val device: BackendDevice?, val user: BackendUser?)

/** Esta TV, tal como aparece em thegoat.systems/conta → Dispositivos. */
data class BackendDevice(val id: String?, val name: String?, val app: String?)

data class BackendUser(val id: String?, val email: String?)

data class AuthRefreshResponse(val token: String?, val record: JsonObject?)

