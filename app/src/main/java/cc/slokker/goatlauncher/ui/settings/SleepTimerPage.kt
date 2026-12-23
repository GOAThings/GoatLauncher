package cc.slokker.goatlauncher.ui.settings

import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cc.slokker.goatlauncher.data.ButtonAction
import cc.slokker.goatlauncher.data.ButtonMap
import cc.slokker.goatlauncher.data.DeviceSettings
import cc.slokker.goatlauncher.data.SleepAt
import cc.slokker.goatlauncher.data.SleepTimer
import cc.slokker.goatlauncher.data.SystemIntents
import cc.slokker.goatlauncher.ui.LauncherViewModel
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.Strings
import cc.slokker.goatlauncher.ui.common.GlassRow
import cc.slokker.goatlauncher.ui.common.SectionLabel
import cc.slokker.goatlauncher.ui.home.clockText

/** O temporizador na página principal: "Desligado" ou "30 min · Desliga às 23:45". */
internal fun sleepTimerLabel(timer: SleepAt?, clock24h: Boolean, s: Strings): String =
    if (timer == null) s.idleOff else "${s.duration(timer.minutes)} · ${s.sleepsAt(clockText(timer.at, s, clock24h))}"

/** O botão do comando que mexe no temporizador, ou null se nenhum o faz. */
internal val DeviceSettings.sleepTimerButton: ButtonMap? get() = buttons.firstOrNull { it.action == ButtonAction.SLEEP_TIMER }

/** Daqui a quanto tempo a TV se desliga, e o botão do comando que faz o mesmo por cima de qualquer app. */
@Composable
internal fun SleepTimerPage(vm: LauncherViewModel, first: FocusRequester, onButton: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val account by vm.account.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val timer by vm.sleepTimer.collectAsStateWithLifecycle()
    val guard = rememberGuardEnabled()
    PaneList {
        // Só o serviço de acessibilidade desliga a TV: sem ele, esta linha vai ligá-lo e é a única. É a mesma nos dois
        // casos para o foco continuar nela ao voltar de lá.
        item(key = "off") {
            GlassRow(
                title = if (guard) s.idleOff else s.accessibilityOpen,
                subtitle = if (guard) null else s.needsGuard,
                onClick = { if (guard) vm.setSleepTimer(0) else SystemIntents.start(context, SystemIntents.accessibilitySettings()) },
                trailing = { if (guard && timer == null) CheckMark() },
                modifier = Modifier.focusRequester(first),
            )
        }
        if (!guard) return@PaneList
        items(SleepTimer.choices(timer?.minutes), key = { it }) { minutes ->
            val chosen = timer?.takeIf { it.minutes == minutes }
            ChoiceRow(
                title = s.duration(minutes),
                subtitle = chosen?.let { s.sleepTimerHint(clockText(it.at, s, account.clock24h)) },
                selected = chosen != null,
                onClick = { vm.setSleepTimer(minutes) },
            )
        }
        item(key = "remote") { SectionLabel(s.onTheRemote) }
        item(key = "button") {
            val button = device.sleepTimerButton
            val full = button == null && device.buttons.size >= ButtonMap.MAX
            NavRow(
                title = s.sleepTimerButton,
                subtitle = when {
                    button != null -> buttonName(button.keyCode, button.scanCode, s)
                    full -> s.buttonsFull
                    else -> s.sleepTimerButtonHint
                },
                onClick = { if (!full) onButton() },
            )
        }
    }
}
