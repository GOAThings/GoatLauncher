package cc.slokker.goatlauncher.ui.home

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.data.Film
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.Strings
import cc.slokker.goatlauncher.ui.common.GoatIcons
import cc.slokker.goatlauncher.ui.common.OkPress
import cc.slokker.goatlauncher.ui.common.focusSoon
import cc.slokker.goatlauncher.ui.common.popupSpring
import cc.slokker.goatlauncher.ui.theme.GoatColors
import cc.slokker.goatlauncher.ui.theme.ShelfTitleStyle
import cc.slokker.goatlauncher.ui.theme.tabular
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.sqrt

/*
 * O tema Apple TV (HomeStyle.FullAppleTv): o ecrã inicial inteiro como o de uma Apple TV. Em cima só há as horas e a roda das
 * Definições, e a descer as outras apps ficam sobre o fundo desfocado. As medidas são as do tvOS 27, tiradas das imagens que
 * a Apple publica (1920 px são 960 dp).
 *
 * E os filmes da semana (TMDB), em qualquer disposição que os tenha no fundo: não há "Continuar a ver", o que está no ecrã é o
 * filme, com o logótipo e, com ↑ (→ nas apps ao lado), a página dele, onde ‹ › passa pelos outros. Ver [FilmPlace].
 */

/** As medidas do tema Apple TV. */
internal object FullTv {
    /** A doca vai quase de um lado ao outro do ecrã; os favoritos são os mesmos cinco das outras disposições, maiores. */
    val RowWidth = 870.dp
    val TileWidth = (RowWidth - HomeMetrics.TileGap * (FavoriteCount - 1)) / FavoriteCount
    const val FOCUS_SCALE = 1.2f

    /** Onde acaba a doca, a contar do cimo do ecrã. */
    val DockBottom = 505.5.dp

    /** As outras apps: quanto ficam por baixo da doca antes de se descer (espreitam no fundo do ecrã), e depois. */
    val Peek = 20.5.dp
    val BelowDock = 39.dp

    /** Entre filas cabe o nome da app com foco. */
    val RowGap = 36.dp

    /** Depois de descer, a que distância do cimo do ecrã fica o que está em cima: a doca, ou uma fila. */
    val Top = 29.dp

    /** O espaço vazio no fim: com uma só fila de apps, a doca ainda chega lá acima. */
    val AfterLastRow = 300.dp

    /** As horas e a roda: a cápsula em cima, ao lado. */
    val PillEnd = 27.dp
    val PillTop = 25.dp
    val PillHeight = 29.dp
    val PillGear = 22.dp

    /** O filme: a margem do lado, onde está o logótipo com a doca à vista, e onde acaba o botão na página dele. */
    val FilmStart = 45.dp
    val FilmTop = 39.dp
    val FilmBottom = 42.dp
    val FilmText = 450.dp

    /** Nas outras disposições: onde acaba o logótipo com os favoritos à vista, a contar do fundo do ecrã (por cima deles). */
    val FilmBase = 188.dp
}

/**
 * Onde está o filme em cada disposição: [start], a margem do texto na página dele; [closedStart] e [closedTop], o logótipo com
 * os favoritos à vista. Sem [closedTop] fica por cima deles, quase onde está na página: ao abri-la, só eles saem.
 */
@Immutable
internal class FilmPlace private constructor(val start: Dp, val closedStart: Dp = start, val closedTop: Dp? = null) {
    companion object {
        fun of(style: HomeStyle): FilmPlace = when (style) {
            HomeStyle.FullAppleTv -> FilmPlace(FullTv.FilmStart, closedTop = FullTv.FilmTop)
            HomeStyle.SideColumn -> FilmPlace(SafeH, closedStart = SafeH + HomeMetrics.ColumnTileWidth + ColumnGap)
            else -> FilmPlace(SafeH)
        }
    }
}

/**
 * O filme no ecrã: qual é e se a página dele está aberta. [films] são os da semana e [onScreen] a imagem que está no fundo,
 * que é a de um deles.
 */
@Stable
internal class FilmStage {
    var films by mutableStateOf<List<Film>>(emptyList())
    var onScreen by mutableStateOf<Any?>(null)

    /** O filme a que se chegou com ‹ ›, até a imagem dele ser a do fundo. */
    var picked by mutableStateOf<Film?>(null)
        private set

