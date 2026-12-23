package cc.slokker.goatlauncher.ui.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.data.ReleaseNotes
import cc.slokker.goatlauncher.ui.LauncherViewModel
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.common.SectionLabel
import cc.slokker.goatlauncher.ui.common.fadeEdges
import cc.slokker.goatlauncher.ui.theme.GoatColors
import cc.slokker.goatlauncher.ui.theme.GoatShapes
import kotlinx.coroutines.launch

/**
 * O que traz a versão nova por instalar (instala-se na linha dela, ao lado). Só se lê: o foco só cá entra quando as
 * novidades não cabem, para as poder descer com ↓.
 */
@Composable
internal fun NewVersionPage(vm: LauncherViewModel, first: FocusRequester) {
    val s = LocalStrings.current
    val release by vm.newVersion.collectAsStateWithLifecycle()
    val highlights = remember(release) { release?.let { ReleaseNotes.highlights(it.notes) }.orEmpty() }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    // Antes de a coluna se medir, o fim é o maior número que há.
    val overflows = scroll.maxValue in 1 until Int.MAX_VALUE
    var focused by remember { mutableStateOf(false) }
    val reader = Modifier
        .focusRequester(first)
        .onFocusChanged { focused = it.isFocused }
        .onKeyEvent { e ->
            val step = when (e.key) {
                Key.DirectionDown -> 1
                Key.DirectionUp -> -1
                else -> return@onKeyEvent false
            }
            if (e.type == KeyEventType.KeyDown) scope.launch { scroll.animateScrollBy(step * scroll.viewportSize * 0.4f) }
            true
        }
        .focusable()
        .then(if (focused) Modifier.border(2.dp, Color.White, GoatShapes.Control) else Modifier)
    Column(Modifier.fillMaxSize().then(if (overflows) reader else Modifier).fadeEdges(scroll).verticalScroll(scroll).padding(top = 4.dp, bottom = 12.dp)) {
        if (highlights.isNotEmpty()) SectionLabel(s.whatsNew)
        for (item in highlights) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 7.dp)) {
                item.title?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
                Text(
                    item.text,
                    style = if (item.title != null) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                    color = GoatColors.TextDim,
                )
            }
        }
    }
}
