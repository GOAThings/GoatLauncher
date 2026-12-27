package cc.slokker.goatlauncher.ui.settings

import androidx.compose.runtime.rememberUpdatedState
import cc.slokker.goatlauncher.data.ButtonMap
import cc.slokker.goatlauncher.data.LauncherApp
import cc.slokker.goatlauncher.data.ButtonAction
import android.os.Build
import cc.slokker.goatlauncher.ui.common.SectionLabel
import cc.slokker.goatlauncher.ButtonCapture
import cc.slokker.goatlauncher.ui.Strings
import androidx.compose.ui.input.key.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.key
import androidx.compose.ui.text.style.TextAlign
import cc.slokker.goatlauncher.ui.common.PinEntry
import cc.slokker.goatlauncher.ui.common.PinPad
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.HomeGuardService
import cc.slokker.goatlauncher.data.SystemIntents
import cc.slokker.goatlauncher.ui.LauncherViewModel
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.common.GlassButton
import cc.slokker.goatlauncher.ui.common.GlassRow
import cc.slokker.goatlauncher.ui.common.Toggle
import cc.slokker.goatlauncher.ui.home.LocalFadeSlotActive
import cc.slokker.goatlauncher.ui.theme.GoatColors

/** Com as definições protegidas pelo controlo parental: só o botão que pede o código. */
@Composable
internal fun ProtectedPage(vm: LauncherViewModel, first: FocusRequester) {
    val s = LocalStrings.current
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(s.settingsProtected, style = MaterialTheme.typography.titleMedium)
        Text(s.settingsProtectedHint, style = MaterialTheme.typography.bodyMedium, color = GoatColors.TextDim)
        Spacer(Modifier.height(18.dp))
        GlassButton(s.unlock, onClick = { vm.withSettingsUnlocked { } }, modifier = Modifier.focusRequester(first))
    }
}

/** Escolher uma destas [apps] (ou [none], que dá null): a que abre ao ligar, e a dos filmes. */
@Composable
internal fun AppPickerPage(apps: List<LauncherApp>, first: FocusRequester, current: String?, none: String, onPick: (String?) -> Unit) {
    PaneList {
        item {
            ChoiceRow(title = none, selected = current == null, onClick = { onPick(null) }, modifier = Modifier.focusRequester(first))
        }
        items(apps, key = { it.packageName }) { app ->
            ChoiceRow(title = app.label, selected = current == app.packageName, onClick = { onPick(app.packageName) }, leading = { AppThumb(app) })
        }
    }
}

/**
 * O que um botão do comando faz: nada (tira-o), uma das ações ([ButtonAction]) ou abrir uma app. [current] é o botão
 * como está agora (null se ainda não existe).
 */
@Composable
internal fun ButtonTargetPage(
    vm: LauncherViewModel,
    first: FocusRequester,
    current: ButtonMap?,
    onAction: (ButtonAction) -> Unit,
    onApp: (String?) -> Unit,
) {
    val s = LocalStrings.current
    val apps by vm.allApps.collectAsStateWithLifecycle()
    PaneList {
        item {
            ChoiceRow(title = s.removeButton, selected = current == null, onClick = { onApp(null) }, modifier = Modifier.focusRequester(first))
        }
        items(ButtonAction.available(Build.VERSION.SDK_INT), key = { "action:${it.id}" }) { action ->
            ChoiceRow(title = buttonActionName(action, s), selected = current?.action == action, onClick = { onAction(action) })
        }
        item { SectionLabel(s.apps) }
        items(apps.orEmpty(), key = { it.packageName }) { app ->
            ChoiceRow(
                title = app.label,
                selected = current?.action == null && current?.app == app.packageName,
                onClick = { onApp(app.packageName) },
                leading = { AppThumb(app) },
            )
        }
    }
}

/** O nome de uma ação dos botões, como aparece nas Definições. */
internal fun buttonActionName(action: ButtonAction, s: Strings): String = when (action) {
    ButtonAction.HOME -> s.homeScreen
    ButtonAction.PREVIOUS_APP -> s.previousApp
    ButtonAction.SEARCH -> s.search
    ButtonAction.ANDROID_SETTINGS -> s.androidSettings
    ButtonAction.LAUNCHER_SETTINGS -> s.launcherSettings
    ButtonAction.SLEEP -> s.sleep
    ButtonAction.SLEEP_TIMER -> s.sleepTimer
}

