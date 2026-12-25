package cc.slokker.goatlauncher.ui.home

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Immutable
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import cc.slokker.goatlauncher.ui.common.OkKeys
import cc.slokker.goatlauncher.ui.common.OkPress
import cc.slokker.goatlauncher.ui.common.GlassScene
import cc.slokker.goatlauncher.ui.common.LocalGlassScene
import cc.slokker.goatlauncher.ui.common.focusSoon
import cc.slokker.goatlauncher.ui.home.HomeMetrics.TileWidth
import cc.slokker.goatlauncher.ui.home.HomeMetrics.TileGap
import cc.slokker.goatlauncher.ui.home.HomeMetrics.TilesRowWidth
import cc.slokker.goatlauncher.ui.home.HomeMetrics.ColumnTileWidth
import cc.slokker.goatlauncher.data.AccountSettings
import cc.slokker.goatlauncher.data.AppGrid
import cc.slokker.goatlauncher.data.AerialVideos
import cc.slokker.goatlauncher.data.Film
import cc.slokker.goatlauncher.data.VideoWallpapers
import android.content.pm.ApplicationInfo
import android.os.SystemClock
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.focus.onFocusChanged
import cc.slokker.goatlauncher.ui.settings.SettingsScreen
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.data.LauncherApp
import cc.slokker.goatlauncher.data.WatchNextItem
import cc.slokker.goatlauncher.data.WatchNextRows
import cc.slokker.goatlauncher.data.areLastChannels
import cc.slokker.goatlauncher.data.SystemIntents
import cc.slokker.goatlauncher.ui.LauncherViewModel
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.Screen
import cc.slokker.goatlauncher.ui.common.requestFocusSafely
import cc.slokker.goatlauncher.ui.theme.GoatColors
import cc.slokker.goatlauncher.ui.theme.TvSafePadding
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.collectLatest

/** Apps no Início (as primeiras da ordem guardada); as restantes estão no separador Apps. A regra é a do [AppGrid]. */
const val FavoriteCount = AppGrid.FAVORITES

/**
 * Quanto tempo o foco tem de ficar num favorito para o "Continuar a ver" mudar para ele: depois de o cartão acabar
 * de crescer e de acender (FocusSpring, ~0,6 s). O destaque novo constrói-se num frame comprido (na SHIELD 30–80 ms),
 * que a meio dessas animações dava um salto. Na Apple TV o de cima também só muda depois de o foco pousar (~0,9 s).
 */
private const val SECTION_SETTLE_MS = 600L

/** Quanto tempo fica a ajuda "Mantém OK para reordenar" no Início. */
private const val HINT_MS = 5_000L

/** Duração da troca de separador (o frame que constrói o separador novo e o fade do TabCrossfade), com folga. */
private const val TAB_FADE_MS = 450L

