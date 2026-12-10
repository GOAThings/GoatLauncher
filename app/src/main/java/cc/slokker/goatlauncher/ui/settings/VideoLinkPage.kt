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
import cc.slokker.goatlauncher.data.VideoWallpapers
import cc.slokker.goatlauncher.ui.LauncherViewModel
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.common.GlassRow
import cc.slokker.goatlauncher.ui.common.TvTextField
import cc.slokker.goatlauncher.ui.theme.GoatColors

/**
 * Um vídeo de um endereço (escrito ou colado no teclado da TV, ou pela app Google TV do telemóvel). Esta TV descarrega-o
 * logo e só então ele passa a fundo (um endereço que não dá um vídeo não estraga o fundo que estava). Na conta fica só
 * o endereço: as outras TVs descarregam-no para si (ver VideoCache.link); o servidor nunca recebe vídeos.
 */
@Composable
internal fun VideoLinkPage(vm: LauncherViewModel, first: FocusRequester, onDone: () -> Unit) {
    val s = LocalStrings.current
    val account by vm.account.collectAsStateWithLifecycle()
    val current = account.wallpaper.value.takeIf { account.wallpaper.isVideo && VideoWallpapers.isLink(it) }.orEmpty()
    var text by remember { mutableStateOf(current) }
    var status by remember { mutableStateOf(LinkStatus.Idle) }
    fun use() {
        if (status == LinkStatus.Busy) return
        val link = VideoWallpapers.cleanLink(text)
        if (link == null) {
            status = LinkStatus.Bad
            return
        }
        status = LinkStatus.Busy
        vm.setWallpaperVideoLink(link) { ok ->
            status = if (ok) LinkStatus.Idle else LinkStatus.Failed
            if (ok) onDone()
        }
    }
    LazyColumn(state = rememberPaneListState(), contentPadding = PaddingValues(vertical = 4.dp)) {
        item {
            Text(s.videoLinkAbout, style = MaterialTheme.typography.bodySmall, color = GoatColors.TextFaint, modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp))
        }
        item {
            TvTextField(
                text,
                {
                    text = it.take(2000)
                    if (status != LinkStatus.Busy) status = LinkStatus.Idle
                },
                s.videoLinkField,
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp).focusRequester(first),
                onDone = ::use,
                keepLeft = true,
                url = true,
            )
        }
        val message = when (status) {
            LinkStatus.Idle -> null
            LinkStatus.Busy -> s.videoDownloading
            LinkStatus.Bad -> s.videoLinkBad
            LinkStatus.Failed -> s.videoLinkFailed
        }
        if (message != null) {
            item {
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (status == LinkStatus.Busy) GoatColors.TextDim else GoatColors.Error,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 4.dp),
                )
            }
        }
        item { GlassRow(title = s.videoLinkUse, onClick = ::use) }
    }
}

private enum class LinkStatus { Idle, Busy, Bad, Failed }