/** Novo código: escreve-se duas vezes. O primeiro liga o controlo parental. */
@Composable
internal fun PinSetupPage(vm: LauncherViewModel, first: FocusRequester, onDone: () -> Unit) {
    val s = LocalStrings.current
    var firstPin by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val entry = remember(attempt) { PinEntry() }
    // Depois de visitada fica construída, invisível (ver BuildThenFade): ao voltar a ela, começa outra vez do princípio.
    val active = LocalFadeSlotActive.current
    LaunchedEffect(active) {
        if (active) return@LaunchedEffect
        firstPin = null
        error = null
        entry.typed = ""
    }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        key(attempt) {
            PinPad(
                modifier = Modifier.focusRequester(first),
                entry = entry,
                title = if (firstPin == null) s.newPin else s.repeatPin,
                message = error,
                onDone = { pin ->
                    val pending = firstPin
                    when {
                        pending == null -> {
                            firstPin = pin
                            error = null
                        }
                        pending == pin -> {
                            vm.setPin(pin)
                            vm.toast(s.pinSaved)
                            onDone()
                        }
                        else -> {
                            firstPin = null
                            error = s.pinMismatch
                        }
                    }
                    attempt++
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(s.forgotPin, style = MaterialTheme.typography.bodySmall, color = GoatColors.TextFaint, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun LockedAppsPage(vm: LauncherViewModel, first: FocusRequester) {
    val s = LocalStrings.current
    val apps by vm.allApps.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val list = apps.orEmpty()
    Column {
        Text(s.lockedAppsHint, style = MaterialTheme.typography.bodySmall, color = GoatColors.TextFaint, modifier = Modifier.padding(start = 12.dp, bottom = 6.dp))
        PaneList {
            items(list, key = { it.packageName }) { app ->
                val locked = app.packageName in device.locked
                GlassRow(
                    title = app.label,
                    onClick = { vm.setLocked(app.packageName, !locked) },
                    leading = { AppThumb(app) },
                    trailing = { Toggle(locked) },
                    modifier = if (app == list.first()) Modifier.focusRequester(first) else Modifier,
                )
            }
        }
    }
}

/** "Botão Netflix" para o da Shield; os outros pelo nome do Android ("Button 12", "Settings", "Guide"…). */
internal fun buttonName(keyCode: Int, scanCode: Int, s: Strings): String =
    if (keyCode == ButtonMap.SHIELD_NETFLIX_KEY && scanCode == ButtonMap.SHIELD_NETFLIX_SCAN) {
        s.buttonNetflix
    } else {
        android.view.KeyEvent.keyCodeToString(keyCode).removePrefix("KEYCODE_").replace('_', ' ')
            .lowercase().replaceFirstChar { it.uppercase() }
    }

/** Os botões do comando com app (até 5), "Adicionar botão" e os sons ao carregar neles. */
@Composable
internal fun ButtonsPage(vm: LauncherViewModel, first: FocusRequester, onEdit: (Pair<Int, Int>) -> Unit, onAdd: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val device by vm.device.collectAsStateWithLifecycle()
    val apps by vm.allApps.collectAsStateWithLifecycle()
    val guard = rememberGuardEnabled()
    PaneList {
        items(device.buttons, key = { "${it.keyCode}:${it.scanCode}" }) { b ->
            NavRow(
                title = buttonName(b.keyCode, b.scanCode, s),
                subtitle = b.action?.let { buttonActionName(it, s) } ?: apps?.firstOrNull { it.packageName == b.app }?.label ?: b.app,
                onClick = { onEdit(b.keyCode to b.scanCode) },
                modifier = if (b == device.buttons.first()) Modifier.focusRequester(first) else Modifier,
            )
        }
        item {
            val full = device.buttons.size >= ButtonMap.MAX
            GlassRow(
                title = if (guard) s.addButton else s.accessibilityOpen,
                subtitle = when {
                    !guard -> s.needsGuard
                    full -> s.buttonsFull
                    else -> null
                },
                onClick = {
                    when {
                        // Só o serviço de acessibilidade vê os botões (e os abre depois): sem ele, vai-se ligá-lo.
                        !guard -> SystemIntents.start(context, SystemIntents.accessibilitySettings())
                        !full -> onAdd()
                    }
                },
                modifier = if (device.buttons.isEmpty()) Modifier.focusRequester(first) else Modifier,
            )
        }
        item {
            val account by vm.account.collectAsStateWithLifecycle()
            ToggleRow(
                title = s.navSounds,
                checked = account.navSounds,
                onToggle = { on -> vm.updateAccount { it.copy(navSounds = on) } },
                subtitle = s.navSoundsHint,
            )
        }
    }
}

/**
 * "Carrega no botão": o HomeGuardService apanha o próximo botão que se possa usar. [onRemove]: a mudar um botão já
 * escolhido, também se pode ficar sem nenhum.
 */
@Composable
internal fun ButtonCapturePage(
    first: FocusRequester,
    onCaptured: (Pair<Int, Int>) -> Unit,
    onCancel: () -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    val s = LocalStrings.current
    val captured by rememberUpdatedState(onCaptured)
    // Só com a página à vista: depois de visitada fica construída, invisível (ver BuildThenFade), e apanhava o botão
    // seguinte; ao voltar a ela, tem de se pôr outra vez à espera.
    val active = LocalFadeSlotActive.current
    DisposableEffect(active) {
        if (active) ButtonCapture.listener = { key, scan -> captured(key to scan) }
        onDispose { if (active) ButtonCapture.listener = null }
    }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(s.pressButton, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(s.pressButtonHint, style = MaterialTheme.typography.bodyMedium, color = GoatColors.TextDim)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassButton(s.cancel, onClick = onCancel, modifier = Modifier.focusRequester(first))
            if (onRemove != null) GlassButton(s.removeButton, onClick = onRemove)
        }
    }
}