    /** Vê-se a imagem pequena de [picked]: a grande ainda não está no fundo. */
    var quick by mutableStateOf(false)

    /** A imagem à vista: a pequena do filme escolhido, até a grande estar no fundo. É a que o vidro das horas mostra. */
    val picture: Any? get() = picked?.small ?: onScreen

    /** O filme à vista; null enquanto não se sabe qual é (ou com outro fundo). */
    val current: Film? by derivedStateOf { picked ?: films.firstOrNull { it.backdrop == onScreen } }

    var isOpen by mutableStateOf(false)
        private set

    private val grow = Animatable(0f)

    /** Quanto a página está aberta, de 0 a 1 (lê-se só ao desenhar). */
    val opened: Float get() = grow.value

    /** O botão da página com o foco (se o filme de agora o tiver; senão é o primeiro dos que há). */
    var button by mutableStateOf(FilmButton.PLAY)

    val focus = FocusRequester()

    /** O foco volta à página quando isto muda. */
    var focusRequest by mutableIntStateOf(0)
        private set

    fun open() {
        if (current == null) return
        isOpen = true
        button = FilmButton.PLAY
        refocus()
    }

    fun close() {
        isOpen = false
    }

    fun refocus() {
        focusRequest++
    }

    /** ‹ ›: o filme anterior ou o seguinte (a seguir ao último, o primeiro). */
    fun step(by: Int) {
        if (films.size < 2) return
        val at = films.indexOf(current)
        picked = films[if (at < 0) 0 else (at + by).mod(films.size)]
    }

    /** A imagem de [picked] já está no fundo. */
    fun arrived() {
        picked = null
        quick = false
    }

    suspend fun animate() {
        if (isOpen) grow.animateTo(1f, popupSpring(0.55f, 0.9f)) else grow.animateTo(0f, popupSpring(0.5f, 0.95f))
    }

