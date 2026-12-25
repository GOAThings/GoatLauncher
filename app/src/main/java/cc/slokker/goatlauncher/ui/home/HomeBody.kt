package cc.slokker.goatlauncher.ui.home

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.data.LauncherApp
import cc.slokker.goatlauncher.data.WatchNextItem
import cc.slokker.goatlauncher.data.areLastChannels
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.home.HomeMetrics.ColumnTileGap
import cc.slokker.goatlauncher.ui.home.HomeMetrics.DockPadding
import cc.slokker.goatlauncher.ui.home.HomeMetrics.TileGap
import cc.slokker.goatlauncher.ui.home.HomeMetrics.TilesRowWidth
import cc.slokker.goatlauncher.ui.theme.GoatColors
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import kotlin.math.abs

/*
 * O corpo do Início, igual no ecrã inicial e na pré-visualização da Aparência: a disposição de cada estilo
 * (HomeBody), o "Continuar a ver" de cada estilo (ContinueSection), as caixas dos favoritos, o fundo do destaque e os
 * véus. O ecrã inicial põe aqui os banners com foco e as ações; a pré-visualização, banners só desenhados e nenhuma ação.
 */

/** O que as secções do "Continuar a ver" fazem com as teclas. A pré-visualização não faz nada ([None]). */
@Immutable
internal class SectionActions(
    /** OK num conteúdo: continua-o na app. */
    val open: (WatchNextItem) -> Unit = {},
    /** Manter OK num conteúdo (ou o botão Menu): abre o menu dele nesse sítio. */
    val hold: (WatchNextItem, MenuAnchor) -> Unit = { _, _ -> },
    /** ‹ › no destaque e no carrossel. */
    val prev: () -> Unit = {},
    val next: () -> Unit = {},
    /** O cartão [i] da fila ficou com o foco (apps ao lado: o destaque passa para ele). */
    val focusItem: (Int) -> Unit = {},
    /** ↓ volta à app do "Continuar a ver" (ver [downGoesTo]). */
    val down: (LauncherApp) -> Unit = {},
    /** Por onde o foco volta à secção quando se fecha o menu de um conteúdo (null na pré-visualização). */
    val focus: FocusRequester? = null,
    /** O cartão que fica com o foco se o que o tinha saiu da fila (o que ficou no lugar dele); senão é o primeiro. */
    val returnCard: () -> Int = { 0 },
) {
    companion object {
        val None = SectionActions()
    }
}

/**
 * A disposição do Início no estilo [style]. [section] é o "Continuar a ver" (recebe o modificador do sítio dele),
 * [favorites] a caixa dos favoritos (fila, coluna ou doca), [moveHint] a ajuda "Mantém OK para reordenar".
 * Apple TV: a [page] desce para [below] (as outras apps), por baixo do primeiro ecrã. [film]: o filme no ecrã (null sem os
 * filmes da semana no fundo); com a página dele aberta, os favoritos saem por baixo (os da coluna, pelo lado).
 */
@Composable
internal fun HomeBody(
    style: HomeStyle,
    section: @Composable (Modifier) -> Unit,
    favorites: @Composable () -> Unit,
    moveHint: @Composable (Modifier) -> Unit,
    page: HomePage? = null,
    film: FilmSlots? = null,
    below: @Composable () -> Unit = {},
) {
    when {
        style == HomeStyle.FullAppleTv -> FullTvBody(section, favorites, moveHint, page, film, below)
        film == null -> StyleBody(style, section, favorites, moveHint, page, below)
        else -> Box(Modifier.fillMaxSize()) {
            val column = style == HomeStyle.SideColumn
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val away = film.opened()
                    if (column) translationX = away * ColumnAway.toPx() * (if (rtl) 1 else -1) else translationY = away * FavoritesAway.toPx()
                },
            ) {
                StyleBody(
                    style,
                    section = { m -> if (column) Box(m, contentAlignment = Alignment.BottomStart) { Box(Modifier.padding(bottom = SideHint)) { film.hint() } } else section(m) },
                    favorites,
                    moveHint = { m -> Box(m) { film.hint() } },
                    page,
                    below,
                )
            }
            // De uma ponta à outra do ecrã, por baixo da barra de cima.
            Box(Modifier.fillMaxSize().extend(up = SafeV + TopBarHeight, down = SafeV).bleed(SafeH)) { film.layer(this) }
        }
    }
}

