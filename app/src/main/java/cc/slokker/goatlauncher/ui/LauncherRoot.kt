package cc.slokker.goatlauncher.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import cc.slokker.goatlauncher.ui.home.HomeShapes
import cc.slokker.goatlauncher.ui.home.LocalHomeShapes
import cc.slokker.goatlauncher.ui.home.LocalAccent
import cc.slokker.goatlauncher.ui.home.accentOf
import cc.slokker.goatlauncher.ui.home.rememberWallpaperAccent
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.collectAsState
import cc.slokker.goatlauncher.data.AccountSettings
import cc.slokker.goatlauncher.LauncherApp
import cc.slokker.goatlauncher.ui.activation.ActivationScreen
import cc.slokker.goatlauncher.ui.home.HomeScreen
import cc.slokker.goatlauncher.ui.home.ProvideMinute
import cc.slokker.goatlauncher.ui.common.ToastIsland
import cc.slokker.goatlauncher.ui.common.semanticsOnlyForScreenReaders
import cc.slokker.goatlauncher.ui.home.WallpaperView
import cc.slokker.goatlauncher.ui.home.wallpaperShade
import cc.slokker.goatlauncher.ui.theme.GoatColors
import kotlinx.coroutines.delay

@Composable
fun LauncherRoot(vm: LauncherViewModel) {
    val ready by vm.ready.collectAsStateWithLifecycle()
    val screen by vm.screen.collectAsStateWithLifecycle()
    val account by vm.account.collectAsStateWithLifecycle()
    val toast by vm.toast.collectAsStateWithLifecycle()
    val wallpaperImage by vm.wallpaperImage.collectAsStateWithLifecycle()
    val api = (LocalContext.current.applicationContext as LauncherApp).container.backend

    // O contexto da Activity já vem na língua escolhida (AppCompat); ao mudar, a Activity é recriada.
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val strings = remember(configuration) { Strings(context) }
    // Tamanho do texto (Definições → Aparência): só as letras crescem, o resto do ecrã fica igual.
    val density = LocalDensity.current
    val textScale = AccountSettings.textScale(account.textSize)
    CompositionLocalProvider(
        LocalStrings provides strings,
        LocalDensity provides remember(density, textScale) { Density(density.density, density.fontScale * textScale) },
        LocalHomeShapes provides HomeShapes.of(account.cardCorners),
        LocalAccent provides accentOf(account.focusColor, rememberWallpaperAccent(account.wallpaper, wallpaperImage)),
    ) {
        Box(Modifier.fillMaxSize().semanticsOnlyForScreenReaders().background(GoatColors.Background)) {
            // Até ler a cópia local das definições (milissegundos), só o fundo escuro: evita piscar o fundo por defeito.
            if (!ready) return@Box
            // O vídeo liberta o descodificador quando o launcher deixa de se ver (ver VideoWallpaper) e só
            // anda no Início e nas Apps (com "Só no ecrã inicial") e com o comando parado (com "Parar ao navegar").
            val video by vm.wallpaperVideo.collectAsStateWithLifecycle()
            val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
            val browsing by vm.browsing.collectAsStateWithLifecycle()
            val aerialShowing by vm.aerialShowing.collectAsStateWithLifecycle()
            val playing = lifecycleState.isAtLeast(Lifecycle.State.RESUMED) && !browsing && !aerialShowing &&
                !(account.videoHomeOnly && screen == Screen.Settings)
            WallpaperView(
                account.wallpaper,
                wallpaperImage,
                video = video,
                playing = playing,
                blur = account.wallpaperBlur,
            )
            // Modo noite e "Escurecer o fundo": o fundo escurece (a interface por cima fica igual). Os dois juntam-se.
            val night by vm.night.collectAsStateWithLifecycle()
            // Desenhado já transparente, e não numa camada do ecrã inteiro (na SHIELD a 4K, uns 10 ms de GPU por frame).
            val dim by animateFloatAsState(wallpaperShade(night, account.wallpaperDim), tween(600), label = "night")
            Spacer(Modifier.fillMaxSize().drawBehind { if (dim > 0f) drawRect(Color.Black, alpha = dim) })
            // Um só relógio ao minuto para as horas, o "a dar agora" e os cartões (em vez de um por cartão).
            ProvideMinute {
                when (screen) {
                    // Início, Apps e Definições são separadores do mesmo ecrã (a barra fica, só o conteúdo muda).
                    Screen.Home, Screen.Apps, Screen.Settings -> HomeScreen(vm)
                    Screen.Activation -> ActivationScreen(api, onApproved = vm::onLinked, onBack = vm::closeActivation)
                }
            }
            ToastIsland(toast, Modifier.align(Alignment.TopCenter))
            LaunchedEffect(toast) {
                if (toast == null) return@LaunchedEffect
                delay(TOAST_MS)
                vm.clearToast()
            }
        }
    }
}

/** Quanto fica um aviso curto no ecrã. */
private const val TOAST_MS = 2_900L