    /** Quanto se vê do que é o [i]º a aparecer na página. */
    fun shown(i: Int): Float {
        val t = ((opened - 0.35f - i * 0.1f) / 0.4f).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}

/**
 * Mantém [stage] certo: a página abre e fecha com uma mola, o foco vai para ela e, ao parar num filme com ‹ ›, a imagem dele
 * passa a ser o fundo ([show]), por baixo da pequena, que sai quando a grande já lá está. Sem [small] (o fundo desfocado, que
 * a pequena mostrava nítido por um instante) espera-se pela grande.
 */
@Composable
internal fun FilmStageEffects(stage: FilmStage, small: Boolean, show: (Film) -> Unit) {
    LaunchedEffect(stage.isOpen) { stage.animate() }
    LaunchedEffect(stage.picked, stage.onScreen) {
        val film = stage.picked ?: return@LaunchedEffect
        if (film.backdrop != stage.onScreen) {
            stage.quick = small
            delay(FILM_SETTLE_MS)
            show(film)
        } else {
            if (stage.quick) delay(WALLPAPER_FADE_MS)
            stage.arrived()
        }
    }
    // Os do lado, já em pequeno: com ‹ › aparecem logo.
    val context = LocalContext.current
    val current = stage.current
    LaunchedEffect(stage.isOpen, current) {
        if (!stage.isOpen || current == null) return@LaunchedEffect
        delay(FILM_SETTLE_MS)
        val at = stage.films.indexOf(current)
        if (at < 0) return@LaunchedEffect
        listOf(1, -1).map { stage.films[(at + it).mod(stage.films.size)] }.forEach {
            context.imageLoader.enqueue(ImageRequest.Builder(context).data(it.small).build())
        }
    }
}

/** A imagem do filme em 1280 px: chega e lê-se num instante, e só está no ecrã enquanto a original não vem. */
private val Film.small: String get() = backdrop.replace("/t/p/original/", "/t/p/w1280/")

/**
 * O que está entre o papel de parede e o ecrã inicial do tema Apple TV: a imagem do filme escolhido com ‹ ›, os véus para o
 * texto se ler (os do filme só com um no ecrã) e, a descer, o fundo desfocado ([lowered], lido só ao desenhar). [appsDim]: o
 * véu das Definições; [shade]: ver [FilmPicture].
 */
@Composable
internal fun FullTvBackdrop(stage: FilmStage?, copies: GlassCopies, shade: Float, lowered: () -> Float, appsDim: () -> Float) {
    if (stage != null) FilmPicture(stage, shade)
    HomeScrims(side = { 0f }, columnDim = { 0f }, appsDim = appsDim)
    if (stage != null) FilmScrims(stage)
    FarBackdrop(copies, lowered)
}

/** A imagem pequena do filme de agora (ver [FilmStage.quick]), tão escura como o fundo ([shade], ver wallpaperShade). */
@Composable
internal fun FilmPicture(stage: FilmStage, shade: Float) {
    val context = LocalContext.current
    val url = stage.picked?.small
    val painter = rememberAsyncImagePainter(remember(url) { ImageRequest.Builder(context).data(url).build() })
    val state by painter.state.collectAsState()
    val loaded = (state as? AsyncImagePainter.State.Success)?.painter
    HeroBackdropImage(HeroBackdrop(fullBleed = loaded != null, loaded), visible = stage.quick && loaded != null, shade = shade)
}

/** O canto de cima mais escuro, para o logótipo ([corner]: se ele lá está), e com a página aberta o de baixo, para o texto. */
@Composable
internal fun FilmScrims(stage: FilmStage, corner: Boolean = true) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val seen by animateFloatAsState(if (stage.current != null) 1f else 0f, tween(400), label = "filmScrims")
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            fun x(at: Float) = size.width * if (rtl) 1f - at else at
            fun corner(vararg stops: Pair<Float, Float>, y0: Float, y1: Float) = Brush.linearGradient(
                *stops.map { (at, black) -> at to Color.Black.copy(alpha = black) }.toTypedArray(),
                start = Offset(x(0f), size.height * y0),
                end = Offset(x(0.78f), size.height * y1),
            )
            val top = corner(0f to 0.5f, 0.45f to 0f, y0 = 0f, y1 = 0.65f)
            val bottom = corner(0f to 0.78f, 0.5f to 0.26f, 0.8f to 0f, y0 = 1f, y1 = 0.28f)
            // Cada um só se desenha até onde escurece alguma coisa.
            fun area(width: Float) = Offset(if (rtl) size.width * (1f - width) else 0f, 0f) to Size(size.width * width, size.height)
            val (topAt, topSize) = area(0.44f)
            val (bottomAt, bottomSize) = area(0.8f)
            onDrawBehind {
                val p = stage.opened.coerceIn(0f, 1f)
                if (corner && p < 1f) drawRect(top, topAt, topSize, alpha = (1f - p) * seen)
                if (p > 0f) drawRect(bottom, bottomAt, bottomSize, alpha = p * seen)
            }
        },
    )
}

/** Os botões da página de um filme, pela ordem em que estão. */
internal enum class FilmButton { PLAY, TRAILER }

/** O que a página de um filme faz. [play] e [choose] recebem o sítio do botão, para a lista das apps sair dele. */
@Immutable
internal class FilmActions(
    val play: (Film, Rect?) -> Unit,
    /** Manter OK em "Ver": escolher outra app. */
    val choose: (Film, Rect?) -> Unit,
    val trailer: (Film) -> Unit,
    /** ↑ vai às horas, ↓ fecha a página. */
    val up: () -> Unit,
    val down: () -> Unit,
)

/**
 * O filme no ecrã: o logótipo (onde diz [place]), que com a página aberta fica junto do texto, os botões e em que filme se está.
 * A página recebe o foco inteira: ‹ › anda pelos botões e, nas pontas, muda de filme (como na Apple TV). "Ver" abre-o na app
 * escolhida ([playIn]: o nome dela; null: pergunta-se), se houver alguma nesta TV ([canPlay]). [scrolled]: quanto a página
 * inicial já desceu, em px (o filme sobe com ela). [choosing]: a lista das apps está aberta, por cima do texto.
 */