/** Quanto os favoritos andam para sair do ecrã: a fila (ou a doca) para baixo, a coluna para o lado. */
private val FavoritesAway = 200.dp
private val ColumnAway = SafeH + HomeMetrics.ColumnTileWidth + 30.dp

/** Apps ao lado: a que distância do fundo fica a ajuda do filme, por baixo do logótipo dele. */
private val SideHint = 128.dp

/** Apps ao lado: o espaço entre a coluna e o que está à direita. */
internal val ColumnGap = 48.dp

/** A disposição de cada estilo (menos o tema Apple TV, ver FullTvBody). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StyleBody(
    style: HomeStyle,
    section: @Composable (Modifier) -> Unit,
    favorites: @Composable () -> Unit,
    moveHint: @Composable (Modifier) -> Unit,
    page: HomePage?,
    below: @Composable () -> Unit,
) {
    when (style) {
        HomeStyle.FullAppleTv -> Unit
        // ---- Apple TV: cartões grandes, a doca dos favoritos e, a descer, as outras apps ----
        HomeStyle.AppleTv -> BoxWithConstraints(Modifier.fillMaxSize()) {
            val screen = maxHeight
            // O primeiro ecrã: os cartões em cima e a doca em baixo; as outras apps começam por baixo dele.
            val firstScreen: @Composable () -> Unit = {
                Column(Modifier.fillMaxWidth().height(screen), horizontalAlignment = Alignment.CenterHorizontally) {
                    section(Modifier.weight(1f).fillMaxWidth())
                    moveHint(Modifier.padding(bottom = 8.dp))
                    Box(if (page != null) Modifier.onSizeChanged { page.dockHeight(it.height) } else Modifier) { favorites() }
                }
            }
            if (page == null) {
                firstScreen()
                return@BoxWithConstraints
            }
            val density = LocalDensity.current
            SideEffect { page.fit(screen, density) }
            CompositionLocalProvider(LocalBringIntoViewSpec provides page) {
                Column(
                    Modifier
                        .fillMaxSize()
                        // A descer, a doca e as filas passam por trás da barra de cima e apagam-se aí.
                        .extend(up = BehindBar, down = SafeV)
                        // De um lado ao outro do ecrã: o que rola é cortado à volta, e com as margens de fora os cartões
                        // que continuam para lá do ecrã acabavam antes da borda.
                        .bleed(SafeH)
                        .fadeBehindBar { page.scroll.value > 0 }
                        .verticalScroll(page.scroll)
                        .padding(start = SafeH, top = BehindBar, end = SafeH),
                ) {
                    firstScreen()
                    below()
                }
            }
        }
        // ---- Apps ao lado: os favoritos à esquerda, o que a app com foco tem à direita ----
        HomeStyle.SideColumn -> Row(Modifier.fillMaxSize().padding(top = 12.dp)) {
            favorites()
            Spacer(Modifier.width(ColumnGap))
            section(Modifier.weight(1f).fillMaxHeight())
        }
        // ---- O carrossel ocupa o espaço por cima dos favoritos ----
        HomeStyle.Carousel -> Column(Modifier.fillMaxSize()) {
            section(Modifier.weight(1f).fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            FavoritesBlock(favorites, moveHint)
        }
        // A secção fica numa caixa de tamanho fixo, encostada a baixo: enquanto ela muda de altura (a troca entre
        // favoritos anima o tamanho), só a caixa volta a medir. Solta na coluna, a fila dos favoritos ficava com
        // outro espaço a cada frame e media-se outra vez durante toda a animação.
        HomeStyle.Shelf, HomeStyle.Spotlight, HomeStyle.AllApps -> Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomStart) { section(Modifier) }
            Spacer(Modifier.height(28.dp))
            FavoritesBlock(favorites, moveHint)
        }
        HomeStyle.CardRow -> Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomStart) { section(Modifier) }
            Spacer(Modifier.height(12.dp))
            FavoritesBlock(favorites, moveHint)
        }
    }
}

/** A fila dos favoritos com a ajuda por cima (sem título). */
@Composable
private fun FavoritesBlock(favorites: @Composable () -> Unit, moveHint: @Composable (Modifier) -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        moveHint(Modifier)
        Spacer(Modifier.height(12.dp))
        favorites()
    }
}

