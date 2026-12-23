package cc.slokker.goatlauncher.ui.home

import cc.slokker.goatlauncher.ui.common.ArmedScale
import cc.slokker.goatlauncher.ui.common.OkPress
import cc.slokker.goatlauncher.ui.home.HomeMetrics.CarouselMax
import cc.slokker.goatlauncher.ui.home.HomeMetrics.CarouselSideScale
import cc.slokker.goatlauncher.ui.home.HomeMetrics.CarouselGap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.min
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.data.LauncherApp
import cc.slokker.goatlauncher.data.WatchNextItem
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.common.glass
import cc.slokker.goatlauncher.ui.theme.GoatColors
import cc.slokker.goatlauncher.ui.theme.GoatShapes
import cc.slokker.goatlauncher.ui.theme.ShelfTitleStyle
import cc.slokker.goatlauncher.ui.theme.tabular
import cc.slokker.goatlauncher.ui.theme.tracking
import coil3.compose.AsyncImage

/*
 * As disposições "Destaque e a seguir", "Apps ao lado" e "Carrossel" (Definições → Aparência). O ecrã inicial
 * (HomeScreen) decide qual mostra; aqui ficam as partes só delas, e o texto do destaque, que todas usam.
 */

/**
 * O texto do destaque: a app, o título, "T2 E1 · faltam 6 min" (ou o programa de um canal) e o progresso.
 * [showLogo]: a imagem não enche o ecrã (ex.: logo de um canal), por isso aparece pequena: por cima do texto, ou
 * ao lado dele com [logoBeside] (o destaque do Início: por cima, com o programa, o progresso e o "a seguir", o
 * logo subia até debaixo da barra de cima).
 */
@Composable
fun HeroText(app: LauncherApp, item: WatchNextItem, showLogo: Boolean, modifier: Modifier = Modifier, logoBeside: Boolean = false) {
    val logo = showLogo && item.imageUri != null
    if (logo && logoBeside) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            HeroLogo(item, Modifier.padding(end = 28.dp))
            HeroLines(app, item, Modifier.weight(1f, fill = false))
        }
    } else {
        Column(modifier) {
            if (logo) HeroLogo(item, Modifier.padding(bottom = 16.dp))
            HeroLines(app, item)
        }
    }
}

/** Sem imagem de fundo (ex.: logo de um canal): o logo aparece num cartão, como na fila de cartões. */
@Composable
private fun HeroLogo(item: WatchNextItem, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(width = 176.dp, height = 99.dp)
            .background(GoatColors.CardSurface, GoatShapes.Control)
            .padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(model = item.imageUri, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
    }
}

