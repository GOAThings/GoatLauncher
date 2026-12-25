package cc.slokker.goatlauncher

import android.app.ActivityManager
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import cc.slokker.goatlauncher.data.BigPhotos
import cc.slokker.goatlauncher.data.BugReport
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import java.io.File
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
        FreshProcess.watch(this)
        // Desligada a TV (no comando, ou por outro aparelho ligado a ela), o temporizador acabou.
        registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = container.sleepTimer.tvOff()
        }, IntentFilter(Intent.ACTION_SCREEN_OFF))
    }

    /**
     * O carregador de imagens de sempre, com o cliente HTTP da app (ver [AppContainer.imageHttp]), as fotos grandes abertas uma
     * vez só ([BigPhotos]) e menos memória: a de quatro ecrãs chega para o fundo, o que vem a seguir e os cartões. Com a de
     * origem (um quarto da que a app pode ter), as fotos por que o fundo já passou ficavam lá todas.
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(BigPhotos(File(cacheDir, "big_photos")))
            add(OkHttpNetworkFetcherFactory(callFactory = { container.imageHttp }))
        }
        .memoryCache {
            val screen = resources.displayMetrics.run { widthPixels * heightPixels * 4L }
            val app = (getSystemService(ActivityManager::class.java)?.memoryClass ?: 128) * 1024L * 1024
            MemoryCache.Builder().maxSizeBytes(minOf(app / 4, 4 * screen)).build()
        }
        .build()
}