/** A ajuda "Mantém OK para reordenar" ([text]), alinhada com a fila; [alpha] lê-se só ao desenhar. */
@Composable
internal fun MoveHintText(text: String, alpha: () -> Float, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.width(TilesRowWidth).graphicsLayer { this.alpha = alpha() },
        style = MaterialTheme.typography.labelSmall,
        color = GoatColors.TextFaint,
        textAlign = TextAlign.End,
    )
}

/** Os favoritos numa fila, à largura de cinco banners (maiores no tema Apple TV). */
@Composable
internal fun FavoritesRow(modifier: Modifier = Modifier, width: Dp = TilesRowWidth, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.width(width),
        horizontalArrangement = Arrangement.spacedBy(TileGap, Alignment.CenterHorizontally),
        content = content,
    )
}

/** Apps ao lado: os favoritos numa coluna, mais pequenos e sem nome (a app com foco diz-se à direita). */
@Composable
internal fun FavoritesColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(ColumnTileGap, Alignment.CenterVertically),
        content = content,
    )
}

/**
 * A doca da Apple TV: só os favoritos (uma fila com [width]), numa barra de vidro ([glass], ver DockGlass) à medida deles,
 * com folga para o banner aumentado das pontas (pode passar um pouco das margens).
 */
@Composable
internal fun Dock(glass: @Composable (Modifier) -> Unit, width: Dp = TilesRowWidth, content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.requiredWidth(width + DockPadding * 2), contentAlignment = Alignment.Center) {
        glass(Modifier.matchParentSize())
        Box(Modifier.padding(DockPadding), contentAlignment = Alignment.Center, content = content)
    }
}

/**
 * O "Continuar a ver" de [app] no estilo [style]: os [items], com o [index] em destaque. Entre apps troca com um fade
 * (o estilo de cada um). [showLogo]: o conteúdo não enche o fundo, por isso o logo aparece no texto do destaque.
 * Na lista de todas as apps, [app] é a do conteúdo em destaque e [appNames] o nome de cada uma, por pacote.
 */