/**
 * Ecrã inicial, com dois separadores (Início e Apps) e as Definições à parte.
 *  - Início: saudação, o "Continuar a ver" do favorito com foco e os 5 favoritos ao centro.
 *    O "Continuar a ver" tem dois estilos (Definições): uma fila de cartões, ou um destaque em ecrã inteiro
 *    (o conteúdo mais recente da app enche o fundo; ‹ › passa pelos outros, OK continua).
 *  - Apps: todas as apps numa grelha; a primeira linha são os favoritos. Mover uma app entre linhas
 *    muda o que está no Início (como no tvOS).
 * Na disposição Apple TV (Definições → Aparência) não há separador Apps: o Início tem os cartões grandes do
 * favorito com foco, a doca dos favoritos e, a descer, as outras apps numa grelha (como no tvOS).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(vm: LauncherViewModel) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val screen by vm.screen.collectAsStateWithLifecycle()
    val onApps = screen == Screen.Apps
    val onSettings = screen == Screen.Settings
    val weather by vm.weather.collectAsStateWithLifecycle()
    val network by vm.network.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val watchNext by vm.watchNext.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val list = apps.orEmpty()
    val tabApps by vm.appsTab.collectAsStateWithLifecycle()
    val currentList by rememberUpdatedState(list)
    val style = HomeStyle.of(account)
    val appleTv = style.isAppleTv
    val columnLayout = style == HomeStyle.SideColumn
    // O tema Apple TV: o ecrã inteiro como o de uma Apple TV (ver AppleTvHome).
    val full = style == HomeStyle.FullAppleTv
    // Com os filmes da semana no fundo, em qualquer disposição, o que está no ecrã é o filme, e não há "Continuar a ver".
    val films = account.showsMovies
    // As listas só se refazem quando as apps mudam. Feitas de novo a cada composição eram "outras" (o Compose compara
    // as listas pela instância): mudar o destaque voltava a compor todos os cartões da fila, da doca e da grelha de
    // baixo (na disposição Apple TV, a meio do deslize para as outras apps, e na SHIELD isso dava um salto).
    val favorites = remember(list) { list.take(FavoriteCount) }
    // No separador Apps: os favoritos e depois todas as outras, incluindo as escondidas do Início.
    val moreApps = remember(tabApps, favorites) { tabApps.orEmpty().filter { app -> favorites.none { it.packageName == app.packageName } } }
    val gridApps = remember(favorites, moreApps) { favorites + moreApps }
    // Apple TV: o Início desce da doca para as outras apps (as mesmas do separador Apps, também as escondidas).
    val homeScroll = rememberScrollState()
    val homePage = remember(homeScroll, full) { HomePage(homeScroll, full) }
    val scope = rememberCoroutineScope()
    // As cópias do papel de parede para os vidros da doca e das horas (ver DockGlass).
    val glassCopies = remember { GlassCopies(DockLook.of(account, night = false)) }
    val filmStage = remember { FilmStage() }
    if (appleTv) HomeGlassCopies(vm, account, glassCopies, filmStage.takeIf { films })
    if (films) HomeFilm(vm, filmStage, small = !account.wallpaperBlur)
    LaunchedEffect(films) { if (!films) filmStage.close() }

    // Onde está o banner de cada app no ecrã (o menu da app sai dele). Não é estado: só se lê ao abrir.
    val tileBounds = remember { HashMap<String, Rect>() }
    // A forma do menu da app: mudar o nome e mudar o ícone, que se abrem lá, saem dela.
    val popupFrom = remember { mutableStateOf<Rect?>(null) }
    // O papel de parede de agora: o brilho dele é o do véu do vidro (GlassLumaSource).
    val menuWallpaper by vm.wallpaperImage.collectAsStateWithLifecycle()
    // A app com foco, para onde o foco vai, o "mover" e o que está por cima (menu, código…): ver HomeState.
    val state = remember { HomeState(vm.focusedPackage, pinShown = { vm.pinPrompt.value != null }) }
    // O "Continuar a ver" só muda quando o foco assenta num favorito: a correr pela fila não carrega cada um.
    // O foco é lido num snapshotFlow (não na composição): mudar de app não volta a compor o ecrã todo.
    // Só os favoritos têm "Continuar a ver": numa das outras apps (a grelha por baixo da doca na Apple TV, o separador
    // Apps) fica o do último favorito. Antes passava a "nenhum", e na Apple TV isso reconstruía o ecrã a meio do deslize
    // para as outras apps (na SHIELD, um frame comprido que fazia a grelha saltar), para nada: os cartões já lá não se veem.
    var sectionPkg by remember { mutableStateOf(vm.focusedPackage) }
    var shelf by remember { mutableStateOf(ShelfPick.Start) }
    // Uma só lista para todas as apps: não muda com o favorito com foco.
    val oneList = style == HomeStyle.AllApps
    val currentOneList by rememberUpdatedState(oneList)
    val currentFavorites by rememberUpdatedState(favorites)
    LaunchedEffect(Unit) {
        snapshotFlow { state.focusedPkg }.collectLatest { pkg ->
            if (pkg != null && currentFavorites.none { it.packageName == pkg }) return@collectLatest
            if (sectionPkg != null) delay(SECTION_SETTLE_MS)
            if (pkg != sectionPkg && !currentOneList) shelf = ShelfPick.Start
            sectionPkg = pkg
        }
    }
    // A app do destaque sem contar com o separador aberto: o fundo e os véus seguem o separador que está a aparecer
    // (fadeScreen), e não mudam no frame em que o separador novo se constrói (ver TabCrossfade).
    // Num estado derivado, lido só onde se usa (a secção, o fundo, o vidro): aqui, no corpo do ecrã, cada troca de
    // destaque voltava a compor o ecrã todo (os cartões todos, a barra de cima). Na SHIELD era um frame de ~33 ms
    // (12 ms a compor, 12 ms a medir) a cada vez que o foco pousava noutro favorito.
    val showContinue = account.continueShown
    val byPackage = remember(list) { list.associateBy { it.packageName } }
    val appNames = remember(byPackage) { byPackage.mapValues { it.value.label } }
    // À parte do destaque: ‹ › não volta a juntar e a ordenar o que todas as apps publicaram.
    val allItems = remember(byPackage, oneList) {
        derivedStateOf { if (oneList) WatchNextRows.ofAllApps(watchNext, byPackage.keys) else emptyList() }
    }
    val heroState = remember(favorites, allItems, showContinue, style) {
        derivedStateOf {
            val focused = favorites.firstOrNull { it.packageName == sectionPkg }
            val items = when {
                !showContinue -> emptyList()
                oneList -> allItems.value
                else -> focused?.let { watchNext[it.packageName] }.orEmpty()
            }
            val pos = shelf.indexIn(items)
            val item = items.getOrNull(pos)
            // Numa só lista, a app é a do conteúdo em destaque.
            val app = if (oneList) item?.let { byPackage[it.packageName] } else focused?.takeIf { showContinue }
            // O conteúdo que enche o fundo: o do destaque, ou (apps ao lado) o primeiro da app com foco.
            HeroPick(app, items, pos, item?.takeIf { style.heroBackdrop })
        }
    }
    // O separador cujo fade já começou. Lê-se só no TabBackdrop: mudá-lo não volta a compor o ecrã todo.
    val fadeScreen = remember { mutableStateOf(screen) }

    var tabBarFocused by remember { mutableStateOf(false) }
    val moving = state.moving

    // O foco vai para a app state.targetPkg (o banner com o [target]) sempre que state.focusRequest muda.
    val target = remember { FocusRequester() }
    // O que está em cima, para onde se vai da página de um filme: o separador aberto, a roda, ou as horas do tema Apple TV.
    val topFocus = remember { FocusRequester() }
    val favFirst = remember { FocusRequester() }
    val gridState = rememberLazyGridState()

    /** Posição de [pkg] na grelha das Apps (contando os dois títulos de secção). */
    fun gridIndex(pkg: String): Int {
        val i = gridApps.indexOfFirst { it.packageName == pkg }
        return if (i < favorites.size) 1 + i else 2 + i
    }

    // A hora da última tecla não é estado do Compose: escrevê-la a cada tecla recompunha o ecrã inteiro (na SHIELD,
    // 50–190 ms por tecla). Quem precisa dela lê-a quando acorda (o modo ambiente, o foco que volta a um banner).
    val lastInput = remember { longArrayOf(SystemClock.elapsedRealtime()) }
    // Se alguma coisa no ecrã tem o foco (também não é estado).
    val hasFocus = remember { booleanArrayOf(false) }

    LaunchedEffect(state.focusRequest, list.isNotEmpty()) {
        if (list.isEmpty()) return@LaunchedEffect
        // Com a página do filme aberta, o que estava por baixo do que se fechou é ela.
        if (filmStage.isOpen) return@LaunchedEffect filmStage.refocus()
        val pool = when {
            onApps || appleTv -> gridApps
            else -> favorites
        }
        val pkg = state.targetPkg?.takeIf { p -> pool.any { it.packageName == p } } ?: pool.first().packageName
        state.targetPkg = pkg
        if (onApps) {
            val idx = gridIndex(pkg)
            if (gridState.layoutInfo.visibleItemsInfo.none { it.index == idx }) gridState.scrollToItem(idx)
        }
        val asked = SystemClock.elapsedRealtime()
        // O banner só tem o FocusRequester depois de recompor (e de a troca de separador acabar). O código, se abrir,
        // fica com o foco, e devolve-o quando fechar (HomeState.close).
        if (target.focusSoon(stop = { state.holdsFocus })) {
            // A troca de separador (fade) pode tirar-lhe o foco quando acaba: volta a pedi-lo depois dela. Com uma tecla
            // entretanto, o foco está onde a pessoa o levou (a menos que se tenha perdido).
            delay(TAB_FADE_MS)
            if (!state.holdsFocus && (lastInput[0] <= asked || !hasFocus[0])) target.requestFocusSafely()
        }
    }

    fun focusApp(pkg: String?) = state.focusApp(pkg)

    /** ‹ › no destaque. Nos últimos canais dá a volta à lista, como os logos ao lado dele. */
    fun stepShelf(by: Int) {
        if (vm.screen.value == Screen.Apps) return
        val hero = heroState.value
        val to = ShelfPick.step(hero.pos, hero.items.size, by, wrap = style.shelfHero && hero.items.areLastChannels)
        if (to != hero.pos) shelf = ShelfPick.of(hero.items, to)
    }

    fun lastFavorite() = favorites.firstOrNull { it.packageName == state.focusedPkg }?.packageName ?: favorites.firstOrNull()?.packageName

    // O que as teclas fazem no "Continuar a ver" (abrir, o menu, ‹ ›, o cartão com foco, ↓). O heroState é outro quando
    // os favoritos ou o estilo mudam, e estas ações também.
    val sectionFocus = remember { FocusRequester() }
    val sectionActions = remember(heroState, context) {
        SectionActions(
            open = { vm.openWatchNext(context, it) },
            hold = { item, at -> state.open(Overlay.Title(item, at)) },
            prev = { stepShelf(-1) },
            next = { stepShelf(1) },
            focusItem = { shelf = ShelfPick.of(heroState.value.items, it) },
            // Numa só lista, o conteúdo pode ser de uma app que não está nos favoritos: volta-se a onde se estava.
            down = { state.focusApp(if (oneList) lastFavorite() else it.packageName) },
            focus = sectionFocus,
            returnCard = { state.returnCard },
        )
    }

    // Ao fechar um menu, o foco volta ao banner da app ou ao conteúdo dele (o menu está por cima, no mesmo ecrã).
    fun closeMenu() = state.closeMenu()

    // Pedido do código (controlo parental): está por cima de tudo enquanto aberto (ver o LaunchedEffect lá em baixo).
    val pinPrompt by vm.pinPrompt.collectAsStateWithLifecycle()

    // Fechou-se o menu de um conteúdo: o foco volta ao "Continuar a ver", a ele ou ao que ficou no lugar dele.
    LaunchedEffect(state.sectionRequest) {
        if (state.sectionRequest == 0) return@LaunchedEffect
        // Um que se tirou: a lista ainda o pode ter, e o foco ia para ele.
        state.removedTitle?.let { id ->
            withTimeoutOrNull(REMOVED_WAIT_MS) { snapshotFlow { heroState.value.items.none { it.id == id } }.first { it } }
        }
        val hero = heroState.value
        val back = hero.items.isNotEmpty() && sectionFocus.focusSoon(stop = { state.holdsFocus })
        // Era o último: a secção desapareceu e o foco fica na app.
        if (!back && !state.holdsFocus) focusApp(hero.app?.packageName ?: lastFavorite())
        state.returned()
    }

    // O OK que confirma a posição não pode também abrir a app (ver HomeState.clickOpensApp).
    fun endMove() {
        if (state.endMove(SystemClock.uptimeMillis())) vm.finishMove()
    }

    // Ao voltar ao Início vindo das Apps ou das Definições (por Voltar ou pelos separadores), o foco vai para o
    // último favorito, se não estiver nos separadores (senão perdia-se com o conteúdo que saiu).
    var previousScreen by remember { mutableStateOf(screen) }
    // O separador de onde se abriram as Definições (para onde Voltar regressa).
    var settingsFrom by remember { mutableStateOf<Screen>(Screen.Home) }
    LaunchedEffect(screen) {
        if (screen == Screen.Settings && previousScreen != Screen.Settings) settingsFrom = previousScreen
        if (screen == Screen.Home && previousScreen != Screen.Home && !tabBarFocused) focusApp(lastFavorite())
        // Da página de um filme subiu-se à barra e abriram-se as Apps: ao voltar, o Início está como sempre.
        if (screen == Screen.Apps) filmStage.close()
        // → e logo ↓ nos separadores: as Apps abrem já com o foco fora da barra (no Início que está a sair); sem isto
        // o foco perdia-se com ele e voltava aos separadores, e era preciso outro ↓ para chegar à grelha.
        if (screen == Screen.Apps && previousScreen != Screen.Apps && !tabBarFocused) focusApp(null)
        previousScreen = screen
    }

    // A disposição mudou com o Início à vista (no site da conta, ou noutra TV dela): o que tinha o foco pode já cá não estar,
    // e ele ia parar ao que calhasse (o botão da noite). Volta aos favoritos, se entretanto ninguém carregou em nada.
    val styleBefore = remember { arrayOf(style) }
    LaunchedEffect(style) {
        if (styleBefore[0] == style) return@LaunchedEffect
        styleBefore[0] = style
        val changed = SystemClock.elapsedRealtime()
        delay(TAB_FADE_MS)
        if (vm.screen.value == Screen.Home && !state.dialogOpen && (lastInput[0] <= changed || !hasFocus[0])) focusApp(lastFavorite())
    }

    // A Apple TV não tem separador Apps: se estava aberto ao mudar de disposição, volta ao Início.
    LaunchedEffect(appleTv, onApps) {
        if (appleTv && onApps) vm.openHome()
    }

    // Botão Home com o launcher já aberto: volta ao Início, no primeiro favorito.
    LaunchedEffect(Unit) {
        vm.homeEvents.collect {
            endMove()
            state.dismissForHome()
            filmStage.close()
            focusApp(currentList.firstOrNull()?.packageName)
        }
    }

    @Composable
    fun Tile(app: LauncherApp, home: Boolean, modifier: Modifier = Modifier, width: Dp = TileWidth, label: Boolean = account.showAppName) {
        val slotActive = LocalFadeSlotActive.current
        val spec = device.icons[app.packageName]
        // (ícone, já se sabe?): com um ícone escolhido, até ele carregar fica só a cor da app, para não piscar
        // o banner original antes. Se não carregar (ex.: icon pack desinstalado), aparece o original.
        // [app] também: depois de uma atualização da app, o "ícone da app" (CustomIcons.APP) volta a ler-se.
        val custom by produceState(spec?.let { vm.icons.cached(it) } to (spec == null), spec, app) {
            value = spec?.let { vm.icons.load(it) } to true
        }
        AppTile(
            app = app,
            width = width,
            custom = custom.first,
            customPending = !custom.second,
            showLabel = label,
            // Numa só lista para todas as apps, passar por uma não mostra a dela: não há nada a assinalar.
            hasContinue = home && !oneList && showContinue && !watchNext[app.packageName].isNullOrEmpty(),
            moving = moving == app.packageName,
            onFocused = {
                state.focusedPkg = app.packageName
                vm.focusedPackage = app.packageName
            },
            onClick = {
                when {
                    state.moving != null -> endMove()
                    state.clickOpensApp(SystemClock.uptimeMillis()) -> vm.launchApp(context, app.packageName)
                }
            },
            // Com as definições protegidas, o menu (mover, esconder, mudar nome…) pede o código.
            onLongClick = { vm.withSettingsUnlocked { state.open(Overlay.Menu(app)) } },
            labelOnFocus = full,
            bannerModifier = modifier
                .then(if (app.packageName == state.targetPkg) Modifier.focusRequester(target) else Modifier)
                // Onde o banner está, para o menu da app abrir junto dele (sem recompor: só se lê ao abrir).
                // Só o separador à vista (os outros ficam construídos, invisíveis): o menu abre junto ao banner certo.
                .onGloballyPositioned { if (slotActive) tileBounds[app.packageName] = it.boundsInWindow() },
        )
    }

    @Composable
    fun SectionHeader(title: String, hint: Boolean, modifier: Modifier = Modifier) {
        Row(modifier, verticalAlignment = Alignment.Bottom) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            if (hint) {
                Text(
                    if (moving != null) s.moveHint else s.holdToRearrange,
                    style = MaterialTheme.typography.labelSmall,
                    color = GoatColors.TextFaint,
                )
            }
        }
    }

    /** A ajuda "Mantém OK para reordenar", que desaparece uns segundos depois (e volta a mover). */
    @Composable
    fun MoveHint(modifier: Modifier = Modifier) {
        var showHint by remember { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            delay(HINT_MS)
            showHint = false
        }
        val hintAlpha by animateFloatAsState(if (showHint || moving != null) 1f else 0f, tween(600), label = "hint")
        MoveHintText(if (moving != null) s.moveHint else s.holdToRearrange, alpha = { hintAlpha }, modifier)
    }

    /** Os favoritos (na fila, na coluna ou na doca): ao descer dos cartões ou dos separadores, volta ao último com foco. */
    @Composable
    fun FavoriteTiles(width: Dp = TileWidth, label: Boolean = account.showAppName) {
        favorites.forEachIndexed { i, app ->
            key(app.packageName) {
                Tile(app, home = true, modifier = if (i == 0) Modifier.focusRequester(favFirst) else Modifier, width = width, label = label)
            }
        }
    }

    // Fundo do destaque: a imagem do conteúdo, se tiver a forma do ecrã (ver rememberHeroBackdrop). Lê-se só no fundo e no
    // destaque (ver rememberHeroBackdropState): quando a imagem carrega, o ecrã todo não volta a compor.
    val backdropHolder = remember { mutableStateOf<State<HeroBackdrop>?>(null) }
    HeroBackdropLoader({ heroState.value.backdropItem }, backdropHolder)
    val backdrop = remember { derivedStateOf { backdropHolder.value?.value ?: NoHeroBackdrop } }

    // Modo ambiente: sem tocar no comando durante account.idleMinutes (com o launcher à frente), fica só o fundo
    // e as horas. Ao voltar de uma app, a contagem recomeça. O temporizador lê a hora da última tecla quando acorda; só
    // "idle" muda o ecrã.
    val tabPrebuild = remember(style.hasAppsTab) { listOfNotNull(Screen.Apps.takeIf { style.hasAppsTab }, Screen.Settings) }
    var idle by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Mudar o nome e mudar o ícone são janelas à parte (Dialog): as teclas delas não passam pelo onPreviewKeyEvent de
    // baixo. Enquanto uma está aberta não se conta o tempo, senão o ecrã inicial apagava-se por trás dela; ao fechar,
    // a contagem recomeça.
    val dialogOpen = state.dialogOpen
    LaunchedEffect(account.idleMinutes, dialogOpen) {
        idle = false
        if (account.idleMinutes <= 0 || dialogOpen) return@LaunchedEffect
        val idleMs = account.idleMinutes * 60_000L
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            lastInput[0] = SystemClock.elapsedRealtime()
            idle = false
            while (true) {
                val left = idleMs - (SystemClock.elapsedRealtime() - lastInput[0])
                if (left > 0) {
                    delay(left)
                } else {
                    idle = true
                    // Fica assim até uma tecla o acordar (ver onPreviewKeyEvent).
                    snapshotFlow { idle }.first { !it }
                }
            }
        }
    }
    val uiAlpha by animateFloatAsState(if (idle) 0f else 1f, tween(if (idle) AMBIENT_FADE_MS else 250), label = "ambient")
    val photo by vm.onlinePhoto.collectAsStateWithLifecycle()
    // "Não deixar a TV adormecer": só conta enquanto a janela do launcher está visível.
    val view = LocalView.current
    val keepAwake = account.idleMinutes > 0 && account.idleKeepAwake
    DisposableEffect(keepAwake) {
        view.keepScreenOn = keepAwake
        onDispose { view.keepScreenOn = false }
    }

    // O efeito de foco dos cartões das apps (Definições → Aparência).
    val focusStyle = remember(account) { FocusStyle.of(account) }
    // A grelha das apps (separador Apps e a de baixo da Apple TV): N por linha na mesma largura da fila dos favoritos.
    val columns = account.appsColumns
    val gridRowWidth = if (full) FullTv.RowWidth else TilesRowWidth
    val gridTileWidth = (gridRowWidth - TileGap * (columns - 1)) / columns
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // O vidro dos painéis e do menu ajusta o véu ao brilho do fundo (ver GlassScene e GlassLumaSource).
    val glassScene = remember { GlassScene() }
    glassScene.dim = if (onApps || onSettings) 0.6f else 0f
    val screenPlace = remember { ScreenPlace() }
    CompositionLocalProvider(
        LocalGlassScene provides glassScene,
        LocalFocusStyle provides focusStyle,
        LocalIconBackground provides account.iconBackground,
        LocalFocusDim provides remember { FocusDim() },
        LocalClock24h provides account.clock24h,
        LocalScreenPlace provides screenPlace,
        LocalFocusScale provides if (full) FullTv.FOCUS_SCALE else FocusScale,
    ) {
        Box(Modifier.fillMaxSize().onPlaced { screenPlace.coordinates = it }) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = uiAlpha }
                    .onFocusChanged { hasFocus[0] = it.hasFocus }
                    .onPreviewKeyEvent { e ->
                        // Modo ambiente: qualquer tecla acorda o ecrã e não faz mais nada.
                        if (e.type == KeyEventType.KeyDown) {
                            lastInput[0] = SystemClock.elapsedRealtime()
                            if (idle) idle = false
                            vm.onUserKey()
                        }
                        if (idle || uiAlpha < 1f) return@onPreviewKeyEvent true
                        val pkg = state.moving
                        val action = homeKey(
                            homeKeyOf(e.key, moving = pkg != null),
                            down = e.type == KeyEventType.KeyDown,
                            up = e.type == KeyEventType.KeyUp,
                            HomeKeyContext(
                                moving = pkg != null,
                                pinOpen = pinPrompt != null,
                                menuOpen = state.menuOpen,
                                onApps = onApps,
                                onSettings = onSettings,
                                appleTv = appleTv,
                                scrolled = homeScroll.value > 0,
                                filmOpen = filmStage.isOpen,
                                movingIndex = list.indexOfFirst { it.packageName == pkg },
                                appCount = list.size,
                                columns = columns,
                                rtl = rtl,
                            ),
                        )
                        when (action) {
                            is HomeAction.Move -> {
                                if (pkg != null && action.allowed) vm.moveApp(pkg, action.delta)
                                focusApp(pkg)
                            }
                            HomeAction.EndMove -> endMove()
                            HomeAction.CancelPin -> vm.cancelPin()
                            HomeAction.CloseMenu -> closeMenu()
                            HomeAction.BackToHome -> {
                                vm.openHome()
                                focusApp(lastFavorite())
                            }
                            HomeAction.BackToDock -> focusApp(lastFavorite())
                            HomeAction.CloseFilm -> {
                                filmStage.close()
                                focusApp(lastFavorite())
                            }
                            HomeAction.Pass, HomeAction.Swallow -> Unit
                        }
                        action.consumed
                    }
                    // Voltar nas Definições que ninguém tratou (o foco está nos separadores): volta ao Início.
                    .onKeyEvent { e ->
                        if (e.key != Key.Back || !onSettings) return@onKeyEvent false
                        if (e.type == KeyEventType.KeyUp) {
                            vm.openHome()
                            focusApp(lastFavorite())
                        }
                        true
                    },
            ) {
                val shade = wallpaperShade(vm.night.collectAsStateWithLifecycle().value, account.wallpaperDim)
                if (full) {
                    val dim by animateFloatAsState(if (fadeScreen.value == Screen.Settings) 1f else 0f, tween(250), label = "fullDim")
                    FullTvBackdrop(filmStage.takeIf { films }, glassCopies, shade, lowered = homePage::lowered, appsDim = { dim })
                } else {
                    if (films) FilmPicture(filmStage, shade)
                    // O filme também é um destaque: o texto dele está à esquerda.
                    TabBackdrop(
                        backdrop, hero = { heroState.value.backdropItem != null || (films && filmStage.current != null) },
                        columnLayout = columnLayout, tab = fadeScreen,
                        // Ao descer para as outras apps o logótipo sai, e o véu dele também (o vidro da doca não o tem).
                        seen = { 1f - homePage.lowered() },
                    )
                    if (films) FilmScrims(filmStage, corner = false)
                }
                GlassLumaSource(glassScene, backdrop, { heroState.value.backdropItem?.imageUri }, wallpaperImage(LocalContext.current, account.wallpaper, menuWallpaper))

                Column(Modifier.fillMaxSize().padding(TvSafePadding)) {
                    // Nas Definições (página inteira) a barra de cima esconde-se, ao ritmo do fade da página, e o foco
                    // não entra nela. Desenha-se por cima dos separadores: as apps que sobem passam por trás dela.
                    val barAlpha by animateFloatAsState(
                        if (fadeScreen.value == Screen.Settings) 0f else 1f,
                        tween(if (fadeScreen.value == Screen.Settings) BAR_OUT_MS else BAR_IN_MS),
                        label = "topBar",
                    )
                    Box(
                        Modifier
                            .zIndex(1f)
                            .graphicsLayer { alpha = barAlpha }
                            .onPreviewKeyEvent { e ->
                                // Por baixo da barra está a página do filme, se estiver aberta (os favoritos saíram do ecrã).
                                val back = e.key == Key.DirectionDown && filmStage.isOpen && screen == Screen.Home
                                if (back && e.type == KeyEventType.KeyDown) filmStage.refocus()
                                back
                            }
                            .focusProperties { onEnter = { if (onSettings) cancelFocusChange() } }
                            .focusGroup(),
                    ) {
                    if (full) {
                        HomeClockPill(
                            vm, account, glassCopies,
                            focus = topFocus,
                            onSettings = vm::openSettings,
                            onDown = { focusApp(lastFavorite()) },
                            onFocusChanged = { tabBarFocused = it },
                            lowered = homePage::lowered,
                        )
                    } else TopBar(
                        showApps = style.hasAppsTab,
                        selected = if (onApps || (onSettings && settingsFrom == Screen.Apps)) 1 else 0,
                        clock24h = account.clock24h,
                        showGreeting = account.showGreeting,
                        weather = weather?.takeIf { account.showWeather },
                        sleepsAt = vm.sleepTimer.collectAsStateWithLifecycle().value?.at,
                        network = network,
                        clockStyle = account.clockStyle,
                        showNightButton = account.showNightButton,
                        showNetworkButton = account.showNetworkButton,
                        newVersion = vm.newVersion.collectAsStateWithLifecycle().value?.version,
                        onHome = vm::openHome,
                        onApps = vm::openApps,
                        onSettings = vm::openSettings,
                        onNetwork = { SystemIntents.openNetworkSettings(context) },
                        night = vm.night.collectAsStateWithLifecycle().value,
                        onNight = vm::toggleNight,
                        onFocusChanged = { tabBarFocused = it },
                        focus = topFocus,
                    )
                    }

                    // Os separadores ocupam também o sítio da barra de cima: as Definições desenham-se lá, e a camada do
                    // fade tem de o incluir (com alpha < 1 desenha-se num buffer do tamanho dela e o resto era cortado: o
                    // topo das Definições só aparecia no fim do fade). O Início e as Apps começam por baixo da barra. Em
                    // baixo é o mesmo com a margem do ecrã: as filas de apps passam por ela até à borda.
                    TabCrossfade(
                        target = screen,
                        modifier = Modifier.weight(1f).fillMaxWidth().extend(up = TopBarHeight, down = SafeV),
                        onFadeStart = { fadeScreen.value = it },
                        // As Apps e o Início começam por baixo da barra de cima (e o foco também: ver BuildThenFade).
                        contentTop = { if (it == Screen.Settings) 0.dp else TopBarHeight },
                        contentBottom = SafeV,
                        // As Apps e as Definições constroem-se invisíveis num momento calmo: nem a primeira visita tem o
                        // frame comprido de as construir.
                        prebuild = tabPrebuild,
                        canPrebuild = { SystemClock.elapsedRealtime() - lastInput[0] > PREBUILD_IDLE_MS },
                    ) { tab ->
                        if (tab == Screen.Settings) {
                            // Definições em página inteira (abertas no botão da roda): ocupam também o sítio da barra
                            // de cima, que se esconde. Voltar regressa ao separador de onde se veio.
                            Box(Modifier.fillMaxSize()) {
                                SettingsScreen(
                                    vm,
                                    refocus = state.settingsRefocus,
                                    onExit = {
                                        if (settingsFrom == Screen.Apps) {
                                            vm.openApps()
                                        } else {
                                            vm.openHome()
                                            focusApp(lastFavorite())
                                        }
                                    },
                                )
                            }
                        } else if (tab == Screen.Apps) {
                            // ---- Apps: todas as apps, os favoritos na primeira linha ----
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                if (list.isEmpty()) {
                                    Text(s.noApps, Modifier.padding(top = 60.dp), color = GoatColors.TextDim)
                                } else {
                                    val density = LocalDensity.current
                                    CompositionLocalProvider(LocalBringIntoViewSpec provides remember(gridState, density) { RowUnderBar(gridState, density) }) {
                                        LazyVerticalGrid(
                                            columns = GridCells.Fixed(columns),
                                            state = gridState,
                                            // A descer, as filas de cima passam por trás da barra de cima e apagam-se aí.
                                            modifier = Modifier.width(TilesRowWidth + 24.dp).fillMaxHeight().extend(up = BehindBar, down = SafeV)
                                                .fadeBehindBar { gridState.canScrollBackward },
                                            horizontalArrangement = Arrangement.spacedBy(TileGap),
                                            verticalArrangement = Arrangement.spacedBy(HomeMetrics.RowGap),
                                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = BehindBar + 20.dp, bottom = AfterLastRow),
                                        ) {
                                            item(key = "h-fav", span = { GridItemSpan(maxLineSpan) }) { SectionHeader(s.favorites, hint = true) }
                                            items(favorites, key = { it.packageName }) { app -> Tile(app, home = false, width = gridTileWidth) }
                                            if (moreApps.isNotEmpty()) {
                                                item(key = "h-more", span = { GridItemSpan(maxLineSpan) }) {
                                                    SectionHeader(s.moreApps, hint = false, modifier = Modifier.padding(top = 8.dp))
                                                }
                                                items(moreApps, key = { it.packageName }) { app -> Tile(app, home = false, width = gridTileWidth) }
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // ---- Início, no estilo escolhido (o mesmo corpo que a pré-visualização da Aparência) ----
                            Box(Modifier.fillMaxSize()) {
                            HomeBody(
                                style = style,
                                section = { modifier ->
                                    // O destaque sem contar com o separador aberto: ao ir para as Apps, o Início fica igual
                                    // enquanto desaparece no fade. Lido aqui: trocar de destaque volta a compor só a secção.
                                    val hero = heroState.value
                                    ContinueSection(
                                        style, hero.app, hero.items, hero.pos,
                                        showLogo = !backdrop.value.fullBleed,
                                        actions = sectionActions,
                                        modifier = modifier,
                                        appNames = appNames,
                                    )
                                },
                                favorites = {
                                    when {
                                        // Apple TV: a doca. Ao voltar a ela, o ecrã sobe todo.
                                        appleTv -> Dock(
                                            glass = {
                                                DockGlass(
                                                    glassCopies, LocalHomeShapes.current.dock, it,
                                                    moved = { homeScroll.value to filmStage.opened }, lowered = homePage::lowered,
                                                )
                                            },
                                            width = gridRowWidth,
                                        ) {
                                            val width = if (full) FullTv.TileWidth else TileWidth
                                            when {
                                                apps == null -> Spacer(Modifier.height(width * 9 / 16))
                                                list.isEmpty() -> Text(s.noApps, Modifier.padding(vertical = 20.dp), color = GoatColors.TextDim)
                                                else -> FavoritesRow(
                                                    Modifier
                                                        .focusRestorer(favFirst)
                                                        .onFocusChanged { if (it.hasFocus) scope.launch { homeScroll.animateScrollTo(0) } }
                                                        .opensFilm(filmStage, films, Key.DirectionUp),
                                                    width = gridRowWidth,
                                                ) { FavoriteTiles(width, label = account.showAppName && !full) }
                                            }
                                        }
                                        columnLayout -> if (list.isNotEmpty()) {
                                            // O filme está ao lado, e não por cima.
                                            FavoritesColumn(
                                                Modifier.focusRestorer(favFirst).opensFilm(filmStage, films, if (rtl) Key.DirectionLeft else Key.DirectionRight),
                                            ) { FavoriteTiles(width = ColumnTileWidth, label = false) }
                                        }
                                        apps == null -> Spacer(Modifier.height(TileWidth * 9 / 16 + 30.dp))
                                        list.isEmpty() -> Text(s.noApps, Modifier.padding(vertical = 30.dp), color = GoatColors.TextDim)
                                        else -> FavoritesRow(Modifier.focusRestorer(favFirst).opensFilm(filmStage, films, Key.DirectionUp)) { FavoriteTiles() }
                                    }
                                },
                                moveHint = { modifier -> MoveHint(modifier) },
                                page = homePage,
                                film = if (films) {
                                    remember(filmStage, homePage, context, style) {
                                        val place = FilmPlace.of(style)
                                        FilmSlots(
                                            hint = {
                                                when {
                                                    state.moving != null -> MoveHintText(s.moveHint, alpha = { 1f })
                                                    // Sai ao abrir a página do filme, e ao descer para as outras apps.
                                                    filmStage.current != null -> FilmHint(
                                                        alpha = { (1f - 3f * maxOf(filmStage.opened, homePage.lowered())).coerceIn(0f, 1f) },
                                                        side = columnLayout,
                                                    )
                                                }
                                            },
                                            layer = {
                                                val movieApps by vm.movieApps.collectAsStateWithLifecycle()
                                                val movieApp by vm.movieApp.collectAsStateWithLifecycle()
                                                FilmLayer(
                                                    filmStage, place, scrolled = { homeScroll.value }, canPlay = movieApps.isNotEmpty(), playIn = movieApp?.label,
                                                    choosing = { state.movieMenu != null },
                                                    actions = remember {
                                                        fun ask(film: Film, at: Rect?) = state.open(Overlay.MovieIn(film, MenuAnchor(at, button = true)))
                                                        FilmActions(
                                                            // Sem app escolhida nas Definições pergunta-se em qual, e a manter OK também.
                                                            play = { film, at -> vm.movieApp.value?.let { vm.playFilm(context, film, it.packageName) } ?: ask(film, at) },
                                                            choose = ::ask,
                                                            trailer = { vm.openTrailer(context, it) },
                                                            up = { topFocus.requestFocusSafely() },
                                                            down = {
                                                                filmStage.close()
                                                                focusApp(state.focusedPkg)
                                                            },
                                                        )
                                                    },
                                                )
                                            },
                                            opened = { filmStage.opened },
                                        )
                                    }
                                } else {
                                    null
                                },
                                below = {
                                    // Apple TV: a descer, as outras apps (as mesmas do separador Apps, também as escondidas).
                                    if (moreApps.isNotEmpty()) {
                                        val rows = moreApps.chunked(columns)
                                        SideEffect { homePage.rows(rows.size) }
                                        Column(
                                            // No tema Apple TV o espaço de cima é da página (ver FullTvBody).
                                            Modifier.fillMaxWidth().padding(
                                                top = if (full) 0.dp else HomeMetrics.BelowDock,
                                                bottom = if (full) FullTv.AfterLastRow else AfterLastRow,
                                            ),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(if (full) FullTv.RowGap else HomeMetrics.RowGap),
                                        ) {
                                            rows.forEachIndexed { i, row ->
                                                val measured = if (i == 0) Modifier.onSizeChanged { homePage.rowHeight(it.height) } else Modifier
                                                Row(measured.width(gridRowWidth), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                                                    row.forEach { app -> key(app.packageName) { Tile(app, home = false, width = gridTileWidth) } }
                                                }
                                            }
                                        }
                                    }
                                },
                            )
                            }
                        }
                    }
                }

                // Manter OK num conteúdo do "Continuar a ver".
                MenuOverlay({ state.titleMenu }) { menu, motion ->
                    val item = menu.item
                    TitleMenu(
                        anchor = menu.at,
                        title = item.title,
                        appName = appNames[item.packageName].orEmpty(),
                        motion = motion,
                        picture = { CardPicture(item) },
                        onPlay = {
                            closeMenu()
                            vm.openWatchNext(context, item)
                        },
                        onRemove = {
                            // O lugar dele, antes de sair da lista: o foco fica no que passa a estar aí.
                            state.closeRemoved(item.id, heroState.value.items.indexOfFirst { it.id == item.id }.coerceAtLeast(0))
                            vm.removeTitle(item)
                        },
                        onOpenApp = {
                            closeMenu()
                            vm.launchApp(context, item.packageName)
                        },
                    )
                }

                // "Ver" na página de um filme, sem app escolhida nas Definições (ou a manter OK): em qual, desta vez.
                MenuOverlay({ state.movieMenu }) { menu, motion ->
                    val movieApps by vm.movieApps.collectAsStateWithLifecycle()
                    MovieAppMenu(movieApps, vm.movieApp.collectAsStateWithLifecycle().value?.packageName, menu.at, motion) { app ->
                        closeMenu()
                        vm.playFilm(context, menu.film, app.packageName)
                    }
                }

                // Manter OK numa app.
                MenuOverlay({ state.menu }) { app, motion ->
                    val isFavorite = favorites.any { it.packageName == app.packageName }
                    // As apps do sistema não se desinstalam (o Android só ofereceria desinstalar as atualizações).
                    val systemApp = remember(app.packageName) {
                        runCatching {
                            context.packageManager.getApplicationInfo(app.packageName, 0).flags and ApplicationInfo.FLAG_SYSTEM != 0
                        }.getOrDefault(true)
                    }
                    AppMenu(
                        app = app,
                        anchor = MenuAnchor(tileBounds[app.packageName]),
                        motion = motion,
                        picture = { AppPicture(app, device.icons[app.packageName]?.let { vm.icons.cached(it) }) },
                        onPanel = { popupFrom.value = it },
                        onMove = {
                            closeMenu()
                            state.startMove(app.packageName)
                        },
                        // Tirar só se houver quem entre no lugar (a primeira app de baixo).
                        favorite = if (isFavorite && !AppGrid.canUnfavorite(gridApps.size)) null else isFavorite,
                        onToggleFavorite = {
                            closeMenu()
                            if (isFavorite) {
                                // Desce para o início da lista de baixo e a primeira de lá sobe para o lugar vago.
                                // No Início Android a app sai da fila: o foco passa para a vizinha.
                                if (!onApps && !appleTv) focusApp(HomeState.neighbour(favorites.map { it.packageName }, app.packageName))
                                vm.unfavorite(app.packageName)
                            } else {
                                // Entra no último lugar (a que lá estava desce para o início da lista de baixo) e fica
                                // logo a mover, para se pôr no sítio certo com ‹ ›.
                                vm.favorite(app.packageName)
                                state.startMove(app.packageName)
                            }
                        },
                        onChangeIcon = {
                            closeMenu()
                            state.open(Overlay.Icon(app))
                        },
                        onRename = {
                            closeMenu()
                            state.open(Overlay.Rename(app))
                        },
                        hidden = app.packageName in device.hidden,
                        continueOff = app.packageName in device.noContinue,
                        onToggleContinue = {
                            closeMenu()
                            vm.setShowContinue(app.packageName, app.packageName in device.noContinue)
                        },
                        onHide = {
                            closeMenu()
                            if (app.packageName in device.hidden) {
                                vm.setHidden(app.packageName, false)
                            } else {
                                // No Início a app sai da fila: o foco passa para a vizinha. Nas Apps (e na grelha da
                                // Apple TV) continua lá, com o foco.
                                if (!onApps && !appleTv) focusApp(HomeState.neighbour(favorites.map { it.packageName }, app.packageName))
                                vm.setHidden(app.packageName, true)
                            }
                        },
                        onInfo = {
                            closeMenu()
                            SystemIntents.start(context, SystemIntents.appInfo(app.packageName))
                        },
                        onUninstall = if (systemApp) null else {
                            {
                                closeMenu()
                                if (!SystemIntents.start(context, SystemIntents.uninstall(app.packageName))) vm.toast(s.cantOpen)
                            }
                        },
                        // Só com o controlo parental ligado (há código).
                        lock = if (device.pin != null) app.packageName in device.locked else null,
                        onToggleLock = {
                            closeMenu()
                            val lock = app.packageName !in device.locked
                            vm.withParentalUnlocked { vm.setLocked(app.packageName, lock) }
                        },
                    )
                }

                // O código: sai do banner da app que o pediu (nas Definições, do cimo do ecrã).
                MenuOverlay({ pinPrompt }) { prompt, motion ->
                    val from = remember(prompt) { state.focusedPkg?.takeIf { !onSettings }?.let(tileBounds::get) }
                    PinOverlay(prompt.title, from, motion, waitMs = vm::pinWaitMs, onPin = vm::submitPin)
                }
                // O código abre e fecha no ViewModel: aqui entra e sai do que está por cima. Ao fechar (certo ou
                // cancelado), o foco volta para onde estava, a menos que o código certo tenha aberto o menu (HomeState.close).
                LaunchedEffect(pinPrompt) {
                    if (pinPrompt != null) {
                        state.open(Overlay.Pin)
                        return@LaunchedEffect
                    }
                    if (state.overlay == null) return@LaunchedEffect
                    withFrameNanos { }
                    state.close(Overlay.Pin, onSettings, ::lastFavorite)
                }

                state.renaming?.let { app ->
                    RenameDialog(
                        app = app,
                        from = popupFrom.value,
                        custom = device.names[app.packageName] != null,
                        onSave = {
                            state.close(Overlay.Rename(app))
                            vm.setCustomName(app.packageName, it)
                        },
                        onDismiss = { state.close(Overlay.Rename(app)) },
                    )
                }

                state.choosingIcon?.let { app ->
                    IconPicker(app, popupFrom.value, current = device.icons[app.packageName], vm = vm, onClosed = { state.close(Overlay.Icon(app)) })
                }

                // Da primeira vez, se o Home ainda abre o ecrã inicial do Android (quem instala sem adb): um bocado
                // depois de abrir, para não tapar o arranque, e só sem nada por cima.
                LaunchedEffect(Unit) {
                    delay(HOME_SETUP_DELAY_MS)
                    if (state.overlay == null && vm.shouldAskHomeSetup()) state.open(Overlay.HomeSetup)
                }
                if (state.homeSetup) {
                    val answered = {
                        state.close(Overlay.HomeSetup)
                        vm.homeSetupAnswered()
                    }
                    HomeSetupDialog(
                        onTurnOn = {
                            answered()
                            SystemIntents.start(context, SystemIntents.accessibilitySettings())
                        },
                        onLater = answered,
                    )
                }
            }
            val aerial = account.ambientStyle == AccountSettings.AMBIENT_AERIAL
            // Com as vistas aéreas por cima, o vídeo do fundo para (ver LauncherRoot).
            LaunchedEffect(idle, aerial) { vm.aerialShowing.value = idle && aerial }
            // Escolheu-se outro modo ambiente: os vídeos aéreos guardados (até 3) saem da box.
            LaunchedEffect(aerial) { if (!aerial) vm.aerial.clear() }
            AnimatedVisibility(visible = idle, enter = fadeIn(tween(AMBIENT_FADE_MS)), exit = fadeOut(tween(250))) {
                var clip by remember { mutableStateOf<VideoWallpapers.Entry?>(null) }
                if (aerial) AerialBackdrop(vm.aerial, onClip = { clip = it })
                AmbientScene(
                    style = account.ambientStyle,
                    clock24h = account.clock24h,
                    weather = weather?.takeIf { account.showWeather || account.ambientStyle == AccountSettings.AMBIENT_WEATHER },
                    // Nas vistas aéreas: o sítio e o autor do vídeo; nas fotos: o título e o crédito da foto.
                    caption = if (aerial) clip?.title?.invoke(LocalStrings.current) else photo?.title?.ifBlank { null },
                    credit = if (aerial) clip?.let { AerialVideos.credit(it) } else photo?.credit,
                )
            }
        }
    }
}

