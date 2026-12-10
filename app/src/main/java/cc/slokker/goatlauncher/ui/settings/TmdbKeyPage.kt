package cc.slokker.goatlauncher.ui.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.data.OnlineWallpapers.KeyCheck
import cc.slokker.goatlauncher.data.TmdbFeed
import cc.slokker.goatlauncher.ui.LauncherViewModel
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.common.GlassRow
import cc.slokker.goatlauncher.ui.common.TvTextField
import cc.slokker.goatlauncher.ui.theme.GoatColors

/**
 * A chave da API do TMDB do utilizador, para o fundo "Filmes da semana". Experimenta-se antes de se guardar (uma que
 * não serve não muda nada); depois vai para a conta cifrada (ver SecretBox) e as outras TVs usam-na também. Depois
 * de guardada, o campo esvazia-se: a chave nunca volta a aparecer inteira (as definições mostram só o fim, ver
 * SecretText.hint). Uma que não serviu fica no campo, para se corrigir.
 */
@Composable
internal fun TmdbKeyPage(vm: LauncherViewModel, first: FocusRequester, onDone: () -> Unit) {
    val s = LocalStrings.current
    val account by vm.account.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<KeyStatus>(KeyStatus.Idle) }
    fun use() {
        if (status == KeyStatus.Busy) return
        val key = TmdbFeed.cleanKey(text)
        if (key.isEmpty() || key.any(Char::isWhitespace)) {
            status = KeyStatus.Bad
            return
        }
        status = KeyStatus.Busy
        vm.setTmdbKey(key) { result ->
            status = when (result) {
                KeyCheck.OK -> KeyStatus.Idle
                KeyCheck.BAD_KEY -> KeyStatus.Bad
                KeyCheck.NO_NETWORK -> KeyStatus.Failed
            }
            // A página fica construída depois de se sair dela (ver PANE_KEEP): sem isto, a chave inteira voltava a
            // aparecer na visita seguinte.
            if (result == KeyCheck.OK) {
                text = ""
                onDone()
            }
        }
    }
    LazyColumn(state = rememberPaneListState(), contentPadding = PaddingValues(vertical = 4.dp)) {
        item {
            Text(s.tmdbKeyAbout, style = MaterialTheme.typography.bodySmall, color = GoatColors.TextFaint, modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp))
        }
        item {
            TvTextField(
                text,
                {
                    text = it.take(1000)
                    if (status != KeyStatus.Busy) status = KeyStatus.Idle
                },
                if (account.tmdbKey != null) s.tmdbKeyFieldReplace else s.tmdbKeyField,
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).focusRequester(first),
                onDone = ::use,
                keepLeft = true,
                // Sem correção automática nem sugestões (o teclado de endereços).
                url = true,
            )
        }
        val message = when (status) {
            KeyStatus.Idle -> null
            KeyStatus.Busy -> s.tmdbKeyChecking
            KeyStatus.Bad -> s.tmdbKeyBad
            KeyStatus.Failed -> s.tmdbKeyFailed
        }
        if (message != null) {
            item {
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status == KeyStatus.Busy) GoatColors.TextDim else GoatColors.Error,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 4.dp),
                )
            }
        }
        item { GlassRow(title = s.tmdbKeyUse, onClick = ::use) }
        if (account.tmdbKey != null) {
            item {
                GlassRow(title = s.tmdbKeyRemove, onClick = {
                    vm.removeTmdbKey()
                    onDone()
                })
            }
        }
    }
}

private enum class KeyStatus { Idle, Busy, Bad, Failed }
