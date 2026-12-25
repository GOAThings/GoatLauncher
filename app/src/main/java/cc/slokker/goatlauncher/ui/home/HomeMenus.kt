package cc.slokker.goatlauncher.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.data.LauncherApp
import cc.slokker.goatlauncher.data.WatchNextItem
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.common.GoatIcons
import cc.slokker.goatlauncher.ui.common.PopupMotion
import cc.slokker.goatlauncher.ui.common.PopupPadding
import cc.slokker.goatlauncher.ui.common.focusSoon
import cc.slokker.goatlauncher.ui.common.lerpRect
import cc.slokker.goatlauncher.ui.common.popupArea
import cc.slokker.goatlauncher.ui.common.popupAt
import cc.slokker.goatlauncher.ui.common.popupItem
import cc.slokker.goatlauncher.ui.common.popupShape
import cc.slokker.goatlauncher.ui.common.popupSpring
import cc.slokker.goatlauncher.ui.theme.GoatColors
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/*
 * Os menus do ecrã inicial (manter OK numa app ou num conteúdo), como o "Mais" e as listas da GoatTV: uma forma preta sai de
 * trás do que se carregou e cresce para onde há sítio. A imagem dele fica no pé dela, como título, e a primeira opção é a que
 * está mais perto. Ver Popup.
 */

/** De que sai um menu: [bounds] em coordenadas da janela (null: do cimo do ecrã). [button]: um botão, que passa a ser a primeira opção. */
@Immutable
internal data class MenuAnchor(val bounds: Rect?, val button: Boolean = false)

/** O sítio de um elemento na janela, para abrir um menu dele (null se já não está no ecrã). */
internal fun LayoutCoordinates?.windowBounds(): Rect? = this?.takeIf { it.isAttached }?.boundsInWindow()

/**
 * Um menu do ecrã inicial, aberto enquanto [target] não for null. Desenha-se por cima do ecrã, não numa janela à parte
 * (Dialog): abre sem criar janela nova. Ao fechar fica construído até a forma voltar a entrar de onde saiu.
 */
@Composable
internal fun <T : Any> MenuOverlay(target: () -> T?, content: @Composable (T, PopupMotion) -> Unit) {
    var shown by remember { mutableStateOf<T?>(null) }
    val motion = remember { PopupMotion() }
    val open = target()
    if (open != null) shown = open
    LaunchedEffect(open != null) {
        if (open != null) {
            motion.open()
        } else if (shown != null) {
            motion.close()
            shown = null
        }
    }
    shown?.let { content(it, motion) }
}

/**
 * Uma opção de um menu: ícone (ou uma [image], a de uma app), texto e, por baixo, uma explicação curta. [id] é a mesma enquanto
 * a opção for a mesma linha. [checked]: é a que está em uso.
 */
