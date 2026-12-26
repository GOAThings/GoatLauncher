package cc.slokker.goatlauncher.ui.settings

import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.HomeGuardService
import cc.slokker.goatlauncher.data.AccountSettings
import cc.slokker.goatlauncher.data.ApodFeed
import cc.slokker.goatlauncher.data.TmdbFeed
import cc.slokker.goatlauncher.data.DeviceSettings
import cc.slokker.goatlauncher.data.SystemIntents
import cc.slokker.goatlauncher.data.Wallpaper
import cc.slokker.goatlauncher.data.Themes
import cc.slokker.goatlauncher.data.VideoWallpapers
import cc.slokker.goatlauncher.data.WikimediaFeed
import cc.slokker.goatlauncher.ui.LauncherViewModel
import cc.slokker.goatlauncher.ui.Strings
import cc.slokker.goatlauncher.ui.common.GlassRow
import cc.slokker.goatlauncher.ui.common.GoatIcons
import cc.slokker.goatlauncher.ui.common.Toggle
import cc.slokker.goatlauncher.ui.home.FocusEffectKind
import cc.slokker.goatlauncher.ui.home.HomeStyle
import cc.slokker.goatlauncher.ui.state.UpdateState
import cc.slokker.goatlauncher.ui.theme.GoatColors
import cc.slokker.goatlauncher.ui.theme.GoatShapes

/*
 * As linhas das páginas de definições "de valores" (Aparência, Fundo, Apps, Modo ambiente, Ao ligar, Geral, Controlo
 * parental e a página principal), cada uma descrita uma vez, pela ordem em que aparecem. SettingsList desenha-as.
 *
 * Uma definição nova (depois do campo em LauncherSettings) é uma entrada aqui e os seus textos:
 *     toggle("nav_sounds", Page.General, Strings::navSounds, hint = Strings::navSoundsHint,
 *         read = { it.account.navSounds }, write = account { a, on -> a.copy(navSounds = on) })
 * Uma página nova é uma entrada em Page (pai e título) e as suas linhas aqui. As linhas que não são um valor
 * (listas de apps, o código, a pesquisa de cidades…) são `custom` ou uma página à parte (ver SettingsScreen).
 */

/**
 * As definições como estão: as da conta (iguais em todas as TVs) e as desta TV. É o que as linhas leem.
 * [newVersion]: a versão nova por instalar, que é a primeira linha de todas (ver UpdatesController.newVersion).
 */
internal data class SettingsValues(val account: AccountSettings, val device: DeviceSettings, val newVersion: String? = null)

/** Como uma linha muda as definições: a conta ou esta TV, com o valor escolhido. */
internal class Write<T> private constructor(
    private val account: ((AccountSettings, T) -> AccountSettings)?,
    private val device: ((DeviceSettings, T) -> DeviceSettings)?,
) {
    /** O que [value] faz a [values] (para os testes). */
    fun apply(values: SettingsValues, value: T) = values.copy(
        account = account?.invoke(values.account, value) ?: values.account,
        device = device?.invoke(values.device, value) ?: values.device,
    )

    fun send(vm: LauncherViewModel, value: T) {
        account?.let { change -> vm.updateAccount { change(it, value) } }
        device?.let { change -> vm.updateDevice { change(it, value) } }
    }

    companion object {
        fun <T> account(change: (AccountSettings, T) -> AccountSettings) = Write(change, null)
        fun <T> device(change: (DeviceSettings, T) -> DeviceSettings) = Write(null, change)
    }
}

/** O que uma linha tem à mão ao desenhar-se. */
internal class SettingsScope(
    val vm: LauncherViewModel,
    val values: SettingsValues,
    val s: Strings,
    val context: Context,
    val onPage: (Page) -> Unit,
    /** Na coluna das categorias: a linha que leva a [Page] ganhou o foco (o painel da direita mostra-a). */
    val onFocusPage: ((Page) -> Unit)? = null,
    /** Na coluna das categorias: o FocusRequester da linha que leva a cada página (para Voltar regressar a ela). */
    val navRequester: ((Page) -> FocusRequester)? = null,
) {
    val account get() = values.account
    val device get() = values.device
}

/** Uma linha de uma página de definições. [key] é único na página. [visible] diz se aparece agora. */
internal sealed class Setting(val page: Page, val key: String, val visible: (SettingsValues) -> Boolean) {
    /** Recebe o foco ao abrir a página (se for a primeira que o pode receber). */
    open val focusable: Boolean get() = true

    /** Título de secção ("ECRÃ INICIAL"). */
    class Section(page: Page, key: String, val title: (Strings) -> String, visible: (SettingsValues) -> Boolean) :
        Setting(page, key, visible) {
        override val focusable get() = false
    }

    /** Liga/desliga. */
    class Toggle(
        page: Page,
        key: String,
        val title: (Strings) -> String,
        val subtitle: (@Composable SettingsScope.() -> String?)?,
        val read: (SettingsValues) -> Boolean,
        val write: Write<Boolean>,
        visible: (SettingsValues) -> Boolean,
    ) : Setting(page, key, visible)

