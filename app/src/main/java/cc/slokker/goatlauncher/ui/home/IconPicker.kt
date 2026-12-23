package cc.slokker.goatlauncher.ui.home

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.IntentCompat
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.data.CustomIcons
import cc.slokker.goatlauncher.data.IconPack
import cc.slokker.goatlauncher.data.LauncherApp
import cc.slokker.goatlauncher.data.PackIcons
import cc.slokker.goatlauncher.ui.LauncherViewModel
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.common.GlassButton
import cc.slokker.goatlauncher.ui.common.GlassRow
import cc.slokker.goatlauncher.ui.common.GoatIcons
import cc.slokker.goatlauncher.ui.common.ImageBrowser
import cc.slokker.goatlauncher.ui.common.SectionLabel
import cc.slokker.goatlauncher.ui.common.TvTextField
import cc.slokker.goatlauncher.ui.common.focusSoon
import cc.slokker.goatlauncher.ui.common.glass
import cc.slokker.goatlauncher.ui.common.leftGoesBack
import cc.slokker.goatlauncher.ui.common.onBackKey
import cc.slokker.goatlauncher.ui.common.parentFolder
import cc.slokker.goatlauncher.ui.theme.GoatColors
import cc.slokker.goatlauncher.ui.theme.GoatShapes
import cc.slokker.goatlauncher.ui.theme.TvSafePadding
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import cc.slokker.goatlauncher.ui.common.PopupBackdrop
import cc.slokker.goatlauncher.ui.common.popupGlass
import cc.slokker.goatlauncher.ui.common.LocalSlidingFocus
import cc.slokker.goatlauncher.ui.common.SlidingFocus
import cc.slokker.goatlauncher.ui.common.slidingFocusHost
import cc.slokker.goatlauncher.ui.settings.Group
import cc.slokker.goatlauncher.ui.settings.IconTile
import cc.slokker.goatlauncher.ui.settings.ImageTile
import cc.slokker.goatlauncher.ui.settings.NavRow
import cc.slokker.goatlauncher.ui.common.fadeEdges
import java.io.File

private sealed interface PickerPage {
    data object Sources : PickerPage
    data class Pack(val pack: IconPack) : PickerPage
    data class Files(val dir: File?) : PickerPage
}

/**
 * Escolher o ícone de uma app, como no Projectivy: de um icon pack instalado (grelha com filtro, ou o seletor
 * do próprio pack), de uma imagem da box (pastas, discos USB ou de rede) ou do gestor de ficheiros do sistema.
 */
