package cc.slokker.goatlauncher

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import cc.slokker.goatlauncher.data.ScreenPicture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import kotlin.coroutines.resume

/**
 * A imagem do ecrã inicial que o site pede ("Tirar da TV", ver LiveSync). Só a janela do próprio Launcher (PixelCopy,
 * como o vidro do menu da app), nunca outra app: com outra app à frente, o protetor de ecrã ou o ecrã bloqueado,
 * responde só o motivo.
 */
object ScreenCapture {
    /** O ecrã inicial, enquanto está à frente (MainActivity.onResume / onPause). */
    @Volatile
    var home: WeakReference<Activity>? = null

    /** O protetor de ecrã do Launcher está a dar (AmbientDream). */
    @Volatile
    var dreaming = false

    suspend fun take(context: Context): ScreenPicture {
        val keyguard = context.getSystemService(KeyguardManager::class.java)
        if (dreaming) return ScreenPicture.Unavailable("screensaver")
        if (keyguard?.isKeyguardLocked == true) return ScreenPicture.Unavailable("locked")
        val activity = home?.get()?.takeIf { !it.isFinishing } ?: return ScreenPicture.Unavailable("app")
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return ScreenPicture.Unavailable("app")
        val bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val ok = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                runCatching {
                    // O PixelCopy reduz a janela inteira para 960×540.
                    PixelCopy.request(activity.window, bitmap, { cont.resume(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
                }.onFailure { cont.resume(false) }
            }
        }
        if (!ok) return ScreenPicture.Unavailable("app")
        return withContext(Dispatchers.Default) { ScreenPicture.Jpeg(jpeg(bitmap)) }
    }

    /** Em JPEG até [MAX_BYTES] (o limite do servidor): baixa a qualidade se for preciso. */
    private fun jpeg(bitmap: Bitmap): ByteArray {
        var bytes = ByteArray(0)
        for (quality in intArrayOf(80, 65, 50, 35)) {
            bytes = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
            if (bytes.size <= MAX_BYTES) break
        }
        bitmap.recycle()
        return bytes
    }

    private const val WIDTH = 960
    private const val HEIGHT = 540
    private const val MAX_BYTES = 290 * 1024
}