    /** Um valor de uma lista curta: OK passa ao seguinte. */
    class Cycle<T>(
        page: Page,
        key: String,
        val title: (Strings) -> String,
        val options: (SettingsValues) -> List<T>,
        val read: (SettingsValues) -> T,
        /** O nome de um valor (pode depender das outras definições, ex.: a animação de cada efeito). */
        val label: (SettingsValues, T, Strings) -> String,
        val write: Write<T>,
        visible: (SettingsValues) -> Boolean,
    ) : Setting(page, key, visible)

    /** Uma opção de uma lista (o visto na escolhida). */
    class Choice(
        page: Page,
        key: String,
        val title: (Strings) -> String,
        val subtitle: ((Strings) -> String)?,
        val selected: (SettingsValues) -> Boolean,
        val write: Write<Unit>,
        val leading: (@Composable RowScope.() -> Unit)?,
        visible: (SettingsValues) -> Boolean,
    ) : Setting(page, key, visible)

    /** Leva a outra página ([to]) ou faz [action] (abrir as definições do Android…). */
    class Nav(
        page: Page,
        key: String,
        val title: (Strings) -> String,
        val subtitle: (@Composable SettingsScope.() -> String?)?,
        val icon: (() -> ImageVector)?,
        val accent: Boolean,
        val to: Page?,
        val action: (SettingsScope.() -> Unit)?,
        visible: (SettingsValues) -> Boolean,
    ) : Setting(page, key, visible)

    /** Uma linha à medida (amostras de cores, horas, o estado do serviço…). Recebe o modificador do foco. */
    class Custom(
        page: Page,
        key: String,
        override val focusable: Boolean,
        val content: @Composable SettingsScope.(Modifier) -> Unit,
        visible: (SettingsValues) -> Boolean,
    ) : Setting(page, key, visible)

    /** Um cartão com várias linhas (a página principal). */
    class Group(page: Page, key: String, val rows: List<Setting>, visible: (SettingsValues) -> Boolean) : Setting(page, key, visible)
}

private val Always: (SettingsValues) -> Boolean = { true }

private fun section(page: Page, key: String, title: (Strings) -> String, visible: (SettingsValues) -> Boolean = Always) =
    Setting.Section(page, key, title, visible)

private fun toggle(
    key: String,
    page: Page,
    title: (Strings) -> String,
    hint: ((Strings) -> String)? = null,
    subtitle: (@Composable SettingsScope.() -> String?)? = if (hint != null) {
        { hint(s) }
    } else {
        null
    },
    read: (SettingsValues) -> Boolean,
    write: Write<Boolean>,
    visible: (SettingsValues) -> Boolean = Always,
) = Setting.Toggle(page, key, title, subtitle, read, write, visible)

private fun <T> cycle(
    key: String,
    page: Page,
    title: (Strings) -> String,
    options: (SettingsValues) -> List<T>,
    read: (SettingsValues) -> T,
    label: (T, Strings) -> String = { v, _ -> v.toString() },
    write: Write<T>,
    visible: (SettingsValues) -> Boolean = Always,
    labelIn: (SettingsValues, T, Strings) -> String = { _, v, s -> label(v, s) },
) = Setting.Cycle(page, key, title, options, read, labelIn, write, visible)

private fun choice(
    key: String,
    page: Page,
    title: (Strings) -> String,
    selected: (SettingsValues) -> Boolean,
    write: Write<Unit>,
    hint: ((Strings) -> String)? = null,
    leading: (@Composable RowScope.() -> Unit)? = null,
    visible: (SettingsValues) -> Boolean = Always,
) = Setting.Choice(page, key, title, hint, selected, write, leading, visible)

private fun nav(
    key: String,
    page: Page,
    title: (Strings) -> String,
    to: Page? = null,
    subtitle: (@Composable SettingsScope.() -> String?)? = null,
    icon: (() -> ImageVector)? = null,
    accent: Boolean = false,
    visible: (SettingsValues) -> Boolean = Always,
    action: (SettingsScope.() -> Unit)? = null,
) = Setting.Nav(page, key, title, subtitle, icon, accent, to, action, visible)

private fun custom(
    key: String,
    page: Page,
    focusable: Boolean = true,
    visible: (SettingsValues) -> Boolean = Always,
    content: @Composable SettingsScope.(Modifier) -> Unit,
) = Setting.Custom(page, key, focusable, content, visible)

private fun group(page: Page, key: String, vararg rows: Setting, visible: (SettingsValues) -> Boolean = Always) =
    Setting.Group(page, key, rows.toList(), visible)

private fun <T> account(change: (AccountSettings, T) -> AccountSettings) = Write.account(change)
private fun <T> device(change: (DeviceSettings, T) -> DeviceSettings) = Write.device(change)

// ---- Resumos (a página principal e as páginas dizem o mesmo) ----

/** "Desligado" ou "Depois de 5 min". */
internal fun idleLabel(minutes: Int, s: Strings): String = if (minutes > 0) s.idleAfter(minutes) else s.idleOff

/** A língua escolhida pelo nome (na própria língua), ou "Automática". */
internal fun languageLabel(account: AccountSettings, s: Strings): String {
    val code = Strings.normalize(account.language)
    return Strings.LANGUAGES.firstOrNull { it.first == code }?.second ?: s.languageAuto
}

/** A app que abre ao ligar (pelo nome, se estiver instalada), ou "Nenhuma". */
@Composable
internal fun SettingsScope.autostartLabel(): String {
    val apps by vm.allApps.collectAsStateWithLifecycle()
    return device.autostart?.let { pkg -> apps?.firstOrNull { it.packageName == pkg }?.label ?: pkg } ?: s.autostartNone
}

