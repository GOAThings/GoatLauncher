package cc.slokker.goatlauncher

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import cc.slokker.goatlauncher.data.BugReport
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import kotlinx.coroutines.launch

class LauncherApp : Application(), SingletonImageLoader.Factory {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        BugReport.installCrashHandler(this)
        container = AppContainer(this)
        // O controlo parental precisa das definições também num processo sem ecrã (só com o HomeGuardService). É o único
        // a ler as definições: os outros esperam por elas (SettingsRepository.awaitReady).
        container.scope.launch { container.settings.init() }
        // A sincronização com a conta do arranque: uma por processo (não por ecrã), com o token renovado.
        container.settings.startSync()
        container.start()
        AutoStart.watchWake(this)
        // Desligada a TV (no comando, ou por outro aparelho ligado a ela), o temporizador acabou.
        registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = container.sleepTimer.tvOff()
        }, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    /** O carregador de imagens de sempre, só com o cliente HTTP da app (ver [AppContainer.imageHttp]). */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.imageHttp })) }
        .build()
}