/** As linhas de texto do destaque (ver [HeroText]). */
@Composable
private fun HeroLines(app: LauncherApp, item: WatchNextItem, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    // O programa a dar muda à hora certa, como o OnAirLine por baixo (o mesmo minuto).
    val now = currentMinute()
    Column(modifier) {
        Text(
            (if (item.type == WatchNextItem.TYPE_RECOMMENDED) s.shelfRecommended(app.label) else s.shelfLabel(app.label)).uppercase(s.locale),
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = tracking(2f)),
            color = GoatColors.TextDim,
        )
        Spacer(Modifier.height(6.dp))
        Text(item.title, style = ShelfTitleStyle.copy(letterSpacing = tracking(-1.2f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        val details = detailsLine(item, s, now, DetailsStyle.Hero)
        if (details.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                details,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal),
                color = GoatColors.TextDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        item.progress?.let { p ->
            Spacer(Modifier.height(12.dp))
            ProgressBar(p, Modifier.width(320.dp).height(5.dp), trackAlpha = 0.3f, rounded = GoatShapes.Small)
        }
        OnAirLine(item, Modifier.padding(top = 12.dp))
    }
}

/**
 * Ao lado do destaque: os conteúdos seguintes (até três), por ordem. Só mostra; ‹ › no destaque é que passa por eles.
 * [more] conta os que não cabem. [appNames]: numa lista de várias apps, o nome de cada uma, por pacote, antes dos
 * detalhes ("YouTube · faltam 14 min"); vazio quando são todos da app do destaque.
 */
@Composable
fun UpNextPanel(
    items: List<WatchNextItem>,
    more: Int,
    modifier: Modifier = Modifier,
    title: String = LocalStrings.current.upNextTitle,
    details: DetailsStyle = DetailsStyle.Card,
    appNames: Map<String, String> = emptyMap(),
) {
    val s = LocalStrings.current
    val now = currentMinute()
    if (items.isEmpty()) return
    Column(
        modifier
            .width(UpNextWidth)
            .glass()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            (if (more > 0) "$title · +$more" else title).uppercase(s.locale),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = tracking(1.6f)),
            color = GoatColors.TextFaint,
        )
        // A lista muda com ‹ ›: troca com um fade, em vez de saltar.
        AnimatedContent(
            targetState = items,
            contentKey = { list -> list.map { it.id } },
            transitionSpec = { fadeIn(tween(260, delayMillis = 60)) togetherWith fadeOut(tween(140)) },
            label = "upNext",
        ) { shown ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        shown.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Thumb(item, Modifier.size(width = 96.dp, height = 54.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val line = (listOfNotNull(appNames[item.packageName]) + detailsParts(item, s, now, details)).joinToString(" · ")
                    if (line.isNotEmpty()) {
                        Text(line, style = MaterialTheme.typography.bodySmall, color = GoatColors.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        }
        }
    }
}

/**
 * Ao lado do destaque, quando é um canal em direto: o que vai dar a seguir nesse canal (até três programas, com a
 * hora de início), em vez das outras entradas da app, que seriam outros canais. Sem guia não mostra nada.
 */
@Composable
fun ChannelUpNextPanel(item: WatchNextItem, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val shown = item.upcoming(currentMinute()).take(UP_NEXT_PROGRAMMES)
    if (shown.isEmpty()) return
    Column(
        modifier
            .width(UpNextWidth)
            .glass()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            s.upNextTitle.uppercase(s.locale),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = tracking(1.6f)),
            color = GoatColors.TextFaint,
        )
        AnimatedContent(
            targetState = shown,
            transitionSpec = { fadeIn(tween(260, delayMillis = 60)) togetherWith fadeOut(tween(140)) },
            label = "channelUpNext",
        ) { list ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                list.forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (p.startMs > 0) clockText(p.startMs) else "",
                            Modifier.width(64.dp),
                            style = MaterialTheme.typography.labelLarge.tabular,
                            color = GoatColors.TextDim,
                            maxLines = 1,
                        )
                        Text(p.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private val UpNextWidth = 340.dp
private const val UP_NEXT_PROGRAMMES = 3

/** A imagem pequena de um conteúdo: a cena a encher, ou o logo de um canal inteiro sobre fundo escuro. */
@Composable
private fun Thumb(item: WatchNextItem, modifier: Modifier) {
    Box(modifier.clip(GoatShapes.Small).background(GoatColors.CardSurface), contentAlignment = Alignment.Center) {
        if (item.imageUri != null) {
            AsyncImage(
                model = item.imageUri,
                contentDescription = null,
                contentScale = if (item.isChannel) ContentScale.Fit else ContentScale.Crop,
                modifier = Modifier.fillMaxSize().then(if (item.isChannel) Modifier.padding(8.dp) else Modifier),
            )
        }
    }
}

/**
 * O carrossel: o conteúdo [index] da app ao centro, em grande, e os vizinhos mais pequenos dos lados (o seguinte à
 * direita; em árabe, à esquerda). Recebe o foco (↑ a partir dos favoritos): ‹ › anda, OK continua, manter OK abre o
 * menu do conteúdo (ao centro do ecrã).
 */
@Composable
internal fun CarouselShelf(
    app: LauncherApp,
    items: List<WatchNextItem>,
    index: Int,
    actions: SectionActions,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val press = remember { OkPress() }
    val armedScale by animateFloatAsState(if (press.armed) ArmedScale else 1f, tween(120), label = "armed")
    val current = items.getOrNull(index) ?: return
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .returnsFocus(actions)
            .onFocusChanged { if (!it.isFocused) press.reset() }
            .onPreviewKeyEvent { e ->
                when (e.key) {
                    Key.DirectionLeft, Key.DirectionRight -> {
                        if (e.type == KeyEventType.KeyDown) {
                            if ((e.key == Key.DirectionRight) != rtl) actions.next() else actions.prev()
                        }
                        true
                    }
                    else -> press.handle(e, onClick = { actions.open(current) }, onHold = { actions.hold(current, MenuAnchor(null)) })
                }
            }
            .focusable(interactionSource = interaction)
            .graphicsLayer {
                scaleX = armedScale
                scaleY = armedScale
            },
        contentAlignment = Alignment.Center,
    ) {
        val height = maxHeight.coerceAtMost(CarouselMax)
        val width = height * 16 / 9
        // Do centro de um cartão ao do vizinho (que fica a [CarouselSideScale] do tamanho).
        val stepPx = with(LocalDensity.current) { (width / 2 + CarouselGap + width * CarouselSideScale / 2).toPx() }
        // Os cartões deslizam para o sítio novo: cada um anima a sua posição em relação ao do meio.
        items.forEachIndexed { i, item ->
            if (abs(i - index) > 2) return@forEachIndexed
            key(item.id) {
                val pos by animateFloatAsState((i - index).toFloat(), tween(380, easing = FastOutSlowInEasing), label = "carousel")
                val side = min(abs(pos), 1f)
                Box(
                    Modifier
                        .zIndex(2f - abs(pos))
                        .graphicsLayer {
                            translationX = (if (rtl) -pos else pos) * stepPx
                            val scale = 1f - (1f - CarouselSideScale) * side
                            scaleX = scale
                            scaleY = scale
                        }
                        .size(width = width, height = height)
                        .clip(CarouselShape),
                ) {
                    CarouselCard(item, height, Modifier)
                    // Os vizinhos escurecidos (não transparentes: o fundo não aparece através deles).
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f * side)))
                    if (side < 1f) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = 1f - side }
                                .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))),
                        )
                        CarouselText(app, item, width, Modifier.align(Alignment.BottomStart).graphicsLayer { alpha = 1f - side })
                    }
                }
            }
        }
        // O contorno do foco fica parado no meio; os cartões passam por baixo dele.
        if (focused) Box(Modifier.zIndex(3f).size(width = width, height = height).border(4.dp, GoatColors.FocusRing, CarouselShape))
    }
}