/**
 * O brilho do que enche o fundo agora, para o véu do vidro ([scene]): a imagem do destaque, se ela enche o ecrã, senão
 * o papel de parede. Lê o estado do destaque só aqui (o ecrã todo não volta a compor quando ele carrega).
 */
@Composable
private fun GlassLumaSource(scene: GlassScene, backdropState: State<HeroBackdrop>, heroImage: () -> Any?, wallpaper: Any?) {
    val image = heroImage()
    val source = if (backdropState.value.fullBleed && image != null) image else wallpaper
    val grid = rememberLumaGrid(source)
    LaunchedEffect(grid) { if (grid != null) scene.luma = grid }
}

/**
 * O fundo do destaque e os véus por cima dele, para o separador [tab] (o que está a aparecer: muda quando o fade do
 * TabCrossfade começa, não no frame em que o separador novo se constrói, senão as animações começavam com um salto).
 * Lê [tab] e a imagem do destaque ([backdropState]) aqui dentro: só isto volta a compor quando mudam. [seen]: quanto do véu
 * do lado se vê (lido só ao desenhar).
 */
@Composable
private fun TabBackdrop(backdropState: State<HeroBackdrop>, hero: () -> Boolean, columnLayout: Boolean, tab: State<Screen>, seen: () -> Float) {
    val backdrop = backdropState.value
    val onApps = tab.value == Screen.Apps
    val onSettings = tab.value == Screen.Settings
    HeroBackdropImage(backdrop, visible = backdrop.fullBleed && !onApps)
    // Sempre que há destaque (com a imagem do conteúdo ou sobre o fundo normal), para o texto grande se ler.
    val sideScrim by animateFloatAsState(if (hero() && !onApps) 1f else 0f, tween(400), label = "side")
    // Apps ao lado: o texto fica por cima da imagem toda (não só à esquerda), por isso escurece-se mais.
    val columnDim by animateFloatAsState(if (columnLayout && backdrop.fullBleed && !onApps) 1f else 0f, tween(400), label = "columnDim")
    val appsDim by animateFloatAsState(if (onApps || onSettings) 1f else 0f, tween(250), label = "dim")
    HomeScrims(side = { sideScrim * seen() }, columnDim = { columnDim }, appsDim = { appsDim })
}

