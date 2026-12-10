package cc.slokker.goatlauncher.ui.home

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * O ecrã tal como está agora (fundo, banners, tudo), em miniatura e desfocado: o que fica por trás do vidro do menu
 * da app, como o vídeo por trás do vidro da GoatTV. null antes do Android 8 (sem PixelCopy da janela) ou se falhar.
 */
suspend fun captureScreenBlur(view: View): ImageBitmap? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
    val window = view.context.activity()?.window ?: return null
    val small = Bitmap.createBitmap(BLUR_W, BLUR_H, Bitmap.Config.ARGB_8888)
    val ok = suspendCancellableCoroutine { cont ->
        runCatching {
            // O PixelCopy reduz a janela inteira para o tamanho da miniatura.
            PixelCopy.request(window, small, { cont.resume(it == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
        }.onFailure { cont.resume(false) }
    }
    if (!ok) return null
    return withContext(Dispatchers.Default) { blurInPlace(small).asImageBitmap() }
}

/**
 * Desfoca [bitmap] (mutável; o vidro usa BLUR_W × BLUR_H) no sítio e devolve-o: 3 passagens de box blur ≈ gaussiano, a
 * desfocagem do vidro da GoatTV. É a mesma para o menu da app e para o vidro das Definições.
 */
internal fun blurInPlace(bitmap: Bitmap, radius: Int = RADIUS): Bitmap {
    val w = bitmap.width
    val h = bitmap.height
    val work = IntArray(w * h)
    val tmp = IntArray(w * h)
    bitmap.getPixels(work, 0, w, 0, 0, w, h)
    repeat(3) {
        boxPass(work, tmp, w, h, radius, horizontal = true)
        boxPass(tmp, work, w, h, radius, horizontal = false)
    }
    bitmap.setPixels(work, 0, w, 0, 0, w, h)
    return bitmap
}

private fun boxPass(input: IntArray, output: IntArray, w: Int, h: Int, radius: Int, horizontal: Boolean) {
    val lines = if (horizontal) h else w
    val len = if (horizontal) w else h
    val window = 2 * radius + 1
    for (line in 0 until lines) {
        fun idx(i: Int): Int {
            val c = i.coerceIn(0, len - 1)
            return if (horizontal) line * w + c else c * w + line
        }
        var sr = 0
        var sg = 0
        var sb = 0
        for (i in -radius..radius) {
            val p = input[idx(i)]
            sr += (p shr 16) and 0xFF
            sg += (p shr 8) and 0xFF
            sb += p and 0xFF
        }
        for (i in 0 until len) {
            output[idx(i)] = (0xFF shl 24) or ((sr / window) shl 16) or ((sg / window) shl 8) or (sb / window)
            val add = input[idx(i + radius + 1)]
            val sub = input[idx(i - radius)]
            sr += ((add shr 16) and 0xFF) - ((sub shr 16) and 0xFF)
            sg += ((add shr 8) and 0xFF) - ((sub shr 8) and 0xFF)
            sb += (add and 0xFF) - (sub and 0xFF)
        }
    }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** O tamanho da miniatura e o raio da desfocagem: os do vidro da GoatTV sobre o vídeo. */
internal const val BLUR_W = 128
internal const val BLUR_H = 72
private const val RADIUS = 3