@Composable
internal fun ContinueSection(
    style: HomeStyle,
    app: LauncherApp?,
    items: List<WatchNextItem>,
    index: Int,
    showLogo: Boolean,
    actions: SectionActions,
    modifier: Modifier = Modifier,
    appNames: Map<String, String> = emptyMap(),
) {
    val current = app?.takeIf { items.isNotEmpty() }
    when (style) {
        // Os cartões novos constroem-se primeiro e só depois há fade: na SHIELD construí-los levava um frame de ~40 ms,
        // e com o AnimatedContent ele caía no início do fade (a doca perdia um frame a cada troca de app).
        HomeStyle.AppleTv, HomeStyle.FullAppleTv -> BuildThenFade(
            modulateAlpha = true,
            target = current?.let { it to items },
            keyOf = { it?.first?.packageName },
            outMs = 120,
            inMs = 220,
            inDelayMs = 60,
            modifier = modifier,
            // O que sai fica construído (invisível): desfazê-lo no fim do fade custava um frame.
            keepAlive = 1,
        ) { section ->
            if (section != null) {
                TopShelfRow(section.second, actions = actions, modifier = Modifier.downGoesTo(section.first, actions))
            } else {
                Spacer(Modifier.fillMaxSize())
            }
        }
        HomeStyle.SideColumn -> BuildThenFade(
            modulateAlpha = true,
            target = current?.let { it to items },
            keyOf = { it?.first?.packageName },
            outMs = 120,
            inMs = 220,
            inDelayMs = 60,
            modifier = modifier,
            // O que sai fica construído (invisível): desfazê-lo no fim do fade custava um frame.
            keepAlive = 1,
        ) { section ->
            if (section != null) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Bottom) {
                    // O destaque é o cartão com foco (o primeiro, enquanto o foco está nas apps).
                    val hero = section.second.getOrNull(index) ?: section.second.first()
                    AnimatedContent(
                        targetState = hero,
                        contentKey = { it.id },
                        transitionSpec = {
                            (fadeIn(tween(260, delayMillis = 60)) togetherWith fadeOut(tween(140)))
                                .using(SizeTransform(clip = false))
                        },
                        label = "sideHero",
                        // O logo de um canal ao lado do texto, como nos destaques: por cima, a fila de cartões descia e cortava-se.
                    ) { shown -> HeroText(section.first, shown, showLogo = showLogo, logoBeside = shown.isChannel) }
                    Spacer(Modifier.height(24.dp))
                    ContinueWatchingRow(section.first, section.second, actions, onFocusItem = actions.focusItem)
                }
            } else {
                Spacer(Modifier.fillMaxSize())
            }
        }
        HomeStyle.Carousel -> BuildThenFade(
            modulateAlpha = true,
            target = current,
            keyOf = { it?.packageName },
            outMs = 140,
            inMs = 260,
            inDelayMs = 80,
            modifier = modifier,
            // O que sai fica construído (invisível): desfazê-lo no fim do fade custava um frame.
            keepAlive = 1,
        ) { shown ->
            // A app que está a sair não desenha os conteúdos da que entra (os [items] já são os novos).
            if (shown != null && items.firstOrNull()?.packageName == shown.packageName) {
                CarouselShelf(
                    app = shown,
                    items = items,
                    index = index,
                    actions = actions,
                    modifier = Modifier.fillMaxSize().padding(vertical = 16.dp).downGoesTo(shown, actions),
                )
            } else {
                Spacer(Modifier.fillMaxSize())
            }
        }
        // Como na Apple TV: o destaque novo constrói-se primeiro (na SHIELD ~30 ms) e só depois há fade.
        HomeStyle.Shelf, HomeStyle.Spotlight, HomeStyle.AllApps -> BuildThenFade(
            modulateAlpha = true,
            target = current,
            // Numa só lista de todas as apps, ir de uma para outra é só mudar de conteúdo (ver ShelfHero).
            keyOf = { if (style == HomeStyle.AllApps) it != null else it?.packageName },
            outMs = 140,
            inMs = 260,
            inDelayMs = 80,
            modifier = modifier,
            // O que sai fica construído (invisível): desfazê-lo no fim do fade custava um frame.
            keepAlive = 1,
            // Encostados a baixo: o guardado continua a medir-se na mesma caixa e pode ser mais alto do que o atual.
            contentAlignment = Alignment.BottomStart,
        ) { shown ->
            val item = items.getOrNull(index)
            if (shown != null && item != null && item.packageName == shown.packageName) {
                // Os que vêm depois deste (e, no fim da lista, os do princípio).
                val following = remember(items, index) { items.drop(index + 1) + items.take(index) }
                val channels = remember(items) { items.areLastChannels }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.Bottom) {
                    ShelfHero(
                        app = shown,
                        item = item,
                        count = items.size,
                        showLogo = showLogo,
                        channels = if (channels && style == HomeStyle.Shelf) following else emptyList(),
                        actions = actions,
                        // O painel ao lado tem sempre a largura dele: um título comprido corta-se antes de lá chegar.
                        modifier = Modifier.weight(1f).downGoesTo(shown, actions),
                    )
                    val next = following.take(UP_NEXT_SHOWN)
                    val more = following.size - next.size
                    when {
                        style == HomeStyle.Shelf -> Unit
                        style == HomeStyle.AllApps -> UpNextPanel(next, more, details = DetailsStyle.Brief, appNames = appNames)
                        // O GoatTV: os últimos canais, com o que está a dar em cada um.
                        channels -> UpNextPanel(next, more, details = DetailsStyle.Brief, title = LocalStrings.current.lastChannels)
                        // Um canal: o que vai dar nele, não os outros canais da app.
                        item.isChannel -> ChannelUpNextPanel(item)
                        else -> UpNextPanel(next, more)
                    }
                }
            } else {
                Spacer(Modifier.fillMaxWidth())
            }
        }
        // Entre favoritos, a secção troca com um fade (e a altura acompanha), em vez de saltar.
        HomeStyle.CardRow -> AnimatedContent(
            targetState = current?.let { it to items },
            contentKey = { it?.first?.packageName },
            transitionSpec = {
                (fadeIn(tween(220, delayMillis = 60)) togetherWith fadeOut(tween(120)))
                    .using(SizeTransform(clip = false) { _, _ -> tween(220, easing = FastOutSlowInEasing) })
            },
            modifier = modifier,
            label = "continue",
        ) { section ->
            if (section != null) {
                ContinueWatchingRow(section.first, section.second, actions, modifier = Modifier.downGoesTo(section.first, actions))
            } else {
                Spacer(Modifier.fillMaxWidth())
            }
        }
    }
}