/**
 * As cópias do papel de parede de agora (ou do filme a que se chegou com ‹ ›) para o vidro da doca (Apple TV). Um fundo em
 * vídeo não se copia: fica só o tom. À parte, para uma foto nova ou o modo noite não voltarem a compor o ecrã todo.
 */
@Composable
private fun HomeGlassCopies(vm: LauncherViewModel, account: AccountSettings, copies: GlassCopies, film: FilmStage?) {
    val night by vm.night.collectAsStateWithLifecycle()
    val rotating by vm.wallpaperImage.collectAsStateWithLifecycle()
    val video by vm.wallpaperVideo.collectAsStateWithLifecycle()
    val look = remember(account, night) { DockLook.of(account, night) }
    val image = film?.picture ?: if (video == null) wallpaperImage(LocalContext.current, account.wallpaper, rotating) else null
    LoadGlassCopies(copies, image, look)
}

/** A tecla [key] nos favoritos abre a página do filme que está no ecrã; sem um ([films]), faz o de sempre. */
private fun Modifier.opensFilm(stage: FilmStage, films: Boolean, key: Key): Modifier = onPreviewKeyEvent { e ->
    val opens = films && e.key == key && stage.current != null
    if (opens && e.type == KeyEventType.KeyDown) stage.open()
    opens
}

