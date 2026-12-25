package cc.slokker.goatlauncher.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log

/** Intents do sistema usados pelo ecrã inicial. */
object SystemIntents {
    private const val GLOBAL_SEARCH = "android.search.action.GLOBAL_SEARCH"

    /** Pesquisa do sistema (Google / Assistente), se a TV tiver. Ver os <queries> do manifesto. */
    fun search(context: Context): Intent? =
        listOf(Intent(GLOBAL_SEARCH), Intent(Intent.ACTION_ASSIST))
            .firstOrNull { it.resolveActivity(context.packageManager) != null }
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Abre as definições de rede (Wi-Fi e cabo, no Android TV ficam no mesmo ecrã); senão as do Android. */
    fun openNetworkSettings(context: Context): Boolean =
        listOf(Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS)
            .any { start(context, Intent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    fun accessibilitySettings(): Intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun androidSettings(): Intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Onde se escolhe o protetor de ecrã; se a TV não tiver esse ecrã, as definições do Android. */
    fun openScreensaverSettings(context: Context): Boolean =
        listOf(Settings.ACTION_DREAM_SETTINGS, Settings.ACTION_DISPLAY_SETTINGS, Settings.ACTION_SETTINGS)
            .any { start(context, Intent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    fun appInfo(pkg: String): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", pkg, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Pedido do sistema para desinstalar [pkg] (o Android pede confirmação). */
    fun uninstall(pkg: String): Intent =
        Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * [url] num browser desta TV, se houver um (muitas TVs não têm). As TVs com os "stubs" do Android TV respondem a
     * tudo com um aviso de "nenhuma app": esses não contam. Ver os <queries> do manifesto.
     */
    fun browser(context: Context, url: String): Intent? =
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
            .takeIf { it.resolveActivity(context.packageManager)?.packageName?.let { pkg -> pkg !in NO_BROWSER } == true }
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Os pacotes que "abrem" um endereço só para dizer que não há browser. (O "android" é o ecrã de escolha, quando há
     * vários browsers: esse conta.)
     */
    private val NO_BROWSER = setOf("com.android.tv.frameworkpackagestubs")

    /**
     * [url] (http ou https) na app desta TV que o abre: os do YouTube na app do YouTube em uso (ver YouTubeLinks). null se
     * nenhuma o abrir. [launchable]: se uma app se pode abrir (está instalada).
     */
    fun link(context: Context, url: String, launchable: (String) -> Boolean): Intent? {
        fun view(link: String, app: String? = null) =
            Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).setPackage(app)
        // As apps que o podem abrir (a mesma regra do startActivity).
        fun opensWith(intent: Intent): List<String> =
            runCatching { context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY) }.getOrDefault(emptyList())
                .map { it.activityInfo.packageName }.distinct()

        val youtube = YouTubeLinks.pick(url) { app, link -> launchable(app) && opensWith(view(link, app)).isNotEmpty() }
        val intent = if (youtube == null) view(url) else view(youtube.second, youtube.first)
        val target = opensWith(intent)
        if (target.isEmpty()) return null
        if (intent.`package` == null && target.size == 1) intent.setPackage(target[0])
        return intent
    }

    /** O filme de [link] na app que [launch] abre (ver MovieApp). */
    fun movie(context: Context, launch: Intent?, link: MovieLink): Intent? {
        val component = launch?.component ?: return null
        val intent = Intent(Intent.ACTION_VIEW, link.uri?.let(Uri::parse)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).setPackage(component.packageName)
        link.extras.forEach { (name, value) -> intent.putExtra(name, value) }
        // Um endereço que a app não declara (a pesquisa da Netflix), ou nenhum (o RealFin): à atividade que ela abre sempre.
        val declared = link.uri != null && intent.resolveActivity(context.packageManager) != null
        return if (declared) intent else intent.setComponent(component)
    }

    /** Abre [intent]; devolve false se não houver quem o abra ou a app recusar. */
    fun start(context: Context, intent: Intent?): Boolean {
        if (intent == null) return false
        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            Log.w("SystemIntents", "Sem atividade para $intent")
            false
        } catch (e: SecurityException) {
            Log.w("SystemIntents", "Recusado: $intent", e)
            false
        }
    }
}