@Composable
fun IconPicker(app: LauncherApp, current: String?, vm: LauncherViewModel, onDone: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val pkg = app.packageName
    var page by remember { mutableStateOf<PickerPage>(PickerPage.Sources) }
    val first = remember { FocusRequester() }
    val packs = remember { vm.icons.iconPacks() }
    val canBrowseSystem = remember {
        Intent(Intent.ACTION_GET_CONTENT).setType("image/*").resolveActivity(context.packageManager) != null
    }

    val systemPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            vm.setIconFromImage(pkg, uri)
            onDone()
        }
    }
    // O seletor do próprio pack devolve um Bitmap ("icon") ou o recurso escolhido (ShortcutIconResource).
    val packPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode != Activity.RESULT_OK || data == null) return@rememberLauncherForActivityResult
        val resource = IntentCompat.getParcelableExtra(data, Intent.EXTRA_SHORTCUT_ICON_RESOURCE, Intent.ShortcutIconResource::class.java)
        val bitmap = IntentCompat.getParcelableExtra(data, "icon", Bitmap::class.java)
        when {
            resource?.resourceName != null ->
                vm.setCustomIcon(pkg, CustomIcons.PACK + resource.packageName + "/" + resource.resourceName.substringAfterLast('/'))
            bitmap != null -> vm.setIconFromBitmap(pkg, bitmap)
            else -> return@rememberLauncherForActivityResult
        }
        onDone()
    }

    LaunchedEffect(page) { if (page !is PickerPage.Files) first.focusSoon() }

    fun back() {
        when (val p = page) {
            PickerPage.Sources -> onDone()
            is PickerPage.Pack -> page = PickerPage.Sources
            is PickerPage.Files -> page = if (p.dir == null) PickerPage.Sources else PickerPage.Files(parentFolder(p.dir))
        }
    }

    // Uma janela com o vidro de todas as outras (ver popupGlass): o ícone de agora ao lado do título, as linhas em
    // cartões com o ícone num quadrado, um só destaque que desliza de linha em linha e as pontas da lista a desvanecer.
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PopupBackdrop(
            Modifier
                .padding(TvSafePadding)
                .onBackKey {
                    back()
                    true
                },
        ) {
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .width(400.dp)
                        // Só tão alto como as linhas; a grelha do pack e as pastas usam a altura toda.
                        .then(if (page == PickerPage.Sources) Modifier else Modifier.fillMaxHeight())
                        .popupGlass()
                        // Nas subpáginas (pack, pastas) ← também volta, como nas Definições.
                        .leftGoesBack(enabled = page != PickerPage.Sources) { back() }
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                ) {
                    if (page == PickerPage.Sources) {
                        Row(
                            Modifier.padding(start = 12.dp, bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconPreview(app, current, vm, Modifier.width(80.dp))
                            Column {
                                Text(s.changeIcon, style = MaterialTheme.typography.headlineSmall)
                                Text(app.label, style = MaterialTheme.typography.titleMedium, color = GoatColors.TextDim)
                            }
                        }
                    } else {
                        Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(GoatIcons.ChevronLeft, contentDescription = null, tint = GoatColors.TextFaint, modifier = Modifier.size(16.dp))
                            Text(s.changeIcon, style = MaterialTheme.typography.labelLarge, color = GoatColors.TextFaint)
                        }
                        Text(
                            if (page is PickerPage.Pack) (page as PickerPage.Pack).pack.label else s.boxImages,
                            style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
                        )
                    }
                val sliding = remember { SlidingFocus() }
                CompositionLocalProvider(LocalSlidingFocus provides sliding) {
                    Box(Modifier.weight(1f, fill = page != PickerPage.Sources).fillMaxWidth().slidingFocusHost(sliding)) {
                        when (val p = page) {
                            PickerPage.Sources -> SourcesList(
                                app = app,
                                current = current,
                                packs = packs,
                                canBrowseSystem = canBrowseSystem,
                                first = first,
                                onPick = {
                                    vm.setCustomIcon(pkg, it)
                                    onDone()
                                },
                                onPack = { page = PickerPage.Pack(it) },
                                onFiles = { page = PickerPage.Files(null) },
                                onFileManager = { systemPicker.launch("image/*") },
                            )
                    is PickerPage.Pack -> PackGrid(
                        pack = p.pack,
                        forPackage = pkg,
                        label = app.label,
                        vm = vm,
                        first = first,
                        onPick = {
                            vm.setCustomIcon(pkg, it)
                            onDone()
                        },
                        onOpenPack = {
                            runCatching { packPicker.launch(Intent(CustomIcons.ACTION_PICK_ICON).setPackage(p.pack.packageName)) }
                        },
                    )
                    is PickerPage.Files -> ImageBrowser(
                        dir = p.dir,
                        onDir = { page = PickerPage.Files(it) },
                        onPick = {
                            vm.setIconFromImage(pkg, it)
                            onDone()
                        },
                        first = first,
                    )
                        }
                    }
                }
                }
        }
    }
}

