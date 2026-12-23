package cc.slokker.goatlauncher.ui.common

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

/**
 * Trata a tecla Voltar antes do Compose. Sem isto, a primeira pressão só tira o foco do
 * grupo atual (FocusDirection.Exit) e é preciso carregar duas vezes.
 * [onBack] devolve false para deixar a tecla seguir (ex.: para um nível de fora).
 */
fun Modifier.onBackKey(onBack: () -> Boolean): Modifier = onPreviewKeyEvent { e ->
    if (e.key.nativeKeyCode != AndroidKeyEvent.KEYCODE_BACK) return@onPreviewKeyEvent false
    // Consome as duas metades da tecla; a ação corre ao largar.
    if (e.type == KeyEventType.KeyUp) onBack() else true
}

/**
 * As setas conforme se lê. Em árabe o ecrã está todo ao contrário: o que vem antes (as categorias das Definições, a
 * página de cima) fica à direita, e é → que lá vai.
 */
@Immutable
class ReadingArrows(rtl: Boolean) {
    /** A tecla que vai para trás: ← (em árabe, →). */
    val backKey: Key = if (rtl) Key.DirectionRight else Key.DirectionLeft

    /** Para onde o foco vai com ela, e com a outra. */
    val back: FocusDirection = if (rtl) FocusDirection.Right else FocusDirection.Left
    val forward: FocusDirection = if (rtl) FocusDirection.Left else FocusDirection.Right
}

@Composable
fun readingArrows(): ReadingArrows {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return remember(rtl) { ReadingArrows(rtl) }
}

/**
 * Numa subpágina, ← faz de Voltar quando não há para onde ir à esquerda dentro dela (em árabe é →, ver
 * [ReadingArrows]). O que trata ← por si (campos de texto, a grelha a meio) fica com a tecla; o foco nunca sai da
 * página por ←. Manter a tecla carregada não recua várias páginas.
 */
@Composable
fun Modifier.leftGoesBack(enabled: Boolean, onBack: () -> Unit): Modifier {
    if (!enabled) return this
    val focusManager = LocalFocusManager.current
    val arrows = readingArrows()
    return this
        .focusProperties { onExit = { if (requestedFocusDirection == arrows.back) cancelFocusChange() } }
        .focusGroup()
        .onKeyEvent { e ->
            if (e.key != arrows.backKey || e.type != KeyEventType.KeyDown) return@onKeyEvent false
            if (!focusManager.moveFocus(arrows.back) && e.nativeKeyEvent.repeatCount == 0) onBack()
            true
        }
}