@Immutable
private class MenuEntry(
    val id: String,
    val icon: ImageVector,
    val title: String,
    val subtitle: String? = null,
    val image: ImageBitmap? = null,
    val checked: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * O menu de um conteúdo do "Continuar a ver" (manter OK nele): continuar, tirá-lo da lista (volta quando se voltar a ver,
 * ver RemovedTitles) e abrir a app dele ([appName]). [picture]: a imagem dele, para o pé do menu.
 */
@Composable
internal fun TitleMenu(
    anchor: MenuAnchor,
    title: String,
    appName: String,
    motion: PopupMotion,
    picture: @Composable () -> Unit,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    onOpenApp: () -> Unit,
) {
    val s = LocalStrings.current
    MenuPanel(
        anchor, motion, title, picture,
        listOf(
            MenuEntry("play", GoatIcons.Play, s.continueNow, onClick = onPlay),
            MenuEntry("remove", GoatIcons.VisibilityOff, s.removeFromList, s.removeFromListHint, onClick = onRemove),
            MenuEntry("app", GoatIcons.Apps, s.openApp(appName), onClick = onOpenApp),
        ),
    )
}

/** Em que app se vê um filme, a sair do botão "Ver" da página dele ([anchor]): as que há nesta TV, e a que está escolhida. */
@Composable
internal fun MovieAppMenu(apps: List<LauncherApp>, current: String?, anchor: MenuAnchor, motion: PopupMotion, onPick: (LauncherApp) -> Unit) {
    MenuPanel(
        anchor, motion, name = "", picture = {},
        apps.map { app ->
            MenuEntry(app.packageName, GoatIcons.Play, app.label, image = app.smallIcon, checked = app.packageName == current, onClick = { onPick(app) })
        },
        start = current,
    )
}

/**
 * O menu de uma app (manter OK), a sair do banner dela ([anchor]). Primeiro só o principal; "Mais opções…" mostra o resto
 * no mesmo menu, que cresce.
 */
@Composable
internal fun AppMenu(
    app: LauncherApp,
    anchor: MenuAnchor,
    motion: PopupMotion,
    /** O banner da app, como está no ecrã. */
    picture: @Composable () -> Unit,
    /** Onde fica a forma do menu aberta (na janela). */
    onPanel: (Rect) -> Unit,
    onMove: () -> Unit,
    /** A app está nos favoritos; null = sem a opção. */
    favorite: Boolean?,
    onToggleFavorite: () -> Unit,
    onChangeIcon: () -> Unit,
    onRename: () -> Unit,
    hidden: Boolean,
    onHide: () -> Unit,
    continueOff: Boolean,
    onToggleContinue: () -> Unit,
    onInfo: () -> Unit,
    lock: Boolean?,
    onToggleLock: () -> Unit,
    /** null nas apps do sistema. */
    onUninstall: (() -> Unit)?,
) {
    val s = LocalStrings.current
    var more by remember(app.packageName) { mutableStateOf(false) }
    MenuPanel(
        anchor, motion, app.label, picture,
        buildList {
            add(MenuEntry("move", GoatIcons.Move, s.moveApp(app.label), onClick = onMove))
            if (favorite != null) {
                add(MenuEntry("favorite", if (favorite) GoatIcons.Star else GoatIcons.StarOutline, if (favorite) s.removeFromFavorites else s.addToFavorites, onClick = onToggleFavorite))
            }
            add(MenuEntry("icon", GoatIcons.Palette, s.changeIcon, onClick = onChangeIcon))
            add(MenuEntry("info", GoatIcons.Info, s.appInfo, onClick = onInfo))
            // "Mais opções…" tem o foco e passa a ser, ela própria, a primeira das novas. Tirada do menu, o foco caía por
            // um instante no ecrã por baixo, e na Apple TV a página saltava para a doca.
            add(MenuEntry("more", if (more) GoatIcons.Edit else GoatIcons.More, if (more) s.rename else s.moreOptions) { if (more) onRename() else more = true })
            if (more) {
                add(MenuEntry("hide", if (hidden) GoatIcons.Visibility else GoatIcons.VisibilityOff, if (hidden) s.showOnHome else s.hide, onClick = onHide))
                add(MenuEntry("continue", GoatIcons.Play, if (continueOff) s.showContinue else s.hideContinue, onClick = onToggleContinue))
                if (lock != null) add(MenuEntry("lock", GoatIcons.Lock, if (lock) s.unlockAppMenu else s.lockApp, onClick = onToggleLock))
                if (onUninstall != null) add(MenuEntry("uninstall", GoatIcons.Delete, s.uninstall, onClick = onUninstall))
            }
        },
        onPanel,
    )
}

/** O banner de uma app, com o ícone escolhido ([custom]), para o pé do menu dela. */
@Composable
internal fun AppPicture(app: LauncherApp, custom: ImageBitmap?) {
    Box(Modifier.fillMaxSize().background(if (isSeeThrough(custom)) Color(0xFF1B1D22) else app.color)) { BannerImage(app, custom) }
}

/** A imagem de um conteúdo do "Continuar a ver", como no cartão dele. */
@Composable
internal fun CardPicture(item: WatchNextItem) {
    Box(Modifier.fillMaxSize().background(GoatColors.CardSurface), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = item.imageUri,
            contentDescription = null,
            contentScale = if (item.isChannel) ContentScale.Fit else ContentScale.Crop,
            modifier = Modifier.fillMaxSize().then(if (item.isChannel) Modifier.padding(12.dp) else Modifier),
        )
    }
}

