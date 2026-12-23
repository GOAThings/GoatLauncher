package cc.slokker.goatlauncher.ui.home

import cc.slokker.goatlauncher.ui.common.focusSoon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import cc.slokker.goatlauncher.ui.common.GoatIcons
import cc.slokker.goatlauncher.ui.common.PinPad
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import cc.slokker.goatlauncher.ui.common.TvTextField
import cc.slokker.goatlauncher.ui.common.GlassButton
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.data.LauncherApp
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.common.dialogPanel
import cc.slokker.goatlauncher.ui.common.PopupBackdrop
import cc.slokker.goatlauncher.ui.common.popupGlass
import cc.slokker.goatlauncher.ui.common.fadeAlpha
import cc.slokker.goatlauncher.ui.theme.GoatColors
import cc.slokker.goatlauncher.ui.theme.GoatShapes
import kotlinx.coroutines.delay

/** Nome da app no launcher (ex.: "YouTube" em vez de "TizenTube"). Guardar vazio repõe o nome da app. */
@Composable
internal fun RenameDialog(app: LauncherApp, custom: Boolean, onSave: (String?) -> Unit, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val field = remember { FocusRequester() }
    var text by remember { mutableStateOf(app.label) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PopupBackdrop(contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .dialogPanel(460.dp)
                    .padding(20.dp),
            ) {
                Text(s.rename, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 12.dp))
                TvTextField(text, { text = it }, s.nameHint, Modifier.fillMaxWidth().focusRequester(field), onDone = { onSave(text) })
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassButton(s.save, onClick = { onSave(text) })
                    if (custom) GlassButton(s.restoreName, onClick = { onSave(null) })
                    GlassButton(s.cancel, onClick = onDismiss)
                }
            }
        }
        LaunchedEffect(Unit) { field.focusSoon() }
    }
}

/**
 * Da primeira vez, se o Home ainda abre o ecrã inicial do Android: ligar o "Manter como ecrã inicial" na Acessibilidade
 * ([onTurnOn]). Escolher o GoatLauncher em "App de ecrã inicial predefinida" não chega: no Google TV o Android passa a
 * dizer que é ele, mas o Home continua a abrir o launcher da Google (visto no emulador).
 */
@Composable
internal fun HomeSetupDialog(onTurnOn: () -> Unit, onLater: () -> Unit) {
    val s = LocalStrings.current
    val first = remember { FocusRequester() }
    Dialog(onDismissRequest = onLater, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PopupBackdrop(contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .dialogPanel(640.dp)
                    .padding(20.dp),
            ) {
                Text(s.homeSetupTitle, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
                Text(s.homeSetupText, style = MaterialTheme.typography.bodyMedium, color = GoatColors.TextDim)
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassButton(s.homeSetupTurnOn, onClick = onTurnOn, modifier = Modifier.focusRequester(first))
                    GlassButton(s.homeSetupLater, onClick = onLater)
                }
            }
        }
        LaunchedEffect(Unit) { first.focusSoon() }
    }
}

/** Junto de quê abre um menu: [bounds] em coordenadas da janela (null = ao centro do ecrã). [beside]: ao lado, e não por cima. */
@Immutable
internal data class MenuAnchor(val bounds: Rect?, val beside: Boolean = false)

/** O sítio de um elemento na janela, para abrir um menu junto dele (null se já não está no ecrã). */
internal fun LayoutCoordinates?.windowBounds(): Rect? = this?.takeIf { it.isAttached }?.boundsInWindow()

/** O abrir e fechar de um menu: a transparência de agora ([alpha], lida só ao desenhar) e se ainda está aberto. */
@Stable
internal class MenuFade(val alpha: () -> Float, val isOpen: () -> Boolean)

/**
 * Um menu do ecrã inicial, aberto enquanto [target] não for null. Desenha-se por cima do ecrã, não numa janela à parte
 * (Dialog): abre sem criar janela nova.
 */
@Composable
internal fun <T : Any> MenuOverlay(target: () -> T?, content: @Composable (T, MenuFade) -> Unit) {
    // Guarda o último para o fade de saída não ficar vazio.
    var shown by remember { mutableStateOf<T?>(null) }
    val open = target()
    if (open != null) shown = open
    // O fade não é o do AnimatedVisibility (uma camada do ecrã inteiro, que na SHIELD a 4K se compunha a
    // cada frame): o escurecimento e o painel do menu leem a transparência ao desenhar (ver PopupBackdrop).
    AnimatedVisibility(visible = open != null, enter = EnterTransition.None, exit = ExitTransition.None) {
        val alpha by transition.animateFloat(
            transitionSpec = {
                if (targetState == EnterExitState.Visible) tween(MENU_MS, delayMillis = MENU_BUILD_MS) else tween(MENU_MS)
            },
            label = "menuAlpha",
        ) { if (it == EnterExitState.Visible) 1f else 0f }
        val value = shown ?: return@AnimatedVisibility
        val current by rememberUpdatedState(target)
        content(value, remember { MenuFade(alpha = { alpha }, isOpen = { current() != null }) })
    }
}

