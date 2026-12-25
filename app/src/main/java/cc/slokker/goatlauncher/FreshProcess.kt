package cc.slokker.goatlauncher

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Debug
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * O processo do launcher recomeça enquanto a TV dorme, se guardar memória de que já não precisa.
 *
 * O launcher está sempre aberto, semanas no mesmo processo, e o que lá entra uma vez fica. Na SHIELD, da primeira vez que cada
 * coisa se desenha a seguir a uma atualização, o driver da NVIDIA carrega o compilador de shaders e não volta a largá-lo: 50 a
 * 60 MB dos cerca de 100 do launcher (medido em 2026-12-24). O que ele compilou fica em disco, e um processo novo já não o
 * carrega: com o mesmo uso, fica com menos de metade da memória.
 *
 * Só com o ecrã desligado há [QUIET_MS] e no máximo uma vez de cada vez que se desliga, por isso ninguém o vê a abrir outra vez.
 */
object FreshProcess {
    private const val TAG = "FreshProcess"

    /** Com o ecrã desligado há este tempo, já ninguém está a voltar atrás. */
    private const val QUIET_MS = 60_000L

    /** Quanto depois de fechar volta a abrir (sem o serviço de acessibilidade; com ele, o sistema abre-o logo). */
    private const val BACK_MS = 2_000L

    /** Memória nativa a partir da qual vale a pena: um processo novo fica com cerca de 30 MB por trás das outras apps. */
    private const val HEAVY_BYTES = 48L * 1024 * 1024

    /** Um processo acabado de abrir ainda está a compilar: fechá-lo já só repetia o trabalho. */
    private const val MIN_AGE_MS = 10 * 60_000L

    internal const val EXTRA_RECENT = "recent"
    internal const val EXTRA_FOREGROUND = "foreground"

    internal fun isWorthIt(nativeBytes: Long, ageMs: Long): Boolean = nativeBytes >= HEAVY_BYTES && ageMs >= MIN_AGE_MS

    fun watch(app: LauncherApp) {
        val born = SystemClock.elapsedRealtime()
        var job: Job? = null
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                job?.cancel()
                if (intent.action != Intent.ACTION_SCREEN_OFF) return
                job = app.container.scope.launch {
                    delay(QUIET_MS)
                    val off = app.getSystemService(PowerManager::class.java)?.isInteractive == false
                    val native = Debug.getNativeHeapAllocatedSize()
                    if (off && isWorthIt(native, SystemClock.elapsedRealtime() - born)) restart(app, native)
                }
            }
        }
        ContextCompat.registerReceiver(
            app, receiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON) },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    /** Fecha o processo, com um aviso marcado para o voltar a abrir: ver [FreshProcessReceiver]. */
    internal fun restart(app: Context, native: Long) {
        val alarms = app.getSystemService(AlarmManager::class.java) ?: return
        val (recent, front) = HomeGuardService.fronts()
        val back = Intent(app, FreshProcessReceiver::class.java)
            .putExtra(EXTRA_RECENT, recent.toTypedArray())
            .putExtra(EXTRA_FOREGROUND, front)
        alarms.setAndAllowWhileIdle(
            AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + BACK_MS,
            PendingIntent.getBroadcast(app, 0, back, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
        )
        Log.i(TAG, "A recomeçar: ${native / 1024 / 1024} MB")
        Process.killProcess(Process.myPid())
    }
}

/**
 * O processo que abre outra vez (ver [FreshProcess]): o que vive com ele começa no LauncherApp. Aqui leem-se já as apps, para ao
 * acordar a TV a doca aparecer logo cheia, e traz-se as que estiveram à frente: o botão "App anterior" continua a saber qual foi.
 */
class FreshProcessReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val recent = intent.getStringArrayExtra(FreshProcess.EXTRA_RECENT)?.toList().orEmpty()
        HomeGuardService.restoreFronts(recent, intent.getStringExtra(FreshProcess.EXTRA_FOREGROUND))
        (context.applicationContext as LauncherApp).container.catalog.refresh()
    }
}
