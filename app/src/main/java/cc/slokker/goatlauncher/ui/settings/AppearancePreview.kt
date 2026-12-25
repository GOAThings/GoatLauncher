package cc.slokker.goatlauncher.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.data.AccountSettings
import cc.slokker.goatlauncher.data.LauncherApp
import cc.slokker.goatlauncher.data.WatchNextRows
import cc.slokker.goatlauncher.data.WeatherNow
import cc.slokker.goatlauncher.ui.LauncherViewModel
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.home.BannerImage
import cc.slokker.goatlauncher.ui.home.ClockPill
import cc.slokker.goatlauncher.ui.home.ContinueSection
import cc.slokker.goatlauncher.ui.home.Dock
import cc.slokker.goatlauncher.ui.home.DockGlass
import cc.slokker.goatlauncher.ui.home.DockLook
import cc.slokker.goatlauncher.ui.home.FavoritesColumn
import cc.slokker.goatlauncher.ui.home.FavoritesRow
import cc.slokker.goatlauncher.ui.home.ClosedFilmLogo
import cc.slokker.goatlauncher.ui.home.FavoriteCount
import cc.slokker.goatlauncher.ui.home.FilmPlace
import cc.slokker.goatlauncher.ui.home.FilmScrims
import cc.slokker.goatlauncher.ui.home.FilmSlots
import cc.slokker.goatlauncher.ui.home.FilmStage
import cc.slokker.goatlauncher.ui.home.FocusDim
import cc.slokker.goatlauncher.ui.home.FocusScale
import cc.slokker.goatlauncher.ui.home.FocusStyle
import cc.slokker.goatlauncher.ui.home.FullTv
import cc.slokker.goatlauncher.ui.home.GlassCopies
import cc.slokker.goatlauncher.ui.home.HeroBackdropImage
import cc.slokker.goatlauncher.ui.home.HomeBody
import cc.slokker.goatlauncher.ui.home.HomeMetrics
import cc.slokker.goatlauncher.ui.home.HomeScrims
import cc.slokker.goatlauncher.ui.home.HomeShapes
import cc.slokker.goatlauncher.ui.home.HomeStyle
import cc.slokker.goatlauncher.ui.home.LocalFocusDim
import cc.slokker.goatlauncher.ui.home.LocalFocusScale
import cc.slokker.goatlauncher.ui.home.LocalFocusStyle
import cc.slokker.goatlauncher.ui.home.LocalIconBackground
import cc.slokker.goatlauncher.ui.home.LocalScreenPlace
import cc.slokker.goatlauncher.ui.home.LocalHomeShapes
import cc.slokker.goatlauncher.ui.home.LocalAccent
import cc.slokker.goatlauncher.ui.home.accentOf
import cc.slokker.goatlauncher.ui.home.rememberWallpaperAccent
import cc.slokker.goatlauncher.ui.home.MoveHintText
import cc.slokker.goatlauncher.ui.home.ScreenPlace
import cc.slokker.goatlauncher.ui.home.SectionActions
import cc.slokker.goatlauncher.ui.home.TabLabel
import cc.slokker.goatlauncher.ui.home.TopClock
import cc.slokker.goatlauncher.ui.home.TopBigClock
import cc.slokker.goatlauncher.ui.home.TopGreeting
import cc.slokker.goatlauncher.ui.home.WallpaperView
import cc.slokker.goatlauncher.ui.home.focusEffect
import cc.slokker.goatlauncher.ui.home.isSeeThrough
import cc.slokker.goatlauncher.ui.home.rememberGlassCopies
import cc.slokker.goatlauncher.ui.home.rememberHeroBackdrop
import cc.slokker.goatlauncher.ui.home.wallpaperImage
import cc.slokker.goatlauncher.ui.theme.BarPadding
import cc.slokker.goatlauncher.ui.theme.GoatColors
import cc.slokker.goatlauncher.ui.theme.GoatShapes
import cc.slokker.goatlauncher.ui.theme.TvSafePadding
import kotlin.math.roundToInt

