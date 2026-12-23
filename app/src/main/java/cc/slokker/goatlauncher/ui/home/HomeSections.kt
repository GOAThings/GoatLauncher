package cc.slokker.goatlauncher.ui.home

import cc.slokker.goatlauncher.ui.common.ArmedScale
import cc.slokker.goatlauncher.ui.common.OkPress
import cc.slokker.goatlauncher.ui.home.HomeMetrics.TopShelfCardMax
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.data.LauncherApp
import cc.slokker.goatlauncher.data.WatchNextItem
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.common.GoatIcons
import cc.slokker.goatlauncher.ui.theme.GoatColors
import cc.slokker.goatlauncher.ui.theme.GoatShapes
import coil3.compose.AsyncImage
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints

/** A margem dos lados do ecrã, e a de cima e de baixo (ver TvSafePadding). */
internal val SafeH = 48.dp
internal val SafeV = 27.dp

/**
 * O destaque do "Continuar a ver": o conteúdo mais recente do favorito com foco, em grande.
 * Recebe o foco (↑ a partir dos favoritos): ‹ › passa pelos outros conteúdos, OK continua, manter OK abre o menu dele.
 * [showLogo]: a imagem não enche o ecrã (ex.: logo de um canal), por isso aparece pequena aqui.
 * [channels]: os últimos canais que vêm a seguir a este, em logos ao lado do "Continuar" (ver [ChannelLogos]).
 */