/**
 * ↓ no "Continuar a ver" de [app] volta a ela (ver [SectionActions.down]), como no tvOS. Por si, o foco ia para o banner
 * que estivesse por baixo do meio do destaque: quem subia da primeira app descia na terceira.
 */
private fun Modifier.downGoesTo(app: LauncherApp, actions: SectionActions): Modifier = onPreviewKeyEvent { e ->
    if (e.key != Key.DirectionDown) return@onPreviewKeyEvent false
    if (e.type == KeyEventType.KeyDown) actions.down(app)
    true
}

/** Quantos conteúdos seguintes mostra o painel da "Destaque e a seguir". */
private const val UP_NEXT_SHOWN = 3

/** Se a imagem do conteúdo em destaque enche o fundo e, quando já carregou, a imagem. */
@Immutable
internal class HeroBackdrop(val fullBleed: Boolean, val loaded: Painter?)

/**
 * O fundo do destaque: a imagem de [item], se tiver a forma do ecrã (16:9). Os logos quadrados (ex.: canais da
 * GoatTV) não enchem o ecrã: fica o fundo normal e o logo aparece pequeno no texto.
 */
@Composable
internal fun rememberHeroBackdrop(item: WatchNextItem?): HeroBackdrop = rememberHeroBackdropState(item).value

/**
 * O mesmo que [rememberHeroBackdrop], mas sem o ler: quando a imagem acaba de carregar só volta a compor quem lê o
 * estado (o fundo e o texto do destaque), não quem o pediu. No ecrã inicial era o ecrã todo, mais um frame comprido
 * (na SHIELD ~45 ms) logo a seguir ao do destaque novo.
 */
@Composable
internal fun rememberHeroBackdropState(item: WatchNextItem?): State<HeroBackdrop> {
    val painter = rememberAsyncImagePainter(ImageRequest.Builder(LocalContext.current).data(item?.imageUri).build())
    val painterState = painter.state.collectAsState()
    // A última decisão já tomada (não é estado: só se lê enquanto a imagem seguinte carrega).
    val lastFullBleed = remember { booleanArrayOf(false) }
    return remember(item, painterState) {
        derivedStateOf {
            val state = painterState.value
            val size = (state as? AsyncImagePainter.State.Success)?.painter?.intrinsicSize
            // Enquanto a imagem do conteúdo seguinte carrega, vale a decisão do anterior: o fundo não cai para o papel
            // de parede e o logo pequeno não aparece por um instante (o texto saltava).
            val pending = state is AsyncImagePainter.State.Loading || state is AsyncImagePainter.State.Empty
            // Os canais em direto (ex.: GoatTV) só têm o logo: nunca enchem o ecrã, mesmo que o logo seja largo.
            val fullBleed = item != null && !item.isChannel && item.imageUri != null && (
                if (pending) lastFullBleed[0]
                else size != null && size.height > 0f && abs(size.width / size.height - 16f / 9f) < 0.25f
                )
            if (!pending) lastFullBleed[0] = fullBleed
            HeroBackdrop(fullBleed, (state as? AsyncImagePainter.State.Success)?.painter)
        }
    }
}