// ---- O catálogo ----

internal object SettingsCatalog {
    private val main = Page.Main
    private val appearance = Page.Appearance
    private val topBar = Page.TopBar
    private val wallpaper = Page.Wallpaper
    private val apps = Page.Apps
    private val ambient = Page.Ambient
    private val startup = Page.Startup
    private val parental = Page.Parental

    /** As fontes de fotos da secção "Foto do dia" (as da app também rodam). */
    private val PhotosOfTheDay = setOf(Wallpaper.TYPE_WIKIMEDIA, Wallpaper.TYPE_NASA, Wallpaper.TYPE_FREE)

    /**
     * De quanto em quanto tempo muda a imagem do fundo: OK passa ao seguinte (5 min → … → um dia). É uma só definição, que
     * aparece junto da fonte escolhida ([visible]).
     */
    private fun rotateEvery(key: String, visible: (AccountSettings) -> Boolean) =
        cycle(key, wallpaper, Strings::rotateEvery, options = { AccountSettings.WALLPAPER_MINUTES }, visible = { visible(it.account) },
            read = { it.account.wallpaperMinutes }, label = { min, s -> s.rotateInterval(min) },
            write = account { a, min -> a.copy(wallpaperMinutes = min) })

    /** Todas as linhas, página a página, pela ordem do ecrã. */
    val all: List<Setting> = listOf(
        // ---- Página principal: cada secção numa página sua, cada uma com o que está escolhido ----
        // Com uma versão nova por instalar, é a primeira coisa (e o símbolo na roda da barra de cima leva a ela).
        group(
            main, "group_new_version",
            custom("new_version", main) { modifier -> NewVersionRow(modifier) },
            visible = { it.newVersion != null },
        ),
        section(main, "home_screen", Strings::homeScreen),
        group(
            main, "group_home",
            nav("appearance", main, Strings::appearance, Page.Appearance, icon = { GoatIcons.Palette }, accent = true,
                subtitle = { HomeStyle.of(account).label(s) }),
            nav("wallpaper", main, Strings::wallpaper, Page.Wallpaper, icon = { GoatIcons.Image },
                subtitle = { wallpaperName(account.wallpaper, s) }),
            nav("apps", main, Strings::apps, Page.Apps, icon = { GoatIcons.Apps },
                subtitle = { "${s.cardCorners}: ${cornersName(account.cardCorners, s)}" }),
            nav("top_bar", main, Strings::topBar, Page.TopBar, icon = { GoatIcons.Sun },
                subtitle = { if (isFull(values)) null else "${s.clockStyle}: ${clockStyleName(account.clockStyle, s)}" }),
            nav("ambient", main, Strings::idleMode, Page.Ambient, icon = { GoatIcons.Moon }, subtitle = { idleLabel(account.idleMinutes, s) }),
        ),
        section(main, "tv", { "TV" }),
        group(
            main, "group_tv",
            nav("startup", main, Strings::startup, Page.Startup, icon = { GoatIcons.Power }, subtitle = { autostartLabel() }),
            nav("buttons", main, Strings::buttons, Page.Buttons, icon = { GoatIcons.Remote }, subtitle = {
                val n = device.buttons.size
                // Sem o serviço de acessibilidade os botões não chegam ao launcher: diz-se logo.
                when {
                    n == 0 -> s.buttonsNone
                    !HomeGuardService.isEnabled(LocalContext.current) -> "${s.buttonsCount(n)} · ${s.needsGuard}"
                    else -> s.buttonsCount(n)
                }
            }),
            // Só o serviço de acessibilidade a pode desligar, e só no Android 9 ou mais novo.
            nav("sleep_timer", main, Strings::sleepTimer, Page.SleepTimer, icon = { GoatIcons.Timer },
                visible = { Build.VERSION.SDK_INT >= Build.VERSION_CODES.P },
                subtitle = {
                    val timer by vm.sleepTimer.collectAsStateWithLifecycle()
                    sleepTimerLabel(timer, account.clock24h, s)
                }),
            nav("parental", main, Strings::parental, icon = { GoatIcons.Lock },
                subtitle = { if (device.pin == null) s.parentalOff else s.parentalOn(device.locked.size) },
                action = { if (device.pin == null) onPage(Page.PinSetup) else vm.withParentalUnlocked { onPage(Page.Parental) } }),
        ),
        section(main, "general", Strings::general),
        group(
            main, "group_general",
            nav("account", main, Strings::account, Page.Account, icon = { GoatIcons.Person }, subtitle = {
                val session by vm.session.collectAsStateWithLifecycle()
                session?.let { s.linkedAs(it.email) } ?: s.linkAccountHint
            }),
            nav("language", main, Strings::language, Page.Language, icon = { GoatIcons.Translate }, subtitle = { languageLabel(account, s) }),
            // Onde fica a TV: para o tempo e para o dia e a noite.
            nav("location", main, Strings::location, Page.Location, icon = { GoatIcons.Place },
                subtitle = { device.location?.name ?: vm.ipCity()?.let(s::locationAutoCity) ?: s.locationAuto }),
            custom("update", main) { modifier -> UpdateRow(modifier) },
            nav("report", main, Strings::sendReport, Page.Report, icon = { GoatIcons.ArrowUp }, subtitle = {
                val report by vm.report.collectAsStateWithLifecycle()
                reportStatus(report, s)
            }),
            nav("android_settings", main, Strings::androidSettings, icon = { GoatIcons.Settings },
                action = { if (!SystemIntents.start(context, SystemIntents.androidSettings())) vm.toast(s.cantOpen) }),
        ),

        // ---- Aparência: os temas, a disposição, o estilo do "Continuar a ver" e o tamanho do texto ----
        // Um tema muda várias definições de uma vez; mudar uma delas depois passa a "Personalizado".
        section(appearance, "themes", Strings::themes),
    ) + Themes.ALL.map { theme ->
        choice("theme_${theme.id}", appearance, { s -> themeName(theme.id, s) }, hint = { s -> themeHint(theme.id, s) },
            selected = { Themes.current(it.account)?.id == theme.id },
            write = account { a, _ -> theme.apply(a) })
    } + listOf(
        choice("theme_custom", appearance, Strings::themeCustom, hint = Strings::themeCustomHint,
            visible = { Themes.current(it.account) == null }, selected = { true }, write = account { a, _ -> a }),
        // O tema Apple TV é o dos filmes da semana, que precisam da chave do utilizador: diz-se logo onde se põe.
        nav("films_key", appearance, Strings::moviesThisWeek, Page.TmdbKey, subtitle = { s.tmdbNeedsKey },
            visible = { isFull(it) && it.account.tmdbKey == null }),
        section(appearance, "layout", Strings::layout),
        choice("layout_android", appearance, { HomeStyle.ANDROID_TV_NAME }, hint = Strings::layoutAndroidHint,
            selected = { it.account.layout == AccountSettings.LAYOUT_ANDROID },
            write = account { a, _ -> a.copy(layout = AccountSettings.LAYOUT_ANDROID, fullAppleTv = false) }),
        choice("layout_apple", appearance, { HomeStyle.APPLE_TV_NAME }, hint = Strings::layoutAppleHint,
            selected = { !isAndroid(it) && !isFull(it) },
            write = account { a, _ -> a.copy(layout = AccountSettings.LAYOUT_APPLE_TV, fullAppleTv = false) }),
        choice("layout_apple_full", appearance, Strings::layoutAppleFull, hint = Strings::layoutAppleFullHint,
            selected = ::isFull, write = account { a, _ -> a.withFullAppleTv() }),
        // O "Continuar a ver" logo a seguir à disposição: na Android escolhe-se o estilo (ou desliga-se); a Apple TV
        // tem sempre os cartões grandes, por isso só se liga ou desliga.
        section(appearance, "continue_style", Strings::continueStyle, visible = ::isAndroid),
    ) + HomeStyle.ANDROID.map { style ->
        choice(style.continueStyle!!, appearance, style::styleLabel, visible = ::isAndroid,
            selected = { it.account.continueShown && it.account.continueStyle == style.continueStyle },
            write = account { a, _ -> a.withContinueWatching(true, style.continueStyle) })
    } + listOf(
        choice("continue_off", appearance, Strings::idleOff, visible = ::isAndroid,
            selected = { !it.account.continueShown }, write = account { a, _ -> a.withContinueWatching(false) }),
        toggle("continue_watching", appearance, Strings::continueWatching, hint = Strings::continueWatchingHint,
            visible = { !isAndroid(it) }, read = { it.account.continueShown },
            write = account { a, on -> a.withContinueWatching(on) }),
        custom("continue_or_movies", appearance, focusable = false, visible = { it.account.showsMovies }) { _ -> Note(s.moviesOrContinue) },
        section(appearance, "legibility", Strings::legibility),
        cycle("text_size", appearance, Strings::textSize, options = { AccountSettings.TEXT_SIZES },
            read = { it.account.textSize }, label = ::textSizeName,
            write = account { a, t -> a.copy(textSize = t) }),

        // ---- Relógio e barra de cima ----
        toggle("clock_24h", topBar, Strings::clock24h, read = { it.account.clock24h }, write = account { a, on -> a.copy(clock24h = on) }),
        // O tema Apple TV só tem as horas e a roda: o resto da barra não aparece, e diz-se porquê.
        custom("top_bar_full", topBar, focusable = false, visible = ::isFull) { _ -> Note(s.topBarFullHint) },
        cycle("clock_style", topBar, Strings::clockStyle, visible = ::hasTopBar, options = { AccountSettings.CLOCK_STYLES },
            read = { it.account.clockStyle }, label = ::clockStyleName,
            write = account { a, c -> a.copy(clockStyle = c) }),
        toggle("greeting", topBar, Strings::greeting, visible = ::hasTopBar, read = { it.account.showGreeting },
            write = account { a, on -> a.copy(showGreeting = on) }),
        toggle("weather", topBar, Strings::weather, visible = ::hasTopBar, read = { it.account.showWeather },
            write = account { a, on -> a.copy(showWeather = on) }),
        // Os botões da barra de cima (as Definições ficam sempre).
        toggle("night_button", topBar, Strings::nightButton, visible = ::hasTopBar, read = { it.account.showNightButton },
            write = account { a, on -> a.copy(showNightButton = on) }),
        toggle("network_button", topBar, Strings::networkButton, visible = ::hasTopBar, read = { it.account.showNetworkButton },
            write = account { a, on -> a.copy(showNetworkButton = on) }),

        // ---- Fundo: fotos do dia, as fotos e os vídeos da app, as imagens da box, e como fica por trás ----
        section(wallpaper, "photos_of_the_day", Strings::photosOfTheDay),
        choice("wikimedia", wallpaper, { WIKIMEDIA_NAME }, hint = Strings::wikimediaHint,
            selected = { it.account.wallpaper.type == Wallpaper.TYPE_WIKIMEDIA },
            write = account { a, _ -> a.copy(wallpaper = Wallpaper(Wallpaper.TYPE_WIKIMEDIA, WikimediaFeed.ID)) }),
        choice("nasa", wallpaper, { NASA_NAME }, hint = Strings::nasaHint,
            selected = { it.account.wallpaper.type == Wallpaper.TYPE_NASA },
            write = account { a, _ -> a.copy(wallpaper = Wallpaper(Wallpaper.TYPE_NASA, ApodFeed.ID)) }),
        // 12 fotos em domínio público ou CC0 (do Wikimedia Commons), que vão trocando.
        choice("free_photos", wallpaper, Strings::builtinPhotos, hint = Strings::builtinPhotosHint,
            selected = { it.account.wallpaper.type == Wallpaper.TYPE_FREE },
            write = account { a, _ -> a.copy(wallpaper = Wallpaper.FREE) }),
        // OK passa à seguinte: qualquer → Full HD → 2K → 4K → qualquer.
        cycle("photo_min_width", wallpaper, Strings::minWidth, options = { AccountSettings.PHOTO_MIN_WIDTHS },
            visible = { it.account.wallpaper.type == Wallpaper.TYPE_WIKIMEDIA || it.account.wallpaper.type == Wallpaper.TYPE_NASA },
            read = { it.account.photoMinWidth }, label = ::resolutionName,
            write = account { a, px -> a.copy(photoMinWidth = px) }),
        rotateEvery("wallpaper_minutes") { it.wallpaper.type in PhotosOfTheDay },
        // ---- Os filmes da semana, a app que os abre e a chave ----
        section(wallpaper, "movies", { "TMDB" }),
        // Os fundos dos filmes mais vistos da semana (TMDB), com a chave do próprio utilizador: sem ela, abre a página da chave.
        custom("tmdb_movies", wallpaper) { modifier ->
            val on = account.showsMovies
            val hasKey = account.tmdbKey != null
            GlassRow(
                title = s.moviesThisWeek,
                subtitle = if (hasKey) s.moviesThisWeekHint else s.tmdbNeedsKey,
                onClick = { if (hasKey) vm.setWallpaper(Wallpaper(Wallpaper.TYPE_TMDB, TmdbFeed.ID)) else onPage(Page.TmdbKey) },
                trailing = { if (on) CheckMark() else if (!hasKey) Chevron() },
                modifier = modifier,
            )
        },
        // Só com uma app nesta TV que saiba abrir um filme.
        custom("movie_app", wallpaper, visible = ::hasFilms) { modifier ->
            val apps by vm.movieApps.collectAsStateWithLifecycle()
            val chosen by vm.movieApp.collectAsStateWithLifecycle()
            if (apps.isNotEmpty()) {
                GlassRow(
                    title = s.playMoviesIn,
                    subtitle = chosen?.label ?: s.movieAppAsk,
                    onClick = { onPage(Page.MovieApp) },
                    trailing = { Chevron() },
                    modifier = modifier,
                )
            }
        },
        rotateEvery("movies_minutes") { it.showsMovies },
        custom("tmdb_key", wallpaper, visible = { it.account.tmdbKey != null }) { modifier ->
            GlassRow(
                title = s.tmdbKey,
                subtitle = account.tmdbKey?.hint.orEmpty(),
                onClick = { onPage(Page.TmdbKey) },
                trailing = { Chevron() },
                modifier = modifier,
            )
        },
        custom("movies_or_continue", wallpaper, focusable = false, visible = { it.account.tmdbKey != null }) { _ -> Note(s.moviesOrContinue) },
        // ---- Vídeo: em ciclo, sem som; descarrega-se ao ser escolhido. O tema Apple TV só tem imagens paradas ----
        section(wallpaper, "video", Strings::videoSection, visible = ::hasVideos),
    ) + VideoWallpapers.ALL.map { video ->
        choice("video_${video.id}", wallpaper, video.title, hint = { "${video.author} · ${video.license}" }, visible = ::hasVideos,
            selected = { it.account.wallpaper.isVideo && it.account.wallpaper.value == video.id },
            write = account { a, _ -> a.copy(wallpaper = Wallpaper(Wallpaper.TYPE_VIDEO, video.id)) },
            leading = {
                AsyncImage(
                    VideoWallpapers.posterUrl(video, 330),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp, 36.dp)
                        .clip(GoatShapes.Small)
                        .background(Color.White.copy(alpha = 0.1f))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), GoatShapes.Small),
                )
            })
    } + listOf(
        custom("box_video", wallpaper, visible = ::hasVideos) { modifier ->
            val current = account.wallpaper
            val isFile = current.isVideo && VideoWallpapers.isFile(current.value)
            GlassRow(
                title = s.boxVideo,
                subtitle = if (isFile) wallpaperName(current, s) else s.boxVideoHint,
                leading = { Icon(GoatIcons.Folder, null, Modifier.size(20.dp)) },
                onClick = { onPage(Page.WallpaperVideoFiles) },
                trailing = { if (isFile) CheckMark() else Chevron() },
                modifier = modifier,
            )
        },
        custom("video_link", wallpaper, visible = ::hasVideos) { modifier ->
            val current = account.wallpaper
            val isLink = current.isVideo && VideoWallpapers.isLink(current.value)
            GlassRow(
                title = s.videoLink,
                subtitle = if (isLink) wallpaperName(current, s) else s.videoLinkHint,
                leading = { Icon(GoatIcons.Link, null, Modifier.size(20.dp)) },
                onClick = { onPage(Page.WallpaperVideoLink) },
                trailing = { if (isLink) CheckMark() else Chevron() },
                modifier = modifier,
            )
        },
        toggle("video_pause_browse", wallpaper, Strings::videoPauseBrowse, hint = Strings::videoPauseBrowseHint,
            visible = { it.account.wallpaper.isVideo }, read = { it.account.videoPauseBrowse },
            write = account { a, on -> a.copy(videoPauseBrowse = on) }),
        toggle("video_home_only", wallpaper, Strings::videoHomeOnly, hint = Strings::videoHomeOnlyHint,
            visible = { it.account.wallpaper.isVideo }, read = { it.account.videoHomeOnly },
            write = account { a, on -> a.copy(videoHomeOnly = on) }),
        // ---- As imagens da box: uma imagem (copiada para a app), uma pasta inteira, ou do gestor de ficheiros ----
        section(wallpaper, "your_images", Strings::yourImages),
        custom("box_images", wallpaper) { modifier ->
            val current = account.wallpaper
            val isImage = current.type == Wallpaper.TYPE_FILE || current.type == Wallpaper.TYPE_URL || current.type == Wallpaper.TYPE_FOLDER
            GlassRow(
                title = s.boxImages,
                subtitle = if (isImage) wallpaperName(current, s) else s.boxImagesHint,
                leading = { Icon(GoatIcons.Folder, null, Modifier.size(20.dp)) },
                onClick = { onPage(Page.WallpaperFiles) },
                trailing = { if (isImage) CheckMark() else Chevron() },
                modifier = modifier,
            )
        },
        custom("file_manager", wallpaper) { modifier ->
            val canBrowseSystem = remember { Intent(Intent.ACTION_GET_CONTENT).setType("image/*").resolveActivity(context.packageManager) != null }
            val systemPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let(vm::setWallpaperFromImage) }
            if (canBrowseSystem) {
                GlassRow(
                    title = s.fileManager,
                    leading = { Icon(GoatIcons.Image, null, Modifier.size(20.dp)) },
                    onClick = { systemPicker.launch("image/*") },
                    modifier = modifier,
                )
            }
        },
        rotateEvery("folder_minutes") { it.wallpaper.type == Wallpaper.TYPE_FOLDER },
        // ---- Legibilidade: escurecer e desfocar o fundo, para o texto e os cartões se lerem melhor ----
        section(wallpaper, "legibility", Strings::legibility),
        cycle("wallpaper_dim", wallpaper, Strings::wallpaperDim, options = { AccountSettings.DIM_LEVELS.toList() },
            read = { it.account.wallpaperDim }, label = ::dimName,
            write = account { a, level -> a.copy(wallpaperDim = level) }),
        toggle("wallpaper_blur", wallpaper, Strings::wallpaperBlur, hint = Strings::wallpaperBlurHint,
            read = { it.account.wallpaperBlur }, write = account { a, on -> a.copy(wallpaperBlur = on) }),
        toggle("night_auto", wallpaper, Strings::nightAuto, read = { it.account.nightAuto },
            write = account { a, on -> a.copy(nightAuto = on) },
            // Com a localização, do pôr ao nascer do sol de hoje; sem ela, a hora fixa.
            subtitle = {
                val sun by vm.sunTimes.collectAsStateWithLifecycle()
                sun?.let { (rise, set) -> s.nightAutoSun(sunClock(set, s, account.clock24h), sunClock(rise, s, account.clock24h)) }
                    ?: s.nightAutoHint
            }),

        // ---- Apps: as que se veem, os cartões delas (quantos por linha, cantos, nome, fundo) e o que tem o foco ----
        nav("hidden_apps", apps, Strings::hiddenApps, Page.HiddenApps, subtitle = { s.hiddenCount(device.hidden.size) }),
        toggle("other_apps", apps, Strings::otherApps, hint = Strings::otherAppsHint,
            read = { it.device.otherApps }, write = device { d, on -> d.copy(otherApps = on) }),
        // Os cartões das apps: quantos por linha na grelha (Apps) e os cantos (o efeito de foco segue-os).
        section(apps, "cards", Strings::cards),
        cycle("dock_apps", apps, Strings::dockApps, options = { AccountSettings.DOCK_APPS_OPTIONS },
            read = { it.account.dockApps }, label = { n, _ -> n.toString() },
            write = account { a, n -> a.copy(dockApps = n) }),
        cycle("apps_columns", apps, Strings::appsPerRow, options = { AccountSettings.APPS_COLUMNS_OPTIONS },
            read = { it.account.appsColumns }, label = { n, _ -> n.toString() },
            write = account { a, n -> a.copy(appsColumns = n) }),
        cycle("card_corners", apps, Strings::cardCorners, options = { AccountSettings.CORNERS },
            read = { it.account.cardCorners }, label = ::cornersName,
            write = account { a, c -> a.copy(cardCorners = c) }),
        toggle("app_name", apps, Strings::showAppName, read = { it.account.showAppName }, write = account { a, on -> a.copy(showAppName = on) }),
        custom("icon_background", apps) { _ ->
            IconBackgroundRow(account.iconBackground, onPick = { spec -> vm.updateAccount { it.copy(iconBackground = spec) } })
        },
        // O cartão com foco: o efeito, a animação e a cor.
        section(apps, "focused_card", Strings::focusedCard),
        // OK passa ao efeito seguinte (pela ordem de FOCUS_EFFECTS, e volta ao primeiro); a pré-visualização ao lado mostra-o.
        cycle("focus_effect", apps, Strings::focusEffect, options = { FocusEffectKind.entries },
            read = { FocusEffectKind.of(it.account.focusEffect) }, label = { kind, s -> kind.label(s) },
            write = account { a, kind -> a.copy(focusEffect = kind.id) }),
        // Cada efeito tem as suas animações (o vidro tem o brilho a passar e mais nenhuma).
        cycle("focus_animation", apps, Strings::focusAnimation,
            visible = { effectOf(it).animations.isNotEmpty() }, options = { effectOf(it).animations },
            read = { effectOf(it).animationOf(it.account.focusAnimation) },
            labelIn = { values, anim, s -> effectOf(values).animationLabel(anim, s) },
            write = account { a, anim -> a.copy(focusAnimation = anim) }),
        // A cor não serve para "só sombra" nem para "escurecer os outros".
        custom("focus_color", apps, visible = { effectOf(it).takesColor }) { _ ->
            FocusColorRow(account.focusColor, onPick = { c -> vm.updateAccount { it.copy(focusColor = c) } })
        },

        // ---- Modo ambiente: quando entra, o que mostra, o protetor de ecrã e não deixar a TV adormecer ----
        // OK passa ao tempo seguinte: desligado → 1 → 2 → 5 → 10 → 30 min → desligado.
        cycle("idle_minutes", ambient, Strings::idleMode, options = { AccountSettings.IDLE_MINUTES },
            read = { it.account.idleMinutes }, label = ::idleLabel, write = account { a, min -> a.copy(idleMinutes = min) }),
        // As fotos (o fundo com as horas) ou o relógio a ressaltar; vale também para o protetor de ecrã.
        cycle("ambient_style", ambient, Strings::ambientStyle, options = { AccountSettings.AMBIENT_STYLES },
            read = { it.account.ambientStyle },
            label = { style, s ->
                when (style) {
                    AccountSettings.AMBIENT_BOUNCE -> s.ambientBounce
                    AccountSettings.AMBIENT_CLOCK -> s.ambientClock
                    AccountSettings.AMBIENT_WEATHER -> s.ambientWeather
                    AccountSettings.AMBIENT_AERIAL -> s.ambientAerial
                    else -> s.ambientPhotos
                }
            },
            write = account { a, style -> a.copy(ambientStyle = style) }),
        nav("screensaver", ambient, Strings::screensaver, subtitle = { s.screensaverHint },
            action = { SystemIntents.openScreensaverSettings(context) }),
        toggle("idle_keep_awake", ambient, Strings::idleKeepAwake, hint = Strings::idleKeepAwakeHint,
            visible = { it.account.idleMinutes > 0 }, read = { it.account.idleKeepAwake },
            write = account { a, on -> a.copy(idleKeepAwake = on) }),

        // ---- Ao ligar: a app que abre quando a TV liga (e acorda), quanto tempo depois, e "Manter como ecrã inicial" ----
        nav("autostart", startup, Strings::autostart, Page.Autostart, subtitle = { autostartLabel() }),
        toggle("autostart_wake", startup, Strings::autostartWake, hint = Strings::autostartWakeHint,
            visible = { it.device.autostart != null }, read = { it.device.autostartWake },
            write = device { d, on -> d.copy(autostartWake = on) }),
        cycle("autostart_delay", startup, Strings::autostartDelay, visible = { it.device.autostart != null },
            options = { DeviceSettings.AUTOSTART_DELAYS }, read = { it.device.autostartDelay }, label = { n, s -> s.seconds(n) },
            write = device { d, n -> d.copy(autostartDelay = n) }),
        // Liga-se nas definições de Acessibilidade do Android (uma app não o pode ligar sozinha).
        custom("home_guard", startup) { modifier ->
            val guard = rememberGuardEnabled()
            val stuck by vm.guardStuck.collectAsStateWithLifecycle()
            GlassRow(
                title = s.homeGuard,
                subtitle = when {
                    guard && stuck -> s.guardStuck
                    guard -> s.homeGuardOn
                    else -> s.homeGuardOff
                },
                onClick = { if (guard && stuck) vm.repairGuard() else SystemIntents.start(context, SystemIntents.accessibilitySettings()) },
                trailing = { Toggle(guard && !stuck) },
                modifier = modifier,
            )
        },

        // ---- Controlo parental ligado: as apps bloqueadas, a proteção das definições, o horário e o código ----
        nav("locked_apps", parental, Strings::lockedApps, Page.LockedApps, subtitle = { s.lockedCount(device.locked.size) }),
        toggle("lock_settings", parental, Strings::lockSettings, hint = Strings::lockSettingsHint,
            read = { it.device.lockSettings }, write = device { d, on -> d.copy(lockSettings = on) }),
        toggle("lock_hours", parental, Strings::lockHours, read = { it.device.lockFrom != null },
            // Ligar começa nas 20 → 8; desligar volta a "sempre".
            write = device { d, on -> if (on) d.copy(lockFrom = 20, lockTo = 8) else d.copy(lockFrom = null, lockTo = null) },
            subtitle = {
                val from = device.lockFrom
                val to = device.lockTo
                if (from != null && to != null) s.lockBetween(from, to) else s.lockAlways
            }),
        custom("lock_from", parental, visible = ::hasLockHours) { _ ->
            val to = device.lockTo
            HourRow(s.lockFrom, device.lockFrom ?: 0) { h -> vm.updateDevice { it.copy(lockFrom = h, lockTo = to) } }
        },
        custom("lock_to", parental, visible = ::hasLockHours) { _ ->
            val from = device.lockFrom
            HourRow(s.lockTo, device.lockTo ?: 0) { h -> vm.updateDevice { it.copy(lockFrom = from, lockTo = h) } }
        },
        // O tempo por dia nas apps (conta-o o serviço de acessibilidade); acabado, todas as apps pedem o código.
        cycle("time_limit", parental, Strings::dailyLimit, options = { DeviceSettings.DAILY_LIMITS },
            read = { it.device.dailyLimit ?: 0 }, label = { min, s -> s.duration(min) },
            write = device { d, min -> d.copy(dailyLimit = min.takeIf { it > 0 }) }),
        nav("change_pin", parental, Strings::changePin, Page.PinSetup),
        custom("parental_off", parental) { modifier ->
            ConfirmRow(s.parentalDisable, s.parentalDisableHint, onConfirm = {
                vm.setPin(null)
                onPage(Page.Main)
            }, modifier = modifier)
        },
    )

    /** As linhas de [page], pela ordem do ecrã (vazia nas páginas que se desenham à parte). */
    fun on(page: Page): List<Setting> = all.filter { it.page == page }

    private fun isAndroid(values: SettingsValues) = values.account.layout == AccountSettings.LAYOUT_ANDROID

    /** O tema Apple TV: sem a barra de cima (só as horas) e sem vídeos no fundo. */
    private fun isFull(values: SettingsValues) = HomeStyle.of(values.account) == HomeStyle.FullAppleTv
    private fun hasFilms(values: SettingsValues) = values.account.showsMovies
    private fun hasTopBar(values: SettingsValues) = !isFull(values)
    private fun hasVideos(values: SettingsValues) = !isFull(values)
    private fun effectOf(values: SettingsValues) = FocusEffectKind.of(values.account.focusEffect)
    private fun hasLockHours(values: SettingsValues) = values.device.lockFrom != null && values.device.lockTo != null
}