/** O filme do fundo: os da semana, o que está à vista agora, e a página dele (ver FilmStage e, para [small], FilmStageEffects). */
@Composable
private fun HomeFilm(vm: LauncherViewModel, stage: FilmStage, small: Boolean) {
    // Lidos já aqui: dentro do SideEffect não se dava por eles mudarem.
    val films = vm.films.collectAsStateWithLifecycle().value
    val photo = vm.onlinePhoto.collectAsStateWithLifecycle().value
    SideEffect {
        stage.films = films
        stage.onScreen = photo?.url
    }
    FilmStageEffects(stage, small, show = vm::showFilm)
}

/**
 * As horas e a roda do tema Apple TV, em cima ao lado (OK abre as Definições). A descer para as outras apps saem por cima do
 * ecrã ([lowered]).
 */
@Composable
private fun HomeClockPill(
    vm: LauncherViewModel,
    account: AccountSettings,
    copies: GlassCopies,
    focus: FocusRequester,
    onSettings: () -> Unit,
    onDown: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    lowered: () -> Float,
) {
    val s = LocalStrings.current
    val sleepsAt = vm.sleepTimer.collectAsStateWithLifecycle().value?.at
    val newVersion = vm.newVersion.collectAsStateWithLifecycle().value?.version
    var focused by remember { mutableStateOf(false) }
    val press = remember { OkPress() }
    // Ocupa o sítio da barra de cima, mas fica mais ao canto do que as margens do ecrã.
    Box(Modifier.fillMaxWidth().height(TopBarHeight).graphicsLayer { translationY = -lowered() * 80.dp.toPx() }) {
        ClockPill(
            clock24h = account.clock24h,
            sleepsAt = sleepsAt,
            newVersion = newVersion != null,
            glass = { DockGlass(copies, CircleShape, it, moved = { focused to lowered() }) },
            focused = focused,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = SafeH - FullTv.PillEnd, y = FullTv.PillTop - SafeV)
                .focusRequester(focus)
                .onFocusChanged {
                    focused = it.isFocused
                    onFocusChanged(it.isFocused)
                    if (!it.isFocused) press.reset()
                }
                .onPreviewKeyEvent { e ->
                    when (e.key) {
                        Key.DirectionDown -> {
                            if (e.type == KeyEventType.KeyDown) onDown()
                            true
                        }
                        else -> press.handle(e, onClick = onSettings, onHold = {})
                    }
                }
                .semantics { contentDescription = if (newVersion != null) "${s.settings}. ${s.updateReady(newVersion)}" else s.settings }
                .focusable(),
        )
    }
}