/**
 * Desenha o fundo do destaque ([visible]). Mostra o último conteúdo que enche o ecrã: ao sair (fade), fica nessa
 * imagem, em vez de mostrar por um instante, em ecrã inteiro, o logo do canal para onde se foi. Só muda para a imagem
 * nova quando ela já carregou, e passa de uma para a outra com um crossfade. [shade]: ver PictureFade.
 */
@Composable
internal fun HeroBackdropImage(backdrop: HeroBackdrop, visible: Boolean, shade: Float = 0f) {
    var shown by remember { mutableStateOf<Painter?>(null) }
    if (backdrop.fullBleed && backdrop.loaded != null) shown = backdrop.loaded
    val show = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible) { show.animateTo(if (visible) 1f else 0f, tween(if (visible) 400 else 300)) }
    PictureFade(shown, ms = 450, shade = shade, alpha = { show.value })
}

/** O véu de cima e de baixo, sempre à vista: a que altura do ecrã (0 em cima, 1 em baixo) e quanto escurece. */
private val ScreenVeil = listOf(0f to 0.45f, 0.25f to 0f, 0.45f to 0f, 1f to 0.78f)

/** Quanto [ScreenVeil] escurece à altura [y] do ecrã. */
internal fun screenVeil(y: Float): Float {
    val at = y.coerceIn(0f, 1f)
    val next = ScreenVeil.indexOfFirst { it.first >= at }.coerceAtLeast(1)
    val (y0, a0) = ScreenVeil[next - 1]
    val (y1, a1) = ScreenVeil[next]
    return a0 + (a1 - a0) * (at - y0) / (y1 - y0)
}

/**
 * Os véus por cima do fundo, para o texto se ler sobre qualquer imagem: em cima e em baixo (sempre), à esquerda
 * ([side], com destaque; à direita em árabe, onde o texto está), por cima de tudo ([columnDim], apps ao lado sobre uma
 * imagem) e o das Apps e Definições ([appsDim]). Os valores leem-se só ao desenhar (animá-los não volta a compor o ecrã).
 */
@Composable
internal fun HomeScrims(side: () -> Float, columnDim: () -> Float, appsDim: () -> Float) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(*ScreenVeil.map { (at, black) -> at to Color.Black.copy(alpha = black) }.toTypedArray())))
    // A transparência vai no próprio desenho, sem camadas: uma camada do ecrã inteiro a meio de um fade custava, na SHIELD
    // a 4K, uns 10 ms de GPU por frame.
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val sideBrush = remember(rtl) {
        val end = Float.POSITIVE_INFINITY
        Brush.horizontalGradient(
            0f to Color.Black.copy(alpha = 0.7f),
            0.45f to Color.Black.copy(alpha = 0.35f),
            0.75f to Color.Transparent,
            startX = if (rtl) end else 0f,
            endX = if (rtl) 0f else end,
        )
    }
    Spacer(
        Modifier.fillMaxSize().drawBehind {
            side().takeIf { it > 0f }?.let { drawRect(sideBrush, alpha = it) }
            columnDim().takeIf { it > 0f }?.let { drawRect(Color.Black, alpha = 0.45f * it) }
            appsDim().takeIf { it > 0f }?.let { drawRect(Color.Black, alpha = 0.6f * it) }
        },
    )
}
