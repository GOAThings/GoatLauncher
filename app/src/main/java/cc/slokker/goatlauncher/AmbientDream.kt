package cc.slokker.goatlauncher

import android.service.dreams.DreamService
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import cc.slokker.goatlauncher.data.AccountSettings
import cc.slokker.goatlauncher.data.AerialVideos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cc.slokker.goatlauncher.ui.home.AerialBackdrop
import cc.slokker.goatlauncher.data.OnlinePhoto
import cc.slokker.goatlauncher.data.VideoWallpapers
import cc.slokker.goatlauncher.ui.LocalStrings
import cc.slokker.goatlauncher.ui.Strings
import cc.slokker.goatlauncher.ui.home.AmbientScene
import cc.slokker.goatlauncher.ui.home.WallpaperView
import cc.slokker.goatlauncher.ui.state.CoilWallpaperImages
import cc.slokker.goatlauncher.ui.state.NightClock
import cc.slokker.goatlauncher.ui.state.WallpaperRotation
import cc.slokker.goatlauncher.ui.theme.GoatTheme
import kotlinx.coroutines.flow.map

/**
 * O protetor de ecrã do Android (Definições do Android → Protetor de ecrã → GoatLauncher): o mesmo que o modo
 * ambiente do ecrã inicial (o fundo com as horas, ou o relógio a ressaltar), mas em qualquer app.
 */
class AmbientDream : DreamService(), LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        isScreenBright = true
        // O Compose procura o dono do ciclo de vida na janela: o protetor de ecrã não é uma Activity.
        window.decorView.setViewTreeLifecycleOwner(this)
        window.decorView.setViewTreeSavedStateRegistryOwner(this)
        val container = (application as LauncherApp).container
        setContentView(ComposeView(this).apply { setContent { GoatTheme { DreamContent(container) } } })
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        ScreenCapture.dreaming = true
        moveTo(Lifecycle.State.RESUMED)
    }

    override fun onDreamingStopped() {
        ScreenCapture.dreaming = false
        moveTo(Lifecycle.State.CREATED)
        super.onDreamingStopped()
    }

    /** O sistema pode tirar a janela antes de parar o sonho: depois de DESTROYED já não se volta atrás (rebentava). */
    private fun moveTo(state: Lifecycle.State) {
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED) lifecycleRegistry.currentState = state
    }

    override fun onDetachedFromWindow() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDetachedFromWindow()
    }
}

@Composable
private fun DreamContent(c: AppContainer) {
    val account by c.settings.account.collectAsState()
    val context = LocalContext.current
    val strings = remember { Strings(context) }
    val aerial = account.ambientStyle == AccountSettings.AMBIENT_AERIAL
    var clip by remember { mutableStateOf<VideoWallpapers.Entry?>(null) }
    var photo by remember { mutableStateOf<OnlinePhoto?>(null) }
    CompositionLocalProvider(LocalStrings provides strings) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (aerial) AerialBackdrop(c.aerial, onClip = { clip = it })
            if (account.ambientStyle == AccountSettings.AMBIENT_PHOTOS || account.ambientStyle == AccountSettings.AMBIENT_WEATHER) {
                DreamWallpaper(c, account, onPhoto = { photo = it })
            }
            AmbientScene(
                style = account.ambientStyle,
                clock24h = account.clock24h,
                weather = c.weather.cached().takeIf { account.showWeather || account.ambientStyle == AccountSettings.AMBIENT_WEATHER },
                // O título e o crédito: a atribuição tem de aparecer onde a foto aparece.
                caption = if (aerial) clip?.title?.invoke(strings) else photo?.title?.ifBlank { null },
                credit = if (aerial) clip?.let { AerialVideos.credit(it) } else photo?.credit,
            )
        }
    }
}

/**
 * O fundo do ecrã inicial: a foto que ele tem e, como lá, outra a cada intervalo ("Mudar de foto", nas Definições).
 * [onPhoto]: a que está a aparecer (o título e o crédito dela). De um vídeo fica a imagem (o protetor de ecrã não o põe
 * a andar).
 */
@Composable
private fun DreamWallpaper(c: AppContainer, account: AccountSettings, onPhoto: (OnlinePhoto?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Noite: o fundo escurece, como no ecrã inicial (a mesma regra, ver NightClock). O sítio é o escolhido nas
    // definições ou o último que o IP deu (o ecrã inicial é que o vai buscar).
    val night = remember(c) {
        NightClock(c.settings.account, c.settings.device.map { d -> d.location?.let { it.lat to it.lon } ?: c.weather.cachedLocation() }).night
    }
    val isNight by night.collectAsState(false)
    val rotation = remember(c) {
        c.homeWallpaper
            ?: WallpaperRotation(scope, c.settings.account, night, c.wallpapers::source, CoilWallpaperImages(context.applicationContext))
    }
    LaunchedEffect(rotation) {
        // Num processo acabado de arrancar, as definições por ler dariam a foto do fundo por defeito.
        c.settings.awaitReady()
        rotation.start()
    }
    val photo by rotation.onlinePhoto.collectAsState()
    LaunchedEffect(photo) { onPhoto(photo) }
    val folderImage by rotation.folderImage.collectAsState()
    val poster = if (account.wallpaper.isVideo) VideoWallpapers.byId(account.wallpaper.value)?.let(VideoWallpapers::posterUrl) else null
    WallpaperView(account.wallpaper, poster ?: photo?.url ?: folderImage, blur = account.wallpaperBlur)
    val nightDim = if (isNight) NightClock.DIM else 0f
    val dim = 1f - (1f - nightDim) * (1f - AccountSettings.dimAlpha(account.wallpaperDim))
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
}