/** O tempo de abrir e fechar tudo o que se põe por cima do ecrã inicial. */
internal const val MENU_MS = 120

/** O menu constrói-se no primeiro frame (na SHIELD ~30 ms): o fade só começa dois frames depois, para esse frame
 * pesado passar ainda invisível. */
internal const val MENU_BUILD_MS = 34

/**
 * O menu de um conteúdo do "Continuar a ver" (manter OK nele): continuar, tirá-lo da lista (volta quando se voltar a ver,
 * ver RemovedTitles) e abrir a app dele ([appName]).
 */
@Composable
internal fun TitleMenu(anchor: MenuAnchor, appName: String, fade: MenuFade, onPlay: () -> Unit, onRemove: () -> Unit, onOpenApp: () -> Unit) {
    val s = LocalStrings.current
    val first = remember { FocusRequester() }
    MenuPanel(anchor, fade) {
        MenuRow(GoatIcons.Play, s.continueNow, onPlay, Modifier.focusRequester(first))
        MenuRow(GoatIcons.VisibilityOff, s.removeFromList, onRemove, subtitle = s.removeFromListHint)
        MenuRow(GoatIcons.Apps, s.openApp(appName), onOpenApp)
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

/**
 * O menu de uma app (manter OK), junto ao banner dela ([anchor]). Primeiro só o principal; "Mais opções…" mostra o resto
 * no mesmo menu.
 */
@Composable
internal fun AppMenu(
    app: LauncherApp,
    anchor: MenuAnchor,
    fade: MenuFade,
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
    val first = remember { FocusRequester() }
    var more by remember(app.packageName) { mutableStateOf(false) }
    MenuPanel(anchor, fade) {
        MenuRow(GoatIcons.Move, s.moveApp(app.label), onMove, Modifier.focusRequester(first))
        if (favorite != null) {
            MenuRow(if (favorite) GoatIcons.Star else GoatIcons.StarOutline, if (favorite) s.removeFromFavorites else s.addToFavorites, onToggleFavorite)
        }
        MenuRow(GoatIcons.Palette, s.changeIcon, onChangeIcon)
        MenuRow(GoatIcons.Info, s.appInfo, onInfo)
        // "Mais opções…" tem o foco e passa a ser, ela própria, a primeira das novas. Tirada do menu, o foco caía por
        // um instante no ecrã por baixo, e na Apple TV a página saltava para a doca.
        MenuRow(if (more) GoatIcons.Edit else GoatIcons.More, if (more) s.rename else s.moreOptions, { if (more) onRename() else more = true })
        if (more) {
            MenuRow(if (hidden) GoatIcons.Visibility else GoatIcons.VisibilityOff, if (hidden) s.showOnHome else s.hide, onHide)
            MenuRow(GoatIcons.Play, if (continueOff) s.showContinue else s.hideContinue, onToggleContinue)
            if (lock != null) MenuRow(GoatIcons.Lock, if (lock) s.unlockAppMenu else s.lockApp, onToggleLock)
            if (onUninstall != null) MenuRow(GoatIcons.Delete, s.uninstall, onUninstall)
        }
    }
    LaunchedEffect(Unit) { first.focusSoon() }
}

/**
 * Um menu do ecrã inicial (manter OK), com o mesmo aspeto dos menus da GoatTV: um painel de vidro junto a [anchor]
 * com as suas [MenuRow]. Voltar é tratado no ecrã (fecha o menu); aqui só se escurece um pouco o fundo e se prende o
 * foco ao menu enquanto está aberto: já fechado, a apagar-se, larga-o (o banner por baixo já o pediu).
 */
@Composable
private fun MenuPanel(anchor: MenuAnchor, fade: MenuFade, content: @Composable ColumnScope.() -> Unit) {
    PopupBackdrop(alpha = fade.alpha) {
        Column(
            Modifier
                .placeNear(anchor)
                .width(MENU_WIDTH)
                .fadeAlpha(fade.alpha)
                // O vidro de todas as janelas (sem desfocagem: não copia o ecrã ao abrir).
                .popupGlass()
                .padding(MENU_PADDING)
                .focusProperties {
                    onEnter = { if (!fade.isOpen()) cancelFocusChange() }
                    onExit = { if (fade.isOpen()) cancelFocusChange() }
                }
                .focusGroup(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            content = content,
        )
    }
}

/** Uma opção de um menu: ícone, texto e, por baixo, uma explicação curta ([subtitle]); com foco, branca com o texto escuro. */
@Composable
private fun MenuRow(icon: ImageVector, title: String, onClick: () -> Unit, modifier: Modifier = Modifier, subtitle: String? = null) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(GoatShapes.Control),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = GoatColors.Text,
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
            pressedContainerColor = Color.White.copy(alpha = 0.8f),
            pressedContentColor = Color.Black,
        ),
        // Sem crescer: só muda de cor.
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalContentColor.current.copy(alpha = 0.72f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Põe o menu junto a [anchor], sem sair do ecrã. Um banner: um pouco para dentro da esquerda dele e por cima ou por baixo
 * (ver [menuTop]). Um botão ([MenuAnchor.beside]): a seguir a ele, os dois centrados. Sem sítio conhecido, ao centro.
 */
private fun Modifier.placeNear(anchor: MenuAnchor): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    val margin = MENU_MARGIN.roundToPx()
    val gap = MENU_GAP.roundToPx()
    val w = placeable.width
    val h = placeable.height
    val maxX = (constraints.maxWidth - w - margin).coerceAtLeast(margin)
    val maxY = (constraints.maxHeight - h - margin).coerceAtLeast(margin)
    val at = anchor.bounds
    val (x, y) = when {
        at == null -> (constraints.maxWidth - w) / 2 to (constraints.maxHeight - h) / 2
        anchor.beside -> {
            // Em árabe o que vem a seguir está à esquerda.
            val x = if (layoutDirection == LayoutDirection.Rtl) at.left.toInt() - gap - w else at.right.toInt() + gap
            x.coerceIn(margin, maxX) to (at.center.y.toInt() - h / 2).coerceIn(margin, maxY)
        }
        else -> {
            val x = (at.left.toInt() + MENU_INSET.roundToPx()).coerceIn(margin, maxX)
            x to menuTop(at.top.toInt(), at.bottom.toInt(), h, constraints.maxHeight, gap, margin)
        }
    }
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(x, y) }
}

/**
 * A altura a que começa o menu de um banner (que vai de [top] a [bottom]): por cima dele, por baixo se não couber, ou,
 * se também não couber (com "Mais opções…"), encostado ao lado onde o tapa menos. [height]: a do menu; [screen]: a do ecrã.
 */
internal fun menuTop(top: Int, bottom: Int, height: Int, screen: Int, gap: Int, margin: Int): Int {
    val above = top - gap - height
    val below = bottom + gap
    val last = (screen - height - margin).coerceAtLeast(margin)
    return when {
        above >= margin -> above
        below <= last -> below
        top >= screen - bottom -> margin
        else -> last
    }
}

private val MENU_WIDTH = 300.dp
/** Entre a borda do menu e as opções, como na GoatTV. */
private val MENU_PADDING = 6.dp
private val MENU_MARGIN = 24.dp
private val MENU_GAP = 12.dp
/** Quanto o menu entra para dentro do banner, a partir da esquerda (como um balão a sair dele). */
private val MENU_INSET = 32.dp

/**
 * O teclado do código por cima do ecrã (Voltar cancela: ver o ecrã). [onPin] devolve false se estiver errado.
 * Depois de muitas tentativas erradas, [waitMs] diz quanto falta: até lá o teclado mostra o tempo e não aceita nada.
 */
@Composable
internal fun PinOverlay(title: String, waitMs: () -> Long, onPin: (String) -> Boolean) {
    val s = LocalStrings.current
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var wait by remember { mutableLongStateOf(waitMs()) }
    LaunchedEffect(attempt) {
        while (wait > 0) {
            delay(wait.coerceAtMost(1000))
            wait = waitMs()
            if (wait == 0L) error = null
        }
    }
    PopupBackdrop(contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .dialogPanel(440.dp)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // A cada tentativa errada o teclado recomeça (e volta a mostrar o erro, mesmo que seja o mesmo texto).
            key(attempt) {
                PinPad(
                    title = title,
                    message = if (wait > 0) s.pinWait(waitText(wait)) else error,
                    waiting = wait > 0,
                    onDone = { pin ->
                        if (!onPin(pin)) {
                            error = s.wrongPin
                            wait = waitMs()
                            attempt++
                        }
                    },
                )
            }
            Text(s.forgotPin, style = MaterialTheme.typography.bodySmall, color = GoatColors.TextFaint, textAlign = TextAlign.Center)
        }
    }
}

/** Minutos e segundos, arredondados para cima. */
private fun waitText(ms: Long): String {
    val seconds = (ms + 999) / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