/** Em que ponto está a versão nova (a primeira linha das Definições e a das atualizações dizem o mesmo). */
@Composable
private fun SettingsScope.newVersionStatus(update: UpdateState): String = when (update) {
    is UpdateState.Downloading -> s.downloading((update.progress * 100).toInt())
    is UpdateState.Installing -> s.installing
    is UpdateState.Failed -> s.updateFailed(update.message)
    else -> s.updatePressOk
}

/** A versão nova por instalar: OK instala-a, e ao lado vê-se o que traz ([Page.NewVersion]). */
@Composable
private fun SettingsScope.NewVersionRow(modifier: Modifier) {
    val update by vm.update.collectAsStateWithLifecycle()
    val follow = onFocusPage
    val requester = navRequester?.invoke(Page.NewVersion)
    GlassRow(
        title = s.updateReady(values.newVersion.orEmpty()),
        subtitle = newVersionStatus(update),
        leading = { IconTile(GoatIcons.Update, accent = true) },
        onClick = vm::installUpdate,
        modifier = modifier
            .then(if (requester != null) Modifier.focusRequester(requester) else Modifier)
            .then(if (follow != null) Modifier.onFocusChanged { if (it.isFocused) follow(Page.NewVersion) } else Modifier),
    )
}

/** A linha das atualizações: verificar e, encontrada uma versão nova, instalá-la também daqui (a linha não sai do sítio). */
@Composable
private fun SettingsScope.UpdateRow(modifier: Modifier) {
    val update by vm.update.collectAsStateWithLifecycle()
    val newVersion = values.newVersion
    val (title, subtitle) = when (val u = update) {
        UpdateState.Checking -> s.checking to null
        else if newVersion != null -> s.updateReady(newVersion) to newVersionStatus(u)
        UpdateState.UpToDate -> s.checkUpdates to s.upToDate(vm.appVersion)
        is UpdateState.Failed -> s.checkUpdates to s.updateFailed(u.message)
        else -> s.checkUpdates to s.version(vm.appVersion)
    }
    GlassRow(
        title = title,
        subtitle = subtitle,
        leading = { IconTile(GoatIcons.Download) },
        onClick = { if (newVersion != null) vm.installUpdate() else vm.checkForUpdate(manual = true) },
        modifier = modifier,
    )
}

/** Uma explicação entre as opções: lê-se, e o foco passa-lhe por cima. */
@Composable
private fun Note(text: String) =
    Text(text, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = GoatColors.TextFaint)