/** Quanto se espera que um conteúdo tirado saia mesmo da lista, antes de o foco voltar a ela. */
private const val REMOVED_WAIT_MS = 1_000L

private const val HOME_SETUP_DELAY_MS = 3000L

private const val AMBIENT_FADE_MS = 1500

/** A tecla [key] para a tabela do Início. OK inclui o A e o Select do comando de jogos só a mover (como sempre). */
private fun homeKeyOf(key: Key, moving: Boolean): HomeKey = when (key) {
    Key.DirectionLeft -> HomeKey.Left
    Key.DirectionRight -> HomeKey.Right
    Key.DirectionUp -> HomeKey.Up
    Key.DirectionDown -> HomeKey.Down
    in OkKeys -> HomeKey.Ok
    Key.ButtonA, Key.ButtonSelect -> if (moving) HomeKey.Ok else HomeKey.Other
    Key.Back -> HomeKey.Back
    else -> HomeKey.Other
}

/** A altura da barra de cima (a do TopBar): as Definições em página inteira ocupam também esse sítio. */
internal val TopBarHeight = 48.dp

/** A barra de cima some-se ao abrir as Definições e volta ao fechá-las, ao ritmo do fade da página. */
private const val BAR_OUT_MS = 150
private const val BAR_IN_MS = 220

/** Sem teclas há este tempo: dá para construir, invisíveis, os separadores ainda não visitados. */
private const val PREBUILD_IDLE_MS = 1_500L

/** O destaque: a app, os conteúdos dela, o que está à vista e o que enche o fundo (null = sem imagem de fundo). */
@Immutable
private class HeroPick(val app: LauncherApp?, val items: List<WatchNextItem>, val pos: Int, val backdropItem: WatchNextItem?) {
    override fun equals(other: Any?) = other is HeroPick && other.app == app && other.items == items && other.pos == pos &&
        other.backdropItem == backdropItem

    override fun hashCode() = listOf(app, items, pos, backdropItem).hashCode()
}

private val NoHeroBackdrop = HeroBackdrop(false, null)

/**
 * Carrega a imagem de fundo do destaque ([item], lido só aqui) e põe o estado em [out]: a troca de destaque volta a
 * compor só isto, não o ecrã todo.
 */
@Composable
private fun HeroBackdropLoader(item: () -> WatchNextItem?, out: MutableState<State<HeroBackdrop>?>) {
    val state = rememberHeroBackdropState(item())
    SideEffect { if (out.value !== state) out.value = state }
}