/**
 * Um menu: as [entries], da mais perto de [anchor] para a mais longe, e no pé a [picture] do que se carregou com o [name] ao
 * lado (num botão ou num cartão grande não há pé: vê-se o próprio). Voltar é tratado no ecrã. O foco fica preso ao menu
 * enquanto está aberto; já a fechar, larga-o (o que está por baixo já o pediu).
 */
@Composable
private fun MenuPanel(
    anchor: MenuAnchor,
    motion: PopupMotion,
    name: String,
    picture: @Composable () -> Unit,
    entries: List<MenuEntry>,
    onPanel: (Rect) -> Unit = {},
    /** A opção com foco ao abrir ([MenuEntry.id]); null, ou uma que não está cá = a mais perto do sítio de onde sai. */
    start: String? = null,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Onde fica tudo, em px do ecrã, e a camada em que o menu se desenha: saem da medida, e leem-se ao desenhar.
    var place by remember { mutableStateOf<MenuPlace?>(null) }
    var area by remember { mutableStateOf(IntRect.Zero) }
    fun Rect.inside() = translate(-area.left.toFloat(), -area.top.toFloat())
    val scope = rememberCoroutineScope()
    // Com "Mais opções…" a forma cresce com uma mola; ao abrir já tem o tamanho dela.
    val height = remember { Animatable(0f) }
    LaunchedEffect(place?.panel?.height) {
        val h = place?.panel?.height ?: return@LaunchedEffect
        if (height.value == 0f || motion.grown < 0.01f) height.snapTo(h) else height.animateTo(h, popupSpring(0.42f, 0.8f))
    }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.focusSoon() }
    val rows = remember { mutableStateMapOf<String, Rect>() }
    var focused by remember { mutableStateOf<String?>(null) }
    val pillY = remember { Animatable(0f) }
    val pillH = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        snapshotFlow { focused?.let { rows[it] } }.collect { r ->
            if (r == null) return@collect
            if (pillH.value == 0f) {
                pillY.snapTo(r.top)
                pillH.snapTo(r.height)
            } else {
                scope.launch { pillY.animateTo(r.top, popupSpring(0.28f, 0.86f)) }
                scope.launch { pillH.animateTo(r.height, popupSpring(0.28f, 0.86f)) }
            }
        }
    }
    fun open(): Rect = place?.let { p -> if (p.up) p.panel.copy(top = p.panel.bottom - height.value) else p.panel.copy(bottom = p.panel.top + height.value) } ?: Rect.Zero

    Layout(
        contents = listOf(
            {
                val shown = if (place?.up != false) entries.asReversed() else entries
                val begin = entries.firstOrNull { it.id == start } ?: entries.first()
                Column(
                    Modifier
                        .drawBehind {
                            val h = pillH.value
                            if (h > 0f) drawRoundRect(Color.White, Offset(0f, pillY.value), Size(size.width, h), CornerRadius(minOf(h / 2, PILL_RADIUS.toPx())), alpha = motion.shown(0))
                        }
                        .focusProperties {
                            onEnter = { if (!motion.isOpen) cancelFocusChange() }
                            onExit = { if (motion.isOpen) cancelFocusChange() }
                        }
                        .focusGroup(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    shown.forEach { entry ->
                        key(entry.id) {
                            MenuRow(
                                entry, focused == entry.id,
                                Modifier
                                    .then(if (entry === begin) Modifier.focusRequester(first) else Modifier)
                                    .onFocusChanged { if (it.isFocused) focused = entry.id }
                                    .onPlaced { rows[entry.id] = it.boundsInParent() }
                                    .popupItem(motion, entries.indexOf(entry)),
                            )
                        }
                    }
                }
            },
            {
                Text(
                    name,
                    Modifier.popupItem(motion, 0),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
        ),
        modifier = Modifier
            .popupAt { area.topLeft }
            .popupShape(motion, from = { (place?.from ?: Rect.Zero).inside() }, to = { open().inside() }, fromRadius = if (anchor.button) 20.dp else 12.dp),
    ) { (columns, names), constraints ->
        val padding = PopupPadding.toPx()
        val width = MENU_WIDTH.roundToPx()
        val list = columns.first().measure(Constraints.fixedWidth(width - 2 * padding.roundToInt()))
        val at = menuPlace(
            anchor.bounds, anchor.button, list.height.toFloat(), width.toFloat(),
            Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()),
            margin = MENU_MARGIN.toPx(), padding = padding, foot = MENU_FOOT.toPx(), pictureMax = PICTURE_MAX.toPx(), rtl = rtl,
        )
        val text = at.picture?.let { names.first().measure(Constraints(maxWidth = at.nameWidth.roundToInt().coerceAtLeast(0))) }
        val around = popupArea(Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()), at.from, at.panel)
        // Já aqui, e não ao colocar: a camada (popupAt) lê-o logo a seguir, no mesmo frame.
        area = around
        if (place != at) {
            place = at
            onPanel(at.panel)
        }
        layout(around.width, around.height) {
            list.place((at.panel.left + padding).roundToInt() - around.left, at.listTop.roundToInt() - around.top)
            text?.place(at.nameLeft.roundToInt() - around.left, (at.picture.center.y - text.height / 2).roundToInt() - around.top)
        }
    }
    // A imagem por cima da forma, desde o sítio onde estava (com foco, um pouco maior) até ao pé do menu.
    val focusScale = LocalFocusScale.current
    place?.picture?.let { to ->
        val from = anchor.bounds ?: return@let
        Box(
            Modifier
                .layoutAt(to)
                .graphicsLayer {
                    val p = motion.grown
                    val r = lerpRect(from, to, p)
                    val grow = lerp(focusScale, 1f, p.coerceIn(0f, 1f))
                    translationX = r.center.x - to.center.x
                    translationY = r.center.y - to.center.y
                    scaleX = grow
                    scaleY = grow
                    // Vê-se sempre por cima do preto; a fechar, desfaz-se por cima da verdadeira, que já tem outra vez o foco.
                    alpha = if (p <= 0.002f) 0f else motion.pictureSeen
                }
                .clip(RoundedCornerShape(LocalHomeShapes.current.tile)),
        ) { picture() }
    }
}