/** O tamanho do ecrã da TV em dp: a pré-visualização desenha-se a este tamanho e é reduzida. */
private val ScreenWidth = 960.dp
private val ScreenHeight = 540.dp

/**
 * A pré-visualização da página Aparência: o ecrã inicial em ponto pequeno, com o fundo, as apps e o
 * "Continuar a ver" verdadeiros, na disposição e com o efeito de foco escolhidos. O corpo é o do ecrã inicial
 * (HomeBody, ContinueSection, o fundo do destaque e os véus): só os banners são desenhados à parte, com o primeiro
 * favorito com "Continuar a ver" como se tivesse o foco. Só se vê: nada aqui recebe o foco.
 */
@Composable
fun AppearancePreview(vm: LauncherViewModel, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val account by vm.account.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    val watchNext by vm.watchNext.collectAsStateWithLifecycle()
    val wallpaperImage by vm.wallpaperImage.collectAsStateWithLifecycle()
    val weather by vm.weather.collectAsStateWithLifecycle()

    val style = HomeStyle.of(account)
    // Com os filmes da semana no fundo vê-se o filme, e não há "Continuar a ver".
    val full = style == HomeStyle.FullAppleTv
    val films = account.showsMovies
    val favorites = apps.orEmpty().take(FavoriteCount)
    val focusApp = favorites.firstOrNull { !films && !watchNext[it.packageName].isNullOrEmpty() } ?: favorites.firstOrNull()
    // Uma só lista para todas as apps: a app do destaque é a do primeiro conteúdo, não a que tem o foco.
    val oneList = style == HomeStyle.AllApps
    val byPackage = remember(apps) { apps.orEmpty().associateBy { it.packageName } }
    val items = remember(account.continueShown, oneList, focusApp, watchNext, byPackage) {
        when {
            !account.continueShown -> emptyList()
            oneList -> WatchNextRows.ofAllApps(watchNext, byPackage.keys)
            else -> focusApp?.let { watchNext[it.packageName] }.orEmpty()
        }
    }
    val sectionApp = if (oneList) items.firstOrNull()?.let { byPackage[it.packageName] } else focusApp
    // Como no ecrã inicial: o primeiro conteúdo enche o fundo no destaque e nas apps ao lado, se tiver a forma do ecrã.
    val heroItem = items.firstOrNull()?.takeIf { style.heroBackdrop }
    val backdrop = rememberHeroBackdrop(heroItem)
    val focusStyle = remember(account) { FocusStyle.of(account) }
    val shape = GoatShapes.Panel
    val look = remember(account) { DockLook.of(account, night = false) }
    // O vidro da doca: o do dia, como o resto da pré-visualização.
    val glass = if (style.isAppleTv) rememberGlassCopies(wallpaperImage(LocalContext.current, account.wallpaper, wallpaperImage), look) else null
    val film = remember { FilmStage() }
    val week = vm.films.collectAsStateWithLifecycle().value
    val shown = wallpaperImage
    SideEffect {
        film.films = week
        film.onScreen = shown
    }

    Box(
        modifier
            .aspectRatio(16f / 9f)
            .shadow(18.dp, shape)
            .clip(shape)
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            // Os cartões do "Continuar a ver" são os do ecrã inicial (focáveis): o foco não entra aqui.
            .focusProperties { onEnter = { cancelFocusChange() } }
            .focusGroup(),
    ) {
        VirtualScreen {
            WallpaperView(account.wallpaper, wallpaperImage, blur = account.wallpaperBlur)
            // "Escurecer o fundo", como no ecrã inicial (o modo noite fica de fora: a pré-visualização mostra o dia).
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = AccountSettings.dimAlpha(account.wallpaperDim))))
            HeroBackdropImage(backdrop, visible = backdrop.fullBleed)
            HomeScrims(
                side = { if (heroItem != null || (films && !full)) 1f else 0f },
                columnDim = { if (style == HomeStyle.SideColumn && backdrop.fullBleed) 1f else 0f },
                appsDim = { 0f },
            )
            if (films && full) FilmScrims(film)
            CompositionLocalProvider(
                LocalFocusStyle provides focusStyle,
                LocalIconBackground provides account.iconBackground,
                LocalFocusDim provides remember { FocusDim() },
                LocalFocusScale provides if (full) FullTv.FOCUS_SCALE else FocusScale,
                LocalHomeShapes provides HomeShapes.of(account.cardCorners),
                LocalAccent provides accentOf(account.focusColor, rememberWallpaperAccent(account.wallpaper, wallpaperImage)),
            ) {
                Column(Modifier.fillMaxSize().padding(TvSafePadding)) {
                    if (full && glass != null) {
                        PreviewClockPill(account, glass)
                    } else {
                        PreviewTopBar(account, weather?.takeIf { account.showWeather }, showApps = style.hasAppsTab)
                    }
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        @Composable
                        fun tiles(width: Dp = HomeMetrics.TileWidth, label: Boolean = account.showAppName, shown: List<LauncherApp> = favorites) {
                            shown.forEach { app ->
                                PreviewTile(vm, app, device.icons[app.packageName], focused = app == focusApp, showLabel = label, width = width)
                            }
                        }
                        HomeBody(
                            style = style,
                            section = { m ->
                                ContinueSection(
                                    style, sectionApp, items,
                                    index = 0,
                                    showLogo = !backdrop.fullBleed,
                                    actions = SectionActions.None,
                                    modifier = m,
                                    appNames = remember(byPackage) { byPackage.mapValues { it.value.label } },
                                )
                            },
                            favorites = {
                                @Composable
                                fun dock(width: Dp, content: @Composable () -> Unit) {
                                    val shape = LocalHomeShapes.current.dock
                                    Dock(glass = { m -> glass?.let { DockGlass(it, shape, m) } }, width = width) { FavoritesRow(width = width) { content() } }
                                }
                                when (style) {
                                    HomeStyle.AppleTv -> dock(HomeMetrics.TilesRowWidth) { tiles() }
                                    HomeStyle.FullAppleTv -> dock(FullTv.RowWidth) { tiles(width = FullTv.TileWidth, label = false) }
                                    HomeStyle.SideColumn -> FavoritesColumn { tiles(width = HomeMetrics.ColumnTileWidth, label = false) }
                                    HomeStyle.CardRow, HomeStyle.Shelf, HomeStyle.Spotlight, HomeStyle.Carousel, HomeStyle.AllApps -> FavoritesRow { tiles() }
                                }
                            },
                            // A ajuda "Mantém OK para reordenar" já se apagou no ecrã inicial: só o lugar dela.
                            moveHint = { m -> MoveHintText(s.holdToRearrange, alpha = { 0f }, m) },
                            film = if (!films) null else remember(film, style) {
                                FilmSlots(
                                    hint = {},
                                    layer = { film.current?.let { ClosedFilmLogo(it, FilmPlace.of(style)) } },
                                    opened = { 0f },
                                )
                            },
                            // As outras apps, a espreitar no fundo do ecrã.
                            below = {
                                if (full) {
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                                        val columns = account.appsColumns
                                        FavoritesRow(width = FullTv.RowWidth) {
                                            tiles(
                                                width = (FullTv.RowWidth - HomeMetrics.TileGap * (columns - 1)) / columns,
                                                label = false, shown = apps.orEmpty().drop(FavoriteCount).take(columns),
                                            )
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Desenha [content] ao tamanho do ecrã da TV e reduz tudo à largura que houver. */
@Composable
private fun VirtualScreen(content: @Composable BoxScope.() -> Unit) {
    // O vidro da doca mede-se por este ecrã, e não pelo da TV.
    val place = remember { ScreenPlace() }
    CompositionLocalProvider(LocalScreenPlace provides place) {
        Box(
            Modifier.layout { measurable, constraints ->
                val w = ScreenWidth.roundToPx()
                val h = ScreenHeight.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(w, h))
                val scale = constraints.maxWidth.toFloat() / w
                layout(constraints.maxWidth, (h * scale).roundToInt()) {
                    placeable.placeWithLayer(0, 0) {
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
                }
            }.onPlaced { place.coordinates = it },
            content = content,
        )
    }
}

/** As horas e a roda do tema Apple TV. */
@Composable
private fun PreviewClockPill(account: AccountSettings, glass: GlassCopies) {
    Box(Modifier.fillMaxWidth().height(48.dp)) {
        ClockPill(
            clock24h = account.clock24h, sleepsAt = null, newVersion = false,
            glass = { DockGlass(glass, CircleShape, it) },
            modifier = Modifier.align(Alignment.TopEnd).offset(x = 48.dp - FullTv.PillEnd, y = FullTv.PillTop - 27.dp),
        )
    }
}

/** A barra de cima: saudação, separadores (sem Apps na Apple TV, o Início aberto) e as horas. */
@Composable
private fun PreviewTopBar(account: AccountSettings, weather: WeatherNow?, showApps: Boolean) {
    val s = LocalStrings.current
    Box(Modifier.fillMaxWidth().height(48.dp)) {
        if (account.clockStyle == AccountSettings.CLOCK_LARGE) {
            TopBigClock(account.clock24h, account.showGreeting, weather, Modifier.align(Alignment.CenterStart))
        } else {
            TopGreeting(account.showGreeting, weather, Modifier.align(Alignment.CenterStart))
        }
        // Como a barra verdadeira: Início e Apps (só na disposição Android); na Apple TV não há separadores.
        if (showApps) {
            Row(
                Modifier.align(Alignment.Center).background(GoatColors.ControlFill, LocalHomeShapes.current.tabs).padding(BarPadding),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                listOf(s.tabHome, s.tabApps).forEachIndexed { i, label ->
                    val fill = if (i == 0) LocalAccent.current.color?.copy(alpha = 0.45f) ?: Color.White.copy(alpha = 0.2f) else Color.Transparent
                    Box(Modifier.background(fill, RoundedCornerShape(LocalHomeShapes.current.tab))) {
                        TabLabel(label, onPill = i == 0, barFocused = false, selected = i == 0)
                    }
                }
            }
        }
        if (account.clockStyle != AccountSettings.CLOCK_LARGE) {
            TopClock(account.clock24h, Modifier.align(Alignment.CenterEnd), seconds = account.clockStyle == AccountSettings.CLOCK_SECONDS)
        }
    }
}

/** Um favorito, como no ecrã inicial; o que tem foco aparece aumentado e com o efeito de foco. */
@Composable
private fun PreviewTile(vm: LauncherViewModel, app: LauncherApp, iconSpec: String?, focused: Boolean, showLabel: Boolean, width: Dp) {
    // O ícone escolhido carrega como no ecrã inicial (até lá, só a cor da app).
    val custom by produceState(iconSpec?.let { vm.icons.cached(it) }, iconSpec, app) { value = iconSpec?.let { vm.icons.load(it) } }
    val focusScale = LocalFocusScale.current
    Column(Modifier.width(width), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(width, width * 9 / 16)
                .graphicsLayer {
                    if (focused) {
                        scaleX = focusScale
                        scaleY = focusScale
                    }
                }
                .focusEffect(focused, app.color)
                .clip(RoundedCornerShape(LocalHomeShapes.current.tile))
                .background(if (isSeeThrough(custom)) Color.Transparent else app.color),
        ) {
            BannerImage(app, custom, customPending = iconSpec != null && custom == null)
        }
        if (showLabel) {
            Text(
                app.label,
                Modifier.padding(top = 10.dp),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal),
                color = if (focused) GoatColors.Text else GoatColors.TextDim,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