@Composable
internal fun ShelfHero(
    app: LauncherApp,
    item: WatchNextItem,
    count: Int,
    showLogo: Boolean,
    channels: List<WatchNextItem>,
    actions: SectionActions,
    modifier: Modifier = Modifier,
) {
    val s = LocalStrings.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val press = remember { OkPress() }
    val armedScale by animateFloatAsState(if (press.armed) ArmedScale else 1f, tween(120), label = "armed")
    // Onde está o "Continuar": o menu do conteúdo abre ao lado dele (só se lê ao abrir).
    val button = remember { arrayOfNulls<LayoutCoordinates>(1) }
    // Em árabe o ecrã lê-se da direita para a esquerda, e a lista também: o que vem a seguir está à esquerda.
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Para que lado vai a troca de conteúdo (‹ ou ›): o texto entra desse lado.
    var direction by remember { mutableIntStateOf(1) }
    Column(
        modifier
            .returnsFocus(actions)
            .onFocusChanged { if (!it.isFocused) press.reset() }
            .onPreviewKeyEvent { e ->
                when (e.key) {
                    Key.DirectionLeft, Key.DirectionRight -> {
                        if (e.type == KeyEventType.KeyDown) {
                            val right = e.key == Key.DirectionRight
                            direction = if (right) 1 else -1
                            if (right != rtl) actions.next() else actions.prev()
                        }
                        true
                    }
                    else -> press.handle(
                        e,
                        onClick = { actions.open(item) },
                        onHold = { actions.hold(item, MenuAnchor(button[0].windowBounds(), beside = true)) },
                    )
                }
            }
            .focusable(interactionSource = interaction),
    ) {
        // ‹ › trocam o conteúdo a deslizar para o lado para onde se anda. O novo constrói-se primeiro (na SHIELD o
        // frame em que se compõe custava um frame à animação) e fica encostado a baixo, como os botões por baixo dele.
        // A app vai com o conteúdo: numa lista de várias apps, o que sai fica com o nome da sua.
        BuildThenFade(
            modulateAlpha = true,
            target = app to item,
            keyOf = { it.second.id },
            outMs = 160,
            inMs = 260,
            inDelayMs = 40,
            modifier = Modifier.widthIn(max = HeroTextMax),
            contentAlignment = Alignment.BottomStart,
            slideInFraction = direction / 8f,
            slideOutFraction = -direction / 8f,
        // Os canais (nomes curtos) têm o logo ao lado: por cima, com o programa, o progresso e o "a seguir", subia até à
        // barra de cima. Os outros (títulos compridos) ficam com ele por cima, para o título caber.
        ) { (owner, shown) -> HeroText(owner, shown, showLogo, logoBeside = shown.isChannel) }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // Parece um botão: com foco fica na cor da marca, com o anel do foco (o foco está no destaque inteiro).
            Row(
                Modifier
                    .onPlaced { button[0] = it }
                    .graphicsLayer {
                        scaleX = armedScale
                        scaleY = armedScale
                    }
                    .then(if (focused) Modifier.border(2.dp, GoatColors.FocusRing, GoatShapes.Control) else Modifier)
                    .background(if (focused) GoatColors.Brand else Color.White.copy(alpha = 0.18f), GoatShapes.Control)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(GoatIcons.Play, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(s.continueNow, style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
            if (channels.isNotEmpty()) {
                ChannelLogos(channels)
            } else if (count > 1) {
                Text(s.shelfMore(count - 1), style = MaterialTheme.typography.labelMedium, color = GoatColors.TextFaint)
            }
        }
    }
}

/** A largura máxima do texto do destaque (a fila dos logos por baixo pode ser mais comprida). */
private val HeroTextMax = 640.dp

/**
 * Os últimos canais, ao lado do "Continuar": o logo de cada um, pela ordem de ›, e quantos não cabem. Só se veem: o foco
 * fica no destaque, e é ‹ › que passa por eles.
 */
@Composable
private fun ChannelLogos(channels: List<WatchNextItem>) {
    val shown = channels.take(CHANNEL_LOGOS)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("‹ ›", style = MaterialTheme.typography.labelMedium, color = GoatColors.TextFaint)
        // A lista muda com ‹ ›: troca com um fade, em vez de saltar (como o painel "A seguir").
        AnimatedContent(
            targetState = shown,
            contentKey = { list -> list.map { it.id } },
            transitionSpec = { fadeIn(tween(260, delayMillis = 60)) togetherWith fadeOut(tween(140)) },
            label = "channelLogos",
        ) { list ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { list.forEach { ChannelLogo(it) } }
        }
        if (channels.size > shown.size) {
            Text("+${channels.size - shown.size}", style = MaterialTheme.typography.labelMedium, color = GoatColors.TextFaint)
        }
    }
}

/** O logo de um canal num cartão pequeno; sem logo (ou se não carregar), o nome dele. */
@Composable
private fun ChannelLogo(item: WatchNextItem) {
    // Sem logo, a GoatTV publica o banner dela: numa fila de logos eram todos iguais.
    val logo = item.imageUri?.takeIf { !it.startsWith("android.resource:") }
    var failed by remember(logo) { mutableStateOf(logo == null) }
    Box(
        Modifier.size(width = 80.dp, height = 45.dp).background(GoatColors.CardSurface, GoatShapes.Control).padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (failed) {
            Text(
                item.title,
                style = MaterialTheme.typography.labelSmall,
                color = GoatColors.TextDim,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            AsyncImage(
                model = logo,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Quantos logos cabem ao lado do "Continuar". */
private const val CHANNEL_LOGOS = 6

/**
 * O foco volta a este elemento quando se fecha o menu de um conteúdo (ver [SectionActions.focus]): ao destaque, ou a uma
 * fila de cartões. Na fila tem de vir antes do focusRestorer, que é quem escolhe o cartão: aquele em que o menu se
 * abriu ou, se esse saiu da lista, o [SectionActions.returnCard].
 */
@Composable
internal fun Modifier.returnsFocus(actions: SectionActions): Modifier {
    val focus = actions.focus ?: return this
    // Os que estão a sair e os guardados continuam construídos: o foco é só do que está à vista.
    return if (LocalFadeSlotActive.current) focusRequester(focus) else this
}

/** Uma fila de cartões: a posição dela e, para quando a lista muda, o primeiro que tinha e o cartão com foco. */
private class CardRowState(val list: LazyListState, var newest: Long?) {
    /** O id do cartão com foco (null: o foco não está na fila). Não é estado: só se lê quando a lista muda. */
    var focused: Long? = null
        private set

    fun focusChanged(item: WatchNextItem, hasFocus: Boolean) {
        if (hasFocus) focused = item.id else if (focused == item.id) focused = null
    }
}

/**
 * O estado de uma fila com os [items]. Quando o primeiro passa a ser outro (viu-se outra coisa na app), a fila volta ao
 * princípio: por si, ela não larga o cartão que estava à vista, e o mais recente ficava escondido à esquerda do ecrã.
 * Com o foco num cartão mais à frente fica onde está. [onFocusItem] recebe o lugar do cartão com foco também quando é a
 * lista que muda por baixo dele.
 */
@Composable
private fun rememberCardRow(items: List<WatchNextItem>, onFocusItem: (Int) -> Unit = {}): CardRowState {
    val list = rememberLazyListState()
    val row = remember { CardRowState(list, items.firstOrNull()?.id) }
    LaunchedEffect(items) {
        val at = row.focused?.let { id -> items.indexOfFirst { it.id == id } }
        val newest = items.firstOrNull()?.id
        if (newest != row.newest) {
            row.newest = newest
            if (at == null || at <= 0) list.scrollToItem(0)
        }
        if (at != null) onFocusItem(at.coerceAtLeast(0))
    }
    return row
}

/**
 * Como no tvOS, uma fila só anda quando o elemento com foco ia sair dela (com [margin] de folga para o
 * cartão aumentado). O comportamento por defeito na TV centra o foco.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun rememberEdgeScroll(margin: Dp): BringIntoViewSpec {
    val px = with(LocalDensity.current) { margin.toPx() }
    return remember(px) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val before = offset - px
                val after = offset + size + px - containerSize
                return when {
                    before < 0 -> before
                    after > 0 -> after
                    else -> 0f
                }
            }
        }
    }
}

/** Alarga o elemento [horizontal] para cada lado, para lá das margens do pai (ex.: até às bordas do ecrã). */
internal fun Modifier.bleed(horizontal: Dp): Modifier = layout { measurable, constraints ->
    val extra = horizontal.roundToPx() * 2
    val placeable = measurable.measure(
        constraints.copy(minWidth = constraints.minWidth + extra, maxWidth = constraints.maxWidth + extra),
    )
    layout(placeable.width - extra, placeable.height) { placeable.place(-extra / 2, 0) }
}

/**
 * Disposição Apple TV: o "Continuar a ver" do favorito com foco em cartões grandes, por cima da doca.
 * Os cartões ocupam a altura que sobra (até [TopShelfCardMax]).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TopShelfRow(items: List<WatchNextItem>, actions: SectionActions, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val first = remember { FocusRequester() }
    val row = rememberCardRow(items)
    val returnCard = actions.returnCard().coerceIn(0, items.lastIndex.coerceAtLeast(0))
    BoxWithConstraints(modifier.fillMaxSize()) {
        // O título da secção, as margens da fila (para o cartão aumentado) e o título do cartão com foco.
        // Com canais em direto, mais uma linha por baixo do cartão (o programa seguinte).
        val extra = if (items.any { it.isChannel && it.airing != null }) 24.dp else 0.dp
        val cardHeight = (maxHeight - 74.dp - extra).coerceIn(100.dp, TopShelfCardMax)
        Column {
            Text(
                s.continueWatching,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = GoatColors.TextDim,
                modifier = Modifier.padding(start = 4.dp, top = 4.dp),
            )
            CompositionLocalProvider(LocalBringIntoViewSpec provides rememberEdgeScroll(SafeH + 8.dp)) {
                LazyRow(
                    state = row.list,
                    // Ao descer de cima ou subir da doca, entra no último cartão visitado, ou no primeiro.
                    modifier = Modifier.bleed(SafeH).returnsFocus(actions).focusRestorer(first),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    contentPadding = PaddingValues(start = SafeH + 4.dp, end = SafeH + 4.dp, top = 12.dp, bottom = 4.dp),
                ) {
                    itemsIndexed(items, key = { _, item -> item.id }) { i, item ->
                        TopShelfCard(
                            item = item,
                            height = cardHeight,
                            onClick = { actions.open(item) },
                            onHold = { actions.hold(item, MenuAnchor(it)) },
                            modifier = (if (i == returnCard) Modifier.focusRequester(first) else Modifier)
                                .onFocusChanged { row.focusChanged(item, it.hasFocus) },
                        )
                    }
                }
            }
        }
    }
}


/**
 * O estilo "fila de cartões": o "Continuar a ver" do favorito com foco, por cima dos favoritos. [onFocusItem]: o lugar
 * do cartão com foco (as apps ao lado: o destaque é ele).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ContinueWatchingRow(
    app: LauncherApp,
    items: List<WatchNextItem>,
    actions: SectionActions,
    modifier: Modifier = Modifier,
    onFocusItem: (Int) -> Unit = {},
) {
    val s = LocalStrings.current
    val first = remember { FocusRequester() }
    val row = rememberCardRow(items, onFocusItem)
    val returnCard = actions.returnCard().coerceIn(0, items.lastIndex.coerceAtLeast(0))
    Column(modifier) {
        Text(s.continueIn(app.label), style = MaterialTheme.typography.titleSmall, color = GoatColors.TextDim, modifier = Modifier.padding(start = 4.dp))
        CompositionLocalProvider(LocalBringIntoViewSpec provides rememberEdgeScroll(SafeH + 8.dp)) {
            LazyRow(
                state = row.list,
                // Ao subir dos favoritos, entra no último cartão visitado desta app, ou no primeiro.
                // A fila vai até às bordas do ecrã (os cartões passam pela margem em vez de serem cortados nela).
                modifier = Modifier.bleed(SafeH).returnsFocus(actions).focusRestorer(first),
                horizontalArrangement = RowSpacing,
                contentPadding = PaddingValues(start = SafeH + 4.dp, end = SafeH + 4.dp, top = 10.dp, bottom = 4.dp),
            ) {
                itemsIndexed(items, key = { _, item -> item.id }) { i, item ->
                    WatchNextCard(
                        item = item,
                        onClick = { actions.open(item) },
                        onHold = { actions.hold(item, MenuAnchor(it)) },
                        modifier = (if (i == returnCard) Modifier.focusRequester(first) else Modifier)
                            .onFocusChanged {
                                row.focusChanged(item, it.hasFocus)
                                if (it.hasFocus) onFocusItem(i)
                            },
                    )
                }
            }
        }
    }
}
