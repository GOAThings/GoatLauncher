package cc.slokker.goatlauncher.ui.home

import cc.slokker.goatlauncher.ui.common.ArmedScale
import cc.slokker.goatlauncher.ui.common.OkPress
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.data.LauncherApp
import cc.slokker.goatlauncher.ui.theme.GoatColors
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.staticCompositionLocalOf
import cc.slokker.goatlauncher.data.AccountSettings
import androidx.compose.ui.graphics.asAndroidBitmap
import kotlin.math.abs
import androidx.compose.ui.graphics.Brush
import androidx.tv.material3.Icon


/** Um favorito ou uma app da grelha: o banner e, por baixo, o nome (mais claro com foco). */
@Composable
fun AppTile(
    app: LauncherApp,
    width: Dp,
    custom: ImageBitmap?,
    customPending: Boolean,
    showLabel: Boolean,
    hasContinue: Boolean,
    moving: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    bannerModifier: Modifier = Modifier,
    /** O nome só aparece com foco, por baixo do banner aumentado e sem ocupar espaço, como no tvOS. */
    labelOnFocus: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    Column(modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        AppBanner(
            app = app,
            width = width,
            custom = custom,
            customPending = customPending,
            hasContinue = hasContinue,
            moving = moving,
            onFocused = onFocused,
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = bannerModifier.onFocusChanged { focused = it.isFocused },
        )
        if (showLabel && labelOnFocus) {
            val seen = animateFloatAsState(if (focused) 1f else 0f, tween(if (focused) 260 else 140), label = "name")
            Text(
                app.label,
                Modifier
                    .layout { measurable, constraints ->
                        // Pode passar um pouco dos lados do banner; em baixo não conta para a altura da fila.
                        val text = measurable.measure(Constraints(maxWidth = (constraints.maxWidth * 1.3f).toInt()))
                        layout(constraints.maxWidth, 0) { text.place((constraints.maxWidth - text.width) / 2, 13.dp.roundToPx()) }
                    }
                    .graphicsLayer { alpha = seen.value },
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                color = GoatColors.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else if (showLabel) {
            Text(
                app.label,
                Modifier.padding(top = 10.dp),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal),
                color = if (focused) GoatColors.Text else GoatColors.TextDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * O cartão 16:9 de uma app. Com foco fica maior e com o efeito de foco escolhido (por defeito o contorno branco,
 * como no tvOS; ver FocusEffect). Em modo "mover" ([moving]) o contorno passa a ser o gradiente da marca, e o cartão abana como na Apple TV.
 */
@Composable
fun AppBanner(
    app: LauncherApp,
    width: Dp,
    /** Ícone escolhido pela pessoa (icon pack ou imagem da box), em vez do banner da app. */
    custom: ImageBitmap?,
    /** O ícone escolhido ainda está a carregar: só a cor da app, sem o banner original. */
    customPending: Boolean = false,
    hasContinue: Boolean,
    moving: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // OK tratado aqui (não pelo Surface): a pressão longa só abre o menu ao largar o botão (ver OkPress), e o banner
    // encolhe um pouco enquanto ela está "armada".
    val press = remember { OkPress() }
    var focused by remember { mutableStateOf(false) }
    val armedScale by animateFloatAsState(if (press.armed) ArmedScale else 1f, tween(120), label = "armed")
    // Ícone transparente com o fundo "transparente" (Aparência): o cartão não tem cor, vê-se o fundo do ecrã.
    val container = if (isSeeThrough(custom)) Color.Transparent else app.color
    // A escala do foco é feita aqui (não pelo Surface) para o efeito de foco crescer com o cartão.
    val focusScale by animateFloatAsState(if (focused) LocalFocusScale.current else 1f, FocusSpring, label = "focusScale")
    // Em modo "mover" o cartão abana, como as apps da Apple TV: roda uns graus para cada lado, sem parar.
    // Só o cartão a mover tem o relógio: um por cartão, sempre a correr, acordava a app em cada frame.
    val wobble = if (moving) {
        val jiggle = rememberInfiniteTransition(label = "jiggle")
        jiggle.animateFloat(
            initialValue = -JiggleDegrees, targetValue = JiggleDegrees,
            animationSpec = infiniteRepeatable(tween(JIGGLE_MS, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "wobble",
        )
    } else {
        null
    }
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .size(width, width * 9 / 16)
            // Numa camada sua (crescer só redesenha o cartão), mas a escala e o abanar são de desenho, não da camada:
            // o deslize que traz o cartão com foco à vista mede-o com as transformações da camada, e a meio do
            // crescer pedia um bocado diferente em cada tecla (na Apple TV a grelha saltava de cima para baixo).
            .graphicsLayer()
            .drawWithContent {
                val s = armedScale * focusScale
                withTransform({
                    rotate(wobble?.value ?: 0f)
                    scale(s, s)
                }) { this@drawWithContent.drawContent() }
            }
            .focusEffect(focused, app.color, moving)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused() else press.reset()
            }
            .onPreviewKeyEvent { press.handle(it, onClick = onClick, onHold = onLongClick) },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(LocalHomeShapes.current.tile)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container,
            focusedContainerColor = container,
            pressedContainerColor = container,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Box(Modifier.fillMaxSize()) {
            BannerImage(app, custom, customPending)

            if (hasContinue) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(8.dp)
                        .shadow(2.dp, CircleShape)
                        .background(Color.White, CircleShape),
                )
            }
        }
    }
}

/** O que se vê num cartão de app: o ícone escolhido, o banner, ou o ícone da app sobre a cor dela. */
@Composable
fun BoxScope.BannerImage(app: LauncherApp, custom: ImageBitmap?, customPending: Boolean = false) {
    when {
        custom != null -> CustomIconImage(custom, background = app.color)
        customPending -> Unit
        app.banner != null -> Image(app.banner, contentDescription = app.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        app.icon != null -> Image(app.icon, contentDescription = app.label, modifier = Modifier.align(Alignment.Center).size(52.dp))
        else -> Text(app.label, Modifier.align(Alignment.Center).padding(8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** O abanar do modo "mover": graus para cada lado e o tempo de ida. */
private const val JiggleDegrees = 1.6f
private const val JIGGLE_MS = 130

/**
 * Um ícone escolhido pela pessoa dentro de um cartão 16:9: um banner (largo) enche o cartão;
 * um ícone quadrado (packs de telemóvel) fica ao centro sobre [background]. Um ícone com fundo transparente
 * (ex.: os logos brancos do Projectivy Icon Pack) fica sobre um fundo escuro, e não sobre a cor da app
 * (que no YouTube ou na Play Store é branca, e o logo desaparecia).
 */
@Composable
fun CustomIconImage(image: ImageBitmap, background: Color) {
    val transparent = remember(image) { image.hasTransparentEdges() }
    // Um ícone quadrado opaco (ex.: o da própria app, com o fundo dele) continua pelo cartão fora com a cor da borda,
    // em vez de ficar uma caixa de outra cor no meio do cartão.
    val edge = remember(image) { if (transparent) null else image.edgeColor() }
    val backdrop = if (transparent) iconBackdrop(LocalIconBackground.current) else Modifier.background(edge ?: background)
    if (image.width >= image.height * 1.4f) {
        Image(image, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().then(if (transparent) backdrop else Modifier))
    } else {
        Box(Modifier.fillMaxSize().then(backdrop), contentAlignment = Alignment.Center) {
            Image(image, null, modifier = Modifier.fillMaxHeight(0.7f).aspectRatio(image.width.toFloat() / image.height))
        }
    }
}

/** O fundo dos ícones transparentes escolhido em Aparência (AccountSettings.iconBackground). */
val LocalIconBackground = staticCompositionLocalOf { AccountSettings.BG_GRAPHITE }

/** Fundo grafite dos ícones transparentes, um pouco mais claro em cima (como os cartões escuros do tvOS). */
val GraphiteBackground = Brush.verticalGradient(listOf(Color(0xFF2C2E34), Color(0xFF121317)))

private fun iconBackdrop(spec: String): Modifier = when (spec) {
    AccountSettings.BG_NONE -> Modifier
    AccountSettings.BG_GRAPHITE -> Modifier.background(GraphiteBackground)
    else -> parseColor(spec)?.let { Modifier.background(it) } ?: Modifier.background(GraphiteBackground)
}

/** Se um cartão com este ícone fica sem fundo nenhum (ícone transparente e fundo "transparente"). */
@Composable
fun isSeeThrough(image: ImageBitmap?): Boolean {
    val transparent = remember(image) { image?.hasTransparentEdges() == true }
    return transparent && LocalIconBackground.current == AccountSettings.BG_NONE
}

/** Se as bordas do ícone são (quase todas) transparentes: vê-se uma amostra de pontos à volta. */
/**
 * A cor da borda, se a borda for toda de uma cor (o fundo de um ícone quadrado); null se variar (uma imagem até à
 * borda) ou se não der para ler os píxeis.
 */
private fun ImageBitmap.edgeColor(): Color? = runCatching {
    val bitmap = asAndroidBitmap()
    val w = bitmap.width - 1
    val h = bitmap.height - 1
    val pixels = (0..8).flatMap { i -> listOf(bitmap.getPixel(w * i / 8, 0), bitmap.getPixel(w * i / 8, h), bitmap.getPixel(0, h * i / 8), bitmap.getPixel(w, h * i / 8)) }
    val first = pixels.first()
    fun near(a: Int, b: Int) = abs(android.graphics.Color.red(a) - android.graphics.Color.red(b)) < 12 &&
        abs(android.graphics.Color.green(a) - android.graphics.Color.green(b)) < 12 &&
        abs(android.graphics.Color.blue(a) - android.graphics.Color.blue(b)) < 12
    if (pixels.all { near(it, first) }) Color(first or 0xFF000000.toInt()) else null
}.getOrNull()

private fun ImageBitmap.hasTransparentEdges(): Boolean {
    val bitmap = asAndroidBitmap()
    if (!bitmap.hasAlpha()) return false
    val w = bitmap.width - 1
    val h = bitmap.height - 1
    val points = (0..8).flatMap { i ->
        val x = w * i / 8
        val y = h * i / 8
        listOf(x to 0, x to h, 0 to y, w to y)
    }
    // Uma imagem em memória da GPU (HARDWARE) não deixa ler píxeis: fica como opaca.
    val clear = runCatching { points.count { (x, y) -> android.graphics.Color.alpha(bitmap.getPixel(x, y)) < 128 } }.getOrDefault(0)
    return clear >= points.size / 2
}
