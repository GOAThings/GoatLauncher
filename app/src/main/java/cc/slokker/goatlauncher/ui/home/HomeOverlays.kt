package cc.slokker.goatlauncher.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.data.LauncherApp
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.common.PinEntry
import cc.slokker.goatlauncher.ui.common.PinPad
import cc.slokker.goatlauncher.ui.common.PopupButton
import cc.slokker.goatlauncher.ui.common.PopupMotion
import cc.slokker.goatlauncher.ui.common.PopupWindow
import cc.slokker.goatlauncher.ui.common.TvTextField
import cc.slokker.goatlauncher.ui.common.focusSoon
import cc.slokker.goatlauncher.ui.common.rememberPopupLeave
import cc.slokker.goatlauncher.ui.theme.GoatColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * As janelas ao centro do ecrã inicial. Como os menus (HomeMenus), saem do que se carregou ([from], na janela) e voltam para
 * lá: ver Popup.
 */

/** Nome da app no launcher (ex.: "YouTube" em vez de "TizenTube"). Guardar vazio repõe o nome da app. */
@Composable
internal fun RenameDialog(app: LauncherApp, from: Rect?, custom: Boolean, onSave: (String?) -> Unit, onDismiss: () -> Unit) {
    val s = LocalStrings.current
    val field = remember { FocusRequester() }
    var text by remember { mutableStateOf(app.label) }
    val popup = rememberPopupLeave()
    Dialog(onDismissRequest = { popup.leave(onDismiss) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PopupWindow(from, popup.motion, Modifier.width(470.dp)) {
            Column {
                Text(s.rename, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 14.dp))
                TvTextField(
                    text, { text = it }, s.nameHint, Modifier.fillMaxWidth().focusRequester(field),
                    onDone = { popup.leave { onSave(text) } }, shape = RoundedCornerShape(14.dp),
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PopupButton(s.save, onClick = { popup.leave { onSave(text) } })
                    if (custom) PopupButton(s.restoreName, onClick = { popup.leave { onSave(null) } })
                    PopupButton(s.cancel, onClick = { popup.leave(onDismiss) })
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
    val popup = rememberPopupLeave()
    Dialog(onDismissRequest = { popup.leave(onLater) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PopupWindow(from = null, popup.motion, Modifier.width(640.dp)) {
            Column {
                Text(s.homeSetupTitle, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
                Text(s.homeSetupText, style = MaterialTheme.typography.bodyMedium, color = GoatColors.TextDim)
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PopupButton(s.homeSetupTurnOn, onClick = { popup.leave(onTurnOn) }, modifier = Modifier.focusRequester(first))
                    PopupButton(s.homeSetupLater, onClick = { popup.leave(onLater) })
                }
            }
        }
        LaunchedEffect(Unit) { first.focusSoon() }
    }
}

/**
 * O teclado do código por cima do ecrã (Voltar cancela: ver o ecrã). [onPin] devolve false se estiver errado.
 * Depois de muitas tentativas erradas, [waitMs] diz quanto falta: até lá o teclado mostra o tempo e não aceita nada.
 */
@Composable
internal fun PinOverlay(title: String, from: Rect?, motion: PopupMotion, waitMs: () -> Long, onPin: (String) -> Boolean) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    val entry = remember { PinEntry() }
    var error by remember { mutableStateOf<String?>(null) }
    var tries by remember { mutableIntStateOf(0) }
    var wait by remember { mutableLongStateOf(waitMs()) }
    LaunchedEffect(tries) {
        while (wait > 0) {
            delay(wait.coerceAtMost(1000))
            wait = waitMs()
            if (wait == 0L) error = null
        }
    }
    PopupWindow(from, motion, Modifier.width(300.dp), shake = { entry.shake }) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            PinPad(
                title = title,
                message = if (wait > 0) s.pinWait(waitText(wait)) else error,
                waiting = wait > 0,
                entry = entry,
                motion = motion,
                onDone = { pin ->
                    if (onPin(pin)) {
                        entry.right()
                    } else {
                        error = s.wrongPin
                        scope.launch { entry.wrong() }
                        wait = waitMs()
                        tries++
                    }
                },
            )
            Spacer(Modifier.height(14.dp))
            Text(s.forgotPin, style = MaterialTheme.typography.bodySmall, color = GoatColors.TextFaint, textAlign = TextAlign.Center)
        }
    }
}

/** Minutos e segundos, arredondados para cima. */
private fun waitText(ms: Long): String {
    val seconds = (ms + 999) / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}