@Composable
internal fun BoxScope.FilmLayer(
    stage: FilmStage,
    place: FilmPlace,
    scrolled: () -> Int,
    canPlay: Boolean,
    playIn: String?,
    choosing: () -> Boolean,
    actions: FilmActions,
) {
    val s = LocalStrings.current
    val film = stage.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val press = remember { OkPress() }
    val buttons = listOfNotNull(FilmButton.PLAY.takeIf { canPlay }, FilmButton.TRAILER.takeIf { film?.trailer != null })
    val at = buttons.indexOf(stage.button).coerceAtLeast(0)
    // Onde está "Ver" na janela: a lista das apps sai dele (só se lê ao abrir).
    val playPlace = remember { arrayOfNulls<LayoutCoordinates>(1) }
    LaunchedEffect(stage.focusRequest) { if (stage.isOpen) stage.focus.focusSoon() }
    // Com a lista das apps aberta o texto e os botões saem: ela tapava-os quase todos, e ficavam bocados à volta.
    val away by animateFloatAsState(if (choosing()) 1f else 0f, tween(180), label = "filmAway")
    Box(
        Modifier
            .matchParentSize()
            .focusRequester(stage.focus)
            .focusProperties { canFocus = stage.isOpen }
            .onPreviewKeyEvent { e ->
                val down = e.type == KeyEventType.KeyDown
                when (e.key) {
                    Key.DirectionLeft, Key.DirectionRight -> if (down) {
                        val by = if ((e.key == Key.DirectionRight) != rtl) 1 else -1
                        // Nas pontas passa ao filme ao lado, com o foco no mesmo botão: daí para a frente é um filme por toque.
                        buttons.getOrNull(at + by)?.let { stage.button = it } ?: stage.step(by)
                    }
                    Key.DirectionUp -> if (down) actions.up()
                    Key.DirectionDown -> if (down) actions.down()
                    else -> return@onPreviewKeyEvent press.handle(
                        e,
                        onClick = {
                            if (film != null) when (buttons.getOrNull(at)) {
                                FilmButton.PLAY -> actions.play(film, playPlace[0].windowBounds())
                                FilmButton.TRAILER -> actions.trailer(film)
                                null -> Unit
                            }
                        },
                        onHold = { if (film != null && buttons.getOrNull(at) == FilmButton.PLAY) actions.choose(film, playPlace[0].windowBounds()) },
                    )
                }
                true
            }
            .focusable(interactionSource = interaction),
    ) {
        BuildThenFade(
            modulateAlpha = true,
            target = film,
            keyOf = { it?.id },
            outMs = 160,
            inMs = 280,
            inDelayMs = 60,
            // Sem camada à parte: as letras não se sobrepõem.
            modifier = Modifier.fillMaxSize().graphicsLayer {
                alpha = 1f - away
                compositingStrategy = CompositingStrategy.ModulateAlpha
            },
        ) { shown -> if (shown != null) FilmText(shown, stage, place, scrolled) else Spacer(Modifier.fillMaxSize()) }

        // Os botões e os pontos ficam no sítio: só o filme muda.
        FilmButtons(
            buttons, at, focused, press.armed,
            text = { if (it == FilmButton.TRAILER) s.trailer else playIn?.let(s::playIn) ?: s.play },
            onPlay = { playPlace[0] = it },
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = place.start - 2.dp, bottom = FullTv.FilmBottom)
                .graphicsLayer {
                    alpha = stage.shown(2) * (1f - away)
                    translationY = (1f - stage.shown(2)) * 14.dp.toPx()
                },
        )
        FilmDots(
            count = stage.films.size, at = stage.films.indexOf(film),
            Modifier.align(Alignment.BottomCenter).padding(bottom = 19.dp).graphicsLayer { alpha = stage.shown(2) },
        )
    }
}