/** O texto do cartão do meio: a app, o título, "T2 E1 · faltam 6 min" e o progresso. */
@Composable
private fun CarouselText(app: LauncherApp, item: WatchNextItem, width: Dp, modifier: Modifier) {
    val s = LocalStrings.current
    val now = currentMinute()
    Column(modifier.padding(horizontal = 24.dp, vertical = 18.dp)) {
        Text(
            s.shelfLabel(app.label).uppercase(s.locale),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = tracking(1.6f)),
            color = GoatColors.TextDim,
        )
        Text(
            item.title,
            style = ShelfTitleStyle.copy(fontSize = ShelfTitleStyle.fontSize * 0.7f, lineHeight = ShelfTitleStyle.lineHeight * 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val details = detailsLine(item, s, now, DetailsStyle.Hero)
        if (details.isNotEmpty()) {
            Text(details, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Normal), color = GoatColors.TextDim, maxLines = 1)
        }
        item.progress?.let { p ->
            Spacer(Modifier.height(8.dp))
            ProgressBar(p, Modifier.width(width / 2).height(4.dp), trackAlpha = 0.3f, rounded = GoatShapes.Small)
        }
        OnAirLine(item, Modifier.padding(top = 8.dp))
    }
}

private val CarouselShape = RoundedCornerShape(18.dp)

/** Um cartão do carrossel: a imagem 16:9 com [height] de altura (os logos dos canais inteiros, ao centro). */
@Composable
private fun CarouselCard(item: WatchNextItem, height: Dp, modifier: Modifier) {
    Box(modifier.size(width = height * 16 / 9, height = height).clip(CarouselShape).background(GoatColors.CardSurface), contentAlignment = Alignment.Center) {
        if (item.imageUri != null) {
            AsyncImage(
                model = item.imageUri,
                contentDescription = null,
                contentScale = if (item.isChannel) ContentScale.Fit else ContentScale.Crop,
                // O logo de um canal fica em cima, longe do texto do cartão do meio.
                modifier = Modifier.fillMaxSize().then(
                    if (item.isChannel) Modifier.padding(start = height / 2, end = height / 2, top = height / 8, bottom = height * 0.45f) else Modifier,
                ),
            )
        }
    }
}