/** Um elemento do tamanho e no sítio de [rect], em px. */
private fun Modifier.layoutAt(rect: Rect): Modifier = fillMaxSize().layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints.fixed(rect.width.roundToInt(), rect.height.roundToInt()))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(rect.left.roundToInt(), rect.top.roundToInt()) }
}

/** Uma linha de um menu: escura quando a cápsula branca está nela. */
@Composable
private fun MenuRow(entry: MenuEntry, focused: Boolean, modifier: Modifier = Modifier) {
    val ink by animateColorAsState(if (focused) Color.Black else GoatColors.Text, tween(110), label = "menuInk")
    Surface(
        onClick = entry.onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(CircleShape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            focusedContainerColor = Color.Transparent,
            pressedContainerColor = Color.Black.copy(alpha = 0.12f),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        CompositionLocalProvider(LocalContentColor provides ink) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                if (entry.image != null) {
                    Image(entry.image, contentDescription = null, modifier = Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)))
                } else {
                    Icon(entry.icon, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(entry.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (entry.subtitle != null) {
                        Text(
                            entry.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalContentColor.current.copy(alpha = 0.72f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (entry.checked) Icon(GoatIcons.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/** Onde fica um menu e o que está lá dentro, em px (ver [menuPlace]). */
internal data class MenuPlace(
    /** A forma aberta, e o sítio de onde sai. */
    val panel: Rect,
    val from: Rect,
    /** Cresce para cima: a opção mais perto do que se carregou é a de baixo. */
    val up: Boolean,
    /** Onde começam as opções. */
    val listTop: Float,
    /** A imagem do que se carregou, no pé do menu, e o espaço do nome ao lado dela; null num botão e num cartão grande. */
    val picture: Rect? = null,
    val nameLeft: Float = 0f,
    val nameWidth: Float = 0f,
)

/**
 * O sítio de um menu com [list] px de opções e [width] de largura, a sair de [anchor] (null: do meio do ecrã).
 *  - De um banner ou cartão pequeno (até [pictureMax] de altura): à volta dele, que fica no pé do menu com [foot] de folga.
 *  - De um [button]: a primeira opção fica em cima do botão.
 *  - De um cartão grande: por cima dele, encostado ao canto de baixo.
 * Cresce para cima se couber acima da [margin] do ecrã, senão para baixo; se não couber em nenhum lado, encosta-se à margem.
 */
internal fun menuPlace(
    anchor: Rect?, button: Boolean, list: Float, width: Float, screen: Size,
    margin: Float, padding: Float, foot: Float, pictureMax: Float, rtl: Boolean,
): MenuPlace {
    if (anchor == null) {
        val h = list + 2 * padding
        val panel = Rect(Offset((screen.width - width) / 2, (screen.height - h) / 2), Size(width, h))
        return MenuPlace(panel, Rect(panel.center, panel.center).inflate(padding), up = false, listTop = panel.top + padding)
    }
    val picture = !button && anchor.height <= pictureMax
    // O que o menu tem à volta do que se carregou, e a altura toda.
    val around = if (button) padding else if (picture) foot else -2 * padding
    val height = if (picture) list + padding + anchor.height + 2 * foot else list + 2 * padding
    fun left(): Float {
        val wanted = if (rtl) anchor.right + around - width else anchor.left - around
        return wanted.coerceIn(margin, (screen.width - margin - width).coerceAtLeast(margin))
    }
    val bottom = anchor.bottom + around
    val top = anchor.top - around
    val last = screen.height - margin
    val up = when {
        bottom - height >= margin -> true
        top + height <= last && !button -> false
        else -> anchor.center.y > screen.height / 2
    }
    val y = when {
        bottom - height >= margin -> bottom - height
        up -> margin
        top + height <= last -> top
        else -> (last - height).coerceAtLeast(margin)
    }
    val panel = Rect(Offset(left(), y), Size(width, height))
    val from = when {
        picture || button -> anchor
        // Uma cápsula no canto de baixo do cartão grande.
        else -> {
            val h = 3 * padding
            val x = if (rtl) panel.right - 4 * h else panel.left
            Rect(Offset(x, (if (up) panel.bottom else panel.top + h) - h), Size(4 * h, h))
        }
    }
    if (!picture) return MenuPlace(panel, from, up, listTop = panel.top + padding)
    val image = Rect(Offset(anchor.left, if (up) panel.bottom - foot - anchor.height else panel.top + foot), anchor.size)
    // O nome fica do lado onde sobra mais espaço.
    val before = image.left - panel.left
    val after = panel.right - image.right
    val gap = 1.4f * foot
    return MenuPlace(
        panel, from, up,
        listTop = if (up) panel.top + padding else image.bottom + foot,
        picture = image,
        nameLeft = if (after >= before) image.right + gap else panel.left + gap,
        nameWidth = maxOf(after, before) - 2 * gap,
    )
}

private val MENU_WIDTH = 310.dp
private val MENU_MARGIN = 22.dp

/** A folga à volta da imagem no pé do menu; daí para cima de [PICTURE_MAX] de altura, um cartão é grande demais para lá estar. */
private val MENU_FOOT = 10.dp
private val PICTURE_MAX = 110.dp

/** A cápsula de uma linha com explicação (mais alta) fica com estes cantos. */
private val PILL_RADIUS = 20.dp