/** O logótipo do filme e o que se lê sobre ele. Desenha-se sempre no sítio da página; fechada, só se vê o logótipo, no dele. */
@Composable
private fun FilmText(film: Film, stage: FilmStage, place: FilmPlace, scrolled: () -> Int) {
    val s = LocalStrings.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Layout(
        contents = listOf(
            { FilmLogo(film) },
            {
                Column(Modifier.width(FullTv.FilmText)) {
                    Text(
                        filmFacts(film, s),
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp).tabular,
                        color = Color.White.copy(alpha = 0.9f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (film.overview.isNotEmpty()) {
                        Text(
                            film.overview,
                            Modifier.padding(top = 7.dp),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 19.5.sp),
                            color = Color.White.copy(alpha = 0.86f),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            },
        ),
        Modifier.fillMaxSize(),
    ) { (logos, texts), constraints ->
        val loose = Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)
        val logo = logos.first().measure(loose)
        val text = texts.first().measure(loose)
        val start = place.start.roundToPx()
        val aside = (place.closedStart - place.start).toPx() * if (rtl) -1 else 1
        // Sem trailer não há botão, mas o texto fica à mesma altura.
        val textY = constraints.maxHeight - (FullTv.FilmBottom + ButtonHeight + 17.dp).roundToPx() - text.height
        val logoY = textY - 15.dp.roundToPx() - logo.height
        // Um filme sem texto tem o logótipo mais abaixo na página: fechada, fica na mesma por cima dos favoritos.
        val home = place.closedTop?.roundToPx() ?: minOf(logoY, constraints.maxHeight - FullTv.FilmBase.roundToPx() - logo.height)
        layout(constraints.maxWidth, constraints.maxHeight) {
            logo.placeRelativeWithLayer(start, logoY) {
                val p = stage.opened
                val down = scrolled() * (1f - p.coerceIn(0f, 1f))
                translationX = aside * (1f - p)
                translationY = (home - logoY) * (1f - p) - down
                // Por baixo da barra de cima não passa: apaga-se antes.
                if (place.closedTop == null) alpha = (1f - down / LogoGone.toPx()).coerceIn(0f, 1f)
            }
            text.placeRelativeWithLayer(start, textY) {
                val seen = stage.shown(0)
                alpha = seen
                translationY = (1f - seen) * 14.dp.toPx()
            }
        }
    }
}

/** "2012 · Ficção científica · 12 min · TMDB 6,1". */
@Composable
private fun filmFacts(film: Film, s: Strings): AnnotatedString {
    val parts = listOfNotNull(
        film.year,
        film.genres.take(2).joinToString(", ").ifEmpty { null },
        film.minutes?.let(s::duration),
        film.rating?.let { "TMDB " + String.format(s.locale, "%.1f", it) },
    )
    return buildAnnotatedString {
        parts.forEachIndexed { i, part ->
            if (i > 0) withStyle(SpanStyle(color = Color.White.copy(alpha = 0.5f))) { append("  ·  ") }
            append(part)
        }
    }
}

/**
 * O logótipo de [film] (o do TMDB, um PNG transparente); sem ele, o título. A área é sempre parecida: um logótipo comprido
 * fica mais baixo do que um quadrado. Um preto não se via sobre a imagem: pinta-se de branco.
 */
@Composable
internal fun FilmLogo(film: Film, modifier: Modifier = Modifier) {
    val logo by rememberFilmLogo(film)
    when (val l = logo) {
        FilmTitle.Loading -> Spacer(modifier.size(1.dp, LogoMaxHeight))
        FilmTitle.Text -> Text(
            film.title,
            modifier.width(FullTv.FilmText),
            style = ShelfTitleStyle.copy(fontSize = 38.sp, lineHeight = 41.sp),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        is FilmTitle.Logo -> {
            val ratio = l.image.width.toFloat() / l.image.height
            val height = minOf(sqrt(LOGO_AREA / ratio), LogoMaxHeight.value, LOGO_MAX_WIDTH / ratio)
            Image(
                l.image, contentDescription = film.title, contentScale = ContentScale.Fit,
                colorFilter = if (l.dark) ColorFilter.tint(Color.White) else null,
                modifier = modifier.size((height * ratio).dp, height.dp),
            )
        }
    }
}

/** O logótipo de [film] onde está com os favoritos à vista (a pré-visualização da Aparência). */
@Composable
internal fun BoxScope.ClosedFilmLogo(film: Film, place: FilmPlace) {
    val top = place.closedTop
    FilmLogo(
        film,
        if (top != null) {
            Modifier.align(Alignment.TopStart).padding(start = place.closedStart, top = top)
        } else {
            Modifier.align(Alignment.BottomStart).padding(start = place.closedStart, bottom = FullTv.FilmBase)
        },
    )
}

/** O que um filme no ecrã junta ao Início: a ajuda por cima dos favoritos, o filme e quanto a página dele está aberta. */
@Immutable
internal class FilmSlots(val hint: @Composable () -> Unit, val layer: @Composable BoxScope.() -> Unit, val opened: () -> Float)

/**
 * O Início do tema Apple TV, de uma ponta à outra do ecrã: a doca, as outras apps a espreitar por baixo dela (a descer, dão
 * espaço uma à outra) e, por cima dela, o filme ou os cartões do "Continuar a ver" ([section]). Com a página do filme
 * aberta, a doca sai por baixo.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FullTvBody(
    section: @Composable (Modifier) -> Unit,
    dock: @Composable () -> Unit,
    moveHint: @Composable (Modifier) -> Unit,
    page: HomePage?,
    film: FilmSlots?,
    below: @Composable () -> Unit,
) {
    Box(Modifier.fillMaxSize().extend(up = SafeV + TopBarHeight, down = SafeV).bleed(SafeH)) {
        val density = LocalDensity.current
        if (page != null) SideEffect { page.fit(FullTv.DockBottom, density) }
        val content: @Composable (Modifier) -> Unit = { modifier ->
            Column(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationY = (film?.opened?.invoke() ?: 0f) * DockAway.toPx() }
                    .then(modifier),
            ) {
                Column(Modifier.fillMaxWidth().height(FullTv.DockBottom), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (film == null) {
                        section(Modifier.padding(start = SafeH, top = CardsTop, end = SafeH).weight(1f).fillMaxWidth())
                        moveHint(Modifier.padding(bottom = 8.dp))
                    } else {
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.padding(bottom = 18.dp)) { film.hint() }
                    }
                    Box(if (page != null) Modifier.onSizeChanged { page.dockHeight(it.height) } else Modifier) { dock() }
                }
                Box(
                    Modifier.fillMaxWidth().padding(top = FullTv.BelowDock).graphicsLayer {
                        translationY = (FullTv.Peek - FullTv.BelowDock).toPx() * (1f - (page?.lowered() ?: 0f))
                    },
                ) { below() }
            }
        }
        if (page == null) {
            content(Modifier.wrapContentHeight(Alignment.Top, unbounded = true))
        } else {
            CompositionLocalProvider(LocalBringIntoViewSpec provides page) { content(Modifier.verticalScroll(page.scroll)) }
        }
        film?.layer?.invoke(this)
    }
}

/** O título de um filme: ainda por carregar, o logótipo, ou (sem um que se desenhe) o nome escrito. */
private sealed interface FilmTitle {
    data object Loading : FilmTitle
    data object Text : FilmTitle
    class Logo(val image: ImageBitmap, val dark: Boolean) : FilmTitle
}

@Composable
private fun rememberFilmLogo(film: Film): State<FilmTitle> {
    val context = LocalContext.current
    return produceState(if (film.logo == null) FilmTitle.Text else FilmTitle.Loading, film.logo) {
        val url = film.logo ?: return@produceState
        val result = context.imageLoader.execute(ImageRequest.Builder(context).data(url).allowHardware(false).build())
        val bitmap = (result as? SuccessResult)?.image?.toBitmap()
        value = if (bitmap == null || bitmap.height == 0) FilmTitle.Text else FilmTitle.Logo(bitmap.asImageBitmap(), withContext(Dispatchers.Default) { isDark(bitmap) })
    }
}

/** Um logótipo quase todo preto (vê-se uma amostra dos píxeis que se veem). */
private fun isDark(logo: Bitmap): Boolean {
    var seen = 0
    var dark = 0
    for (y in 0 until logo.height step maxOf(1, logo.height / 40)) {
        for (x in 0 until logo.width step maxOf(1, logo.width / 100)) {
            val p = logo.getPixel(x, y)
            if (p ushr 24 < 128) continue
            seen++
            if (maxOf(p shr 16 and 0xFF, p shr 8 and 0xFF, p and 0xFF) < 70) dark++
        }
    }
    return seen > 0 && dark > seen * 0.8f
}

/**
 * Os [buttons] da página do filme numa fila. Com o foco nela, uma cápsula branca está no [at]º e desliza para o que o
 * receber, como nos menus. [onPlay] diz onde está "Ver".
 */
@Composable
private fun FilmButtons(
    buttons: List<FilmButton>,
    at: Int,
    focused: Boolean,
    pressed: Boolean,
    text: (FilmButton) -> String,
    onPlay: (LayoutCoordinates) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Onde está cada um na fila (x e largura, em px), e a cápsula a caminho do que tem o foco.
    val places = remember { mutableStateMapOf<FilmButton, Pair<Float, Float>>() }
    val pillX = remember { Animatable(0f) }
    val pillW = remember { Animatable(0f) }
    val target = buttons.getOrNull(at)?.let { places[it] }
    LaunchedEffect(target) {
        val (x, w) = target ?: return@LaunchedEffect
        if (pillW.value == 0f) {
            pillX.snapTo(x)
            pillW.snapTo(w)
        } else {
            launch { pillX.animateTo(x, popupSpring(0.28f, 0.86f)) }
            launch { pillW.animateTo(w, popupSpring(0.28f, 0.86f)) }
        }
    }
    val pill by animateFloatAsState(if (focused && buttons.isNotEmpty()) 1f else 0f, tween(160), label = "filmPill")
    val press by animateFloatAsState(if (pressed) 1f else 0f, tween(110), label = "filmPress")
    Row(
        modifier.height(ButtonHeight).drawBehind {
            val round = CornerRadius(size.height / 2)
            buttons.forEach { b -> places[b]?.let { (x, w) -> drawRoundRect(Color.White, Offset(x, 0f), Size(w, size.height), round, alpha = 0.2f) } }
            val less = press * 2.dp.toPx()
            if (pill > 0f) {
                drawRoundRect(
                    Color.White, Offset(pillX.value + less, less), Size((pillW.value - 2 * less).coerceAtLeast(0f), size.height - 2 * less), round, alpha = pill,
                )
            }
        },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        buttons.forEachIndexed { i, button ->
            key(button) {
                val ink by animateColorAsState(if (focused && i == at) Color.Black else Color.White, tween(130), label = "filmInk")
                Row(
                    Modifier
                        .onPlaced {
                            val place = it.positionInParent().x to it.size.width.toFloat()
                            if (places[button] != place) places[button] = place
                            if (button == FilmButton.PLAY) onPlay(it)
                        }
                        .height(ButtonHeight)
                        .padding(start = if (button == FilmButton.PLAY) 16.dp else 20.dp, end = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    if (button == FilmButton.PLAY) Icon(GoatIcons.Play, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
                    Text(text(button), color = ink, style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp), maxLines = 1)
                }
            }
        }
    }
}

/** Em que filme se está: um ponto por cada um, e o de agora comprido. */
@Composable
private fun FilmDots(count: Int, at: Int, modifier: Modifier = Modifier) {
    if (count < 2) return
    val pos by animateFloatAsState(at.coerceAtLeast(0).toFloat(), popupSpring(0.35f, 0.9f), label = "dots")
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Spacer(
        modifier.size(Dot * count + DotGap * (count - 1) + DotLong - Dot, Dot).drawBehind {
            var x = 0f
            for (i in 0 until count) {
                val near = (1f - abs(i - pos)).coerceIn(0f, 1f)
                val w = lerp(Dot.toPx(), DotLong.toPx(), near)
                drawRoundRect(
                    Color.White, Offset(if (rtl) size.width - x - w else x, 0f), Size(w, size.height), CornerRadius(size.height / 2),
                    alpha = lerp(0.4f, 1f, near),
                )
                x += w + DotGap.toPx()
            }
        },
    )
}

/**
 * "Carrega em ↑ para ver o filme", por cima dos favoritos: o texto só no princípio, a seta fica. [side]: nas apps ao lado a
 * página abre com → (← em árabe), e a seta e o texto ficam ao lado delas. [alpha] lê-se só ao desenhar.
 */
@Composable
internal fun FilmHint(alpha: () -> Float, modifier: Modifier = Modifier, side: Boolean = false) {
    var text by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(HINT_TEXT_MS)
        text = false
    }
    val seen = animateFloatAsState(if (text) 1f else 0f, tween(600), label = "filmHint")
    if (side) {
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        Row(
            modifier.graphicsLayer { this.alpha = alpha() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Spacer(
                Modifier.size(7.dp, 13.dp).drawBehind {
                    val w = 2.dp.toPx()
                    fun x(at: Float) = if (rtl) size.width - at else at
                    val tip = Offset(x(size.width - w), size.height / 2)
                    drawLine(Color.White, Offset(x(w), w), tip, w, StrokeCap.Round, alpha = 0.75f)
                    drawLine(Color.White, tip, Offset(x(w), size.height - w), w, StrokeCap.Round, alpha = 0.75f)
                },
            )
            FilmHintText(LocalStrings.current.filmHintSide, Modifier.graphicsLayer { this.alpha = seen.value })
        }
        return
    }
    Column(modifier.graphicsLayer { this.alpha = alpha() }, horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(
            Modifier.size(22.dp, 7.dp).graphicsLayer { translationY = (1f - seen.value) * 12.dp.toPx() }.drawBehind {
                val w = 2.5.dp.toPx()
                val left = Offset(w, size.height - w)
                val top = Offset(size.width / 2, w)
                val right = Offset(size.width - w, size.height - w)
                drawLine(Color.White, left, top, w, StrokeCap.Round, alpha = 0.75f)
                drawLine(Color.White, top, right, w, StrokeCap.Round, alpha = 0.75f)
            },
        )
        FilmHintText(LocalStrings.current.filmHint, Modifier.padding(top = 4.dp).graphicsLayer { this.alpha = seen.value })
    }
}

@Composable
private fun FilmHintText(text: String, modifier: Modifier) {
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold),
        color = Color.White.copy(alpha = 0.7f),
        maxLines = 1,
    )
}

/**
 * As horas e a roda das Definições numa cápsula de vidro ([glass]), como no tvOS. O foco é da cápsula inteira: a roda fica
 * branca. Com o temporizador a decorrer ([sleepsAt]), também a que horas a TV se desliga; [newVersion] põe um ponto na roda.
 */
@Composable
internal fun ClockPill(
    clock24h: Boolean,
    sleepsAt: Long?,
    newVersion: Boolean,
    glass: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
) {
    val fill by animateColorAsState(if (focused) Color.White else Color.White.copy(alpha = 0.2f), tween(160), label = "gearFill")
    val ink by animateColorAsState(if (focused) Color.Black else Color.White, tween(160), label = "gearInk")
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, FocusSpring, label = "pillScale")
    Box(
        modifier.height(FullTv.PillHeight).graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        contentAlignment = Alignment.CenterEnd,
    ) {
        glass(Modifier.matchParentSize())
        val inset = (FullTv.PillHeight - FullTv.PillGear) / 2
        Row(
            Modifier.padding(start = 12.dp, end = inset),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            val style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.5.sp).tabular
            if (sleepsAt != null) {
                Icon(GoatIcons.Timer, contentDescription = null, tint = GoatColors.TextDim, modifier = Modifier.size(12.dp))
                Text(clockText(sleepsAt), style = style, color = GoatColors.TextDim, maxLines = 1)
                Spacer(Modifier.size(1.dp, 11.dp).background(Color.White.copy(alpha = 0.3f)))
            }
            Text(clockText(currentMinute(), LocalStrings.current, clock24h), style = style, color = Color.White, maxLines = 1)
            Box(Modifier.size(FullTv.PillGear).drawBehind { drawCircle(fill) }, contentAlignment = Alignment.Center) {
                Icon(GoatIcons.Settings, contentDescription = null, tint = ink, modifier = Modifier.size(13.dp))
                if (newVersion) {
                    Spacer(Modifier.align(Alignment.TopEnd).size(7.dp).background(GoatColors.Badge, CircleShape))
                }
            }
        }
    }
}

private val ButtonHeight = 34.dp

/** Quanto a doca desce para sair do ecrã, com as apps que espreitam por baixo dela. */
private val DockAway = 175.dp

/** Nas outras disposições: a descer para as outras apps, o logótipo já se apagou ao fim disto. */
private val LogoGone = 70.dp

/** Onde começam os cartões do "Continuar a ver" (sem um filme no ecrã), por baixo das horas. */
private val CardsTop = 72.dp

/** O logótipo: a área (em dp²) e os limites. */
private const val LOGO_AREA = 11_500f
private const val LOGO_MAX_WIDTH = 230f
private val LogoMaxHeight = 88.dp

private val Dot = 5.dp
private val DotLong = 17.dp
private val DotGap = 6.5.dp

/** Quanto se fica num filme (com ‹ ›) até a imagem grande dele começar a carregar. */
private const val FILM_SETTLE_MS = 450L

/** O papel de parede novo entra em 1,2 s (ver WallpaperView): a imagem pequena só sai depois. */
private const val WALLPAPER_FADE_MS = 1_300L

private const val HINT_TEXT_MS = 10_000L
