package cc.slokker.goatlauncher

import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.view.KeyEvent
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import cc.slokker.goatlauncher.data.ButtonAction
import cc.slokker.goatlauncher.data.NavSounds
import cc.slokker.goatlauncher.ui.LauncherRoot
import coil3.SingletonImageLoader
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import cc.slokker.goatlauncher.ui.LauncherViewModel
import cc.slokker.goatlauncher.ui.Strings
import cc.slokker.goatlauncher.ui.theme.GoatTheme
import java.lang.ref.WeakReference

class MainActivity : AppCompatActivity() {
    private val vm: LauncherViewModel by viewModels()
    private val sounds by lazy { NavSounds(this) }

    private val permissionRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.reloadWatchNext()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AutoStart.homeScreens.incrementAndGet()
        // É o ecrã inicial: o Voltar que chega até aqui não faz nada (os ecrãs tratam o seu antes).
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })
        requestWatchNextPermissions()
        hideSystemBars()
        // O intent que abriu o ecrã é um pedido de uma vez. Ao recriar o ecrã (mudar a língua) volta a chegar aqui o
        // mesmo, e pedir o código ou abrir a app outra vez seria um engano.
        if (savedInstanceState == null) {
            debugLook(intent)
            unlockRequest(intent)
            settingsRequest(intent)
        }
        setContent {
            GoatTheme { LauncherRoot(vm) }
        }
        // Sons de navegação (Aparência): ligam-se e desligam-se com a definição.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.account.map { it.navSounds }.distinctUntilChanged().collect { sounds.setEnabled(it) }
            }
        }
        // O fundo (desenho ou foto) enche sempre o ecrã: o fundo da janela por baixo era só mais uma camada a pintar.
        window.setBackgroundDrawable(null)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        sounds.onKey(event)
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        AutoStart.homeScreens.decrementAndGet()
        sounds.setEnabled(false)
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    /** Ecrã inteiro, como no Android TV (que não tem barras). Em tablets/Waydroid, as barras voltam com um gesto. */
    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // singleTask: o botão Home com o launcher já aberto chega aqui.
        if (intent.hasCategory(Intent.CATEGORY_HOME)) vm.onHomePressed()
        unlockRequest(intent)
        settingsRequest(intent)
        debugLook(intent)
    }

    /**
     * Só na versão de debug: --es debug_layout appletv --es debug_style shelf (sem guardar; "saved" volta ao guardado),
     * --es debug_update 9.9.9 mostra essa versão como nova ("none" tira-a), --es debug_language ar muda a língua sem a
     * guardar na conta ("saved" volta à dela), --ez demo_watch_next true junta conteúdos de exemplo ao "Continuar a
     * ver" dos 2 primeiros favoritos (até o processo acabar), --es debug_button sleep_timer faz o que um botão do comando
     * com essa ação faria (as teclas do adb não chegam ao serviço), e --ei debug_photo_minutes 1 muda a foto do fundo de
     * minuto a minuto (0 volta ao guardado).
     */
    private fun debugLook(intent: Intent) {
        if (!BuildConfig.DEBUG) return
        if (intent.getBooleanExtra("demo_watch_next", false)) vm.enableDemoWatchNext()
        ButtonAction.entries.firstOrNull { it.id == intent.getStringExtra("debug_button") }?.let { HomeGuardService.instance?.run(it) }
        intent.getStringExtra("debug_update")?.let { version -> vm.setDebugUpdate(version.takeIf { it != "none" }) }
        intent.getStringExtra("debug_language")?.let { Strings.apply(if (it == "saved") vm.account.value.language else it) }
        if (intent.hasExtra("debug_photo_minutes")) vm.setDebugPhotoMinutes(intent.getIntExtra("debug_photo_minutes", 0).takeIf { it > 0 })
        val layout = intent.getStringExtra("debug_layout") ?: return
        vm.setDebugLook(layout.takeIf { it != "saved" }, intent.getStringExtra("debug_style"))
    }

    /** Um botão do comando pediu as Definições (ver HomeGuardService). Um pedido antigo não conta (como no código). */
    private fun settingsRequest(intent: Intent) {
        if (!intent.getBooleanExtra(AutoStart.EXTRA_SETTINGS, false)) return
        if (AutoStart.isFresh(intent, SystemClock.elapsedRealtime())) vm.openSettings()
    }

    /**
     * Uma app bloqueada abriu por outro caminho (ver HomeGuardService), ou o AutoStart quer abrir uma: pede o código.
     * Um pedido antigo (o intent com que o sistema volta a abrir o ecrã depois de fechar o processo) não conta.
     */
    private fun unlockRequest(intent: Intent) {
        val pkg = intent.getStringExtra(AutoStart.EXTRA_UNLOCK) ?: return
        if (AutoStart.isFresh(intent, SystemClock.elapsedRealtime())) vm.requestUnlock(this, pkg)
    }

    override fun onStart() {
        super.onStart()
        AutoStart.launcherVisible = true
    }

    override fun onStop() {
        AutoStart.launcherVisible = false
        super.onStop()
        // Com outra app à frente, saem da memória as imagens que não estão no ecrã inicial (os fundos por que já se passou, os
        // cartões mais ao lado). O Coil só o faz quando o sistema avisa que ela falta, e a quem tem um serviço de
        // acessibilidade ligado ele quase nunca avisa.
        lifecycleScope.launch {
            delay(HIDDEN_MS)
            if (!AutoStart.launcherVisible) SingletonImageLoader.get(this@MainActivity).memoryCache?.clear()
        }
    }

    override fun onResume() {
        super.onResume()
        ScreenCapture.home = WeakReference(this)
        vm.onResume()
    }

    override fun onPause() {
        ScreenCapture.home = null
        vm.onPause()
        super.onPause()
    }

    /**
     * READ_TV_LISTINGS (e READ_EPG_DATA) são permissões "perigosas" em quem as define: pede-se ao arrancar.
     * Só se pede o que existe nesta TV e ainda não foi dado.
     */
    private fun requestWatchNextPermissions() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val missing = WATCH_NEXT_PERMISSIONS.filter { name ->
            val info = runCatching { packageManager.getPermissionInfo(name, 0) }.getOrNull() ?: return@filter false
            val dangerous = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.protection == PermissionInfo.PROTECTION_DANGEROUS
            } else {
                @Suppress("DEPRECATION")
                info.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE == PermissionInfo.PROTECTION_DANGEROUS
            }
            dangerous && ContextCompat.checkSelfPermission(this, name) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) permissionRequest.launch(missing.toTypedArray())
    }

    private companion object {
        /** Quem volta logo ao ecrã inicial encontra-o como o deixou. */
        const val HIDDEN_MS = 5_000L

        val WATCH_NEXT_PERMISSIONS = listOf(
            "android.permission.READ_TV_LISTINGS",
            "com.android.providers.tv.permission.READ_EPG_DATA",
        )
    }
}