/** O ícone de agora, como no ecrã inicial: o escolhido, ou o banner (ou o ícone) da app. */
@Composable
private fun IconPreview(app: LauncherApp, current: String?, vm: LauncherViewModel, modifier: Modifier = Modifier) {
    val custom by produceState<ImageBitmap?>(null, current, app) { value = current?.let { vm.icons.load(it) } }
    Box(
        modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(GoatShapes.Control).background(app.color),
        contentAlignment = Alignment.Center,
    ) {
        val image = custom
        when {
            image != null -> CustomIconImage(image, background = app.color)
            app.banner != null -> Image(app.banner, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            app.icon != null -> Image(app.icon, null, modifier = Modifier.size(64.dp))
        }
    }
}

/**
 * De onde vem o ícone, em cartões como nas Definições: o da própria app (em vez do banner, ex.: o banner ficou com o
 * logo antigo) e as imagens; depois os icon packs; no fim, voltar ao original.
 */
@Composable
private fun SourcesList(
    app: LauncherApp,
    current: String?,
    packs: List<IconPack>,
    canBrowseSystem: Boolean,
    first: FocusRequester,
    onPick: (String?) -> Unit,
    onPack: (IconPack) -> Unit,
    onFiles: () -> Unit,
    onFileManager: () -> Unit,
) {
    val s = LocalStrings.current
    val ownIcon = CustomIcons.appIcon(app.packageName)
    val showOwn = current != ownIcon
    val list = rememberLazyListState()
    LazyColumn(modifier = Modifier.fadeEdges(list), state = list, contentPadding = PaddingValues(vertical = 4.dp)) {
        item(key = "images") {
            Group {
                if (showOwn) {
                    GlassRow(
                        title = s.useAppIcon,
                        subtitle = s.useAppIconHint,
                        leading = { app.smallIcon?.let { ImageTile(it) } ?: IconTile(GoatIcons.Image) },
                        onClick = { onPick(ownIcon) },
                        modifier = Modifier.focusRequester(first),
                    )
                }
                NavRow(
                    title = s.boxImages,
                    leading = { IconTile(GoatIcons.Folder) },
                    onClick = onFiles,
                    modifier = if (showOwn) Modifier else Modifier.focusRequester(first),
                )
                if (canBrowseSystem) {
                    GlassRow(title = s.fileManager, leading = { IconTile(GoatIcons.Image) }, onClick = onFileManager)
                }
            }
        }
        if (packs.isNotEmpty()) {
            item(key = "packs-label") { SectionLabel(s.iconPack) }
            item(key = "packs") {
                Group {
                    packs.forEach { pack ->
                        NavRow(title = pack.label, leading = { IconTile(GoatIcons.Palette) }, onClick = { onPack(pack) })
                    }
                }
            }
        }
        if (current != null) {
            item(key = "restore") {
                Column(Modifier.padding(top = 16.dp)) {
                    Group {
                        GlassRow(title = s.restoreIcon, leading = { IconTile(GoatIcons.Restore) }, onClick = { onPick(null) })
                    }
                }
            }
        }
    }
}

/** Os ícones de um pack: primeiro os feitos para a app, depois todos; o filtro procura pelo nome do ícone. */
@Composable
private fun PackGrid(
    pack: IconPack,
    forPackage: String,
    label: String,
    vm: LauncherViewModel,
    first: FocusRequester,
    onPick: (String) -> Unit,
    onOpenPack: () -> Unit,
) {
    val s = LocalStrings.current
    val icons by produceState<PackIcons?>(null, pack) { value = vm.icons.packIcons(pack.packageName, forPackage, label) }
    var filter by remember { mutableStateOf("") }
    val hasIcons = icons?.all?.isNotEmpty() == true
    // O foco vai para o primeiro ícone quando a lista chega (sem ícones, para o botão do pack).
    LaunchedEffect(icons != null) { if (icons != null) first.focusSoon() }

    Column {
        Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            TvTextField(filter, { filter = it }, s.filterHint, Modifier.weight(1f), keepLeft = true)
            GlassButton(
                s.openIconPack,
                onClick = onOpenPack,
                modifier = if (icons != null && !hasIcons) Modifier.focusRequester(first) else Modifier,
            )
        }
        Spacer(Modifier.height(10.dp))
        val list = icons
        if (list == null) {
            Text(s.loading, color = GoatColors.TextFaint, modifier = Modifier.padding(12.dp))
            return@Column
        }
        val query = filter.trim().lowercase().replace(' ', '_')
        val sections: List<Pair<String, List<String>>> = if (query.isEmpty()) {
            listOf(s.suggested to list.suggested, s.allIcons to (list.all - list.suggested.toSet()))
        } else {
            listOf(s.allIcons to list.all.filter { it.lowercase().contains(query) })
        }.filter { it.second.isNotEmpty() }
        if (sections.isEmpty()) {
            Text(s.noIcons, color = GoatColors.TextFaint, modifier = Modifier.padding(12.dp))
            return@Column
        }
        val grid = rememberLazyGridState()
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier.fadeEdges(grid),
            state = grid,
            contentPadding = PaddingValues(8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            sections.forEachIndexed { si, (title, names) ->
                item(key = "h-$title", span = { GridItemSpan(maxLineSpan) }) { SectionLabel(title) }
                itemsIndexed(names, key = { _, name -> "$si-$name" }) { i, name ->
                    val spec = CustomIcons.PACK + pack.packageName + "/" + name
                    PackIconCell(
                        spec = spec,
                        vm = vm,
                        onClick = { onPick(spec) },
                        modifier = if (si == 0 && i == 0) Modifier.focusRequester(first) else Modifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun PackIconCell(spec: String, vm: LauncherViewModel, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val image by produceState<ImageBitmap?>(null, spec) { value = vm.icons.load(spec) }
    val shape = GoatShapes.Control
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        // O crescer é de desenho (ver drawnScale): o do Surface fazia a grelha saltar ao andar entre ícones.
        modifier = modifier.drawnScale(if (focused) 1.1f else 1f).fillMaxWidth().aspectRatio(16f / 9f).onFocusChanged { focused = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0x1FFFFFFF),
            focusedContainerColor = Color(0x33FFFFFF),
            pressedContainerColor = Color(0x33FFFFFF),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(3.dp, Color.White), inset = 0.dp, shape = shape)),
    ) {
        image?.let { CustomIconImage(it, background = Color.Transparent) }
    }
}

/**
 * O véu do painel: o fundo desfocado fica como no painel das Definições, que é branco a 14% por cima do fundo
 * escurecido pelo véu delas (preto a 60%). Numa só cor: 34% do fundo e 14% de branco.
 */
