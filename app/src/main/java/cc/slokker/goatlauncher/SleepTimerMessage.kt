package cc.slokker.goatlauncher

import android.accessibilityservice.AccessibilityService
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.text.layoutDirection
import cc.slokker.goatlauncher.data.SleepTimer
import cc.slokker.goatlauncher.ui.Strings
import cc.slokker.goatlauncher.ui.common.PopupTint
import cc.slokker.goatlauncher.ui.theme.GoatColors
import cc.slokker.goatlauncher.ui.theme.PanelRadius

/**
 * O que o botão do temporizador mostra por cima de qualquer app, em cima ao centro: quanto falta e o que faz o toque
 * seguinte. É uma janela do serviço de acessibilidade (as outras não podem ficar por cima das apps), que não recebe o
 * foco nem as teclas. Em Views simples por viver fora dos ecrãs do launcher, com o aspeto das janelas dele (popupGlass).
 */
@RequiresApi(Build.VERSION_CODES.P)
internal class SleepTimerMessage(private val service: AccessibilityService) {
    private class Message(val root: View, val title: TextView, val detail: TextView)

    private val windows = service.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val font by lazy { service.resources.getFont(R.font.inter) }

    private var message: Message? = null

    /** As janelas postas: a que se vê e a que ainda esteja a desaparecer. */
    private val added = mutableSetOf<View>()

    /** Se a mensagem está à vista: só então um toque muda o tempo (ver SleepTimer.press). */
    val showing: Boolean get() = message != null

    /** Mostra os minutos que faltam ([left]; 0: desligado) durante [SHOWN_MS], ou muda os que já lá estão. */
    fun show(left: Int) {
        val s = Strings.of(service)
        val m = message ?: add(s)?.also { message = it } ?: return
        val next = SleepTimer.next(left)
        m.title.text = if (left > 0) s.sleepTimerIs(s.duration(left)) else s.sleepTimerIsOff
        m.detail.text = if (next > 0) s.sleepTimerPressAgain(s.duration(next)) else s.sleepTimerPressAgainOff
        handler.removeCallbacks(leave)
        handler.postDelayed(leave, SHOWN_MS)
    }

    /** O serviço acabou: tira já o que houver no ecrã. */
    fun close() {
        handler.removeCallbacks(leave)
        message = null
        added.toList().forEach(::remove)
    }

    private val leave = Runnable {
        val root = message?.root ?: return@Runnable
        message = null
        root.animate().alpha(0f).setDuration(OUT_MS).withEndAction { remove(root) }
    }

    private fun remove(root: View) {
        if (!added.remove(root)) return
        root.animate().cancel()
        runCatching { windows.removeViewImmediate(root) }
    }

    private fun add(s: Strings): Message? {
        val title = text(14f, 600, GoatColors.Text)
        val detail = text(12f, 400, GoatColors.TextDim)
        // Quem usa o leitor de ecrã ouve o tempo a mudar.
        title.accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        val texts = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            addView(title)
            addView(detail)
        }
        val root = LinearLayout(service).apply {
            layoutDirection = s.locale.layoutDirection
            gravity = Gravity.CENTER_VERTICAL
            background = Glass(px(PanelRadius.value).toFloat(), px(1f).toFloat())
            setPaddingRelative(px(16f), px(10f), px(20f), px(10f))
            addView(
                ImageView(service).apply { setImageResource(R.drawable.ic_timer) },
                LinearLayout.LayoutParams(px(24f), px(24f)).apply { marginEnd = px(12f) },
            )
            addView(texts)
            alpha = 0f
        }
        val place = WindowManager.LayoutParams(
            WRAP_CONTENT, WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = px(TOP_DP)
        }
        try {
            windows.addView(root, place)
        } catch (e: RuntimeException) {
            Log.w("SleepTimer", "Sem mensagem no ecrã: ${e.message}")
            return null
        }
        added += root
        root.animate().alpha(1f).setDuration(IN_MS)
        return Message(root, title, detail)
    }

    private fun text(size: Float, weight: Int, color: Color) = TextView(service).apply {
        typeface = font
        fontVariationSettings = "'wght' $weight"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(color.toArgb())
        maxLines = 1
    }

    private fun px(dp: Float): Int = (dp * service.resources.displayMetrics.density + 0.5f).toInt()

    /** O vidro das janelas do launcher (ver Modifier.glass): o véu, a luz em cima e o contorno. */
    private class Glass(private val radius: Float, line: Float) : Drawable() {
        private val veil = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PopupTint.toArgb() }
        private val light = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = line
        }
        private val box = RectF()

        private fun white(alpha: Float) = Color.White.copy(alpha = alpha).toArgb()

        override fun onBoundsChange(bounds: Rect) {
            box.set(bounds)
            fun down(colors: IntArray, stops: FloatArray?) = LinearGradient(0f, box.top, 0f, box.bottom, colors, stops, Shader.TileMode.CLAMP)
            light.shader = down(intArrayOf(white(0.2f), white(0.05f), white(0f)), floatArrayOf(0f, 0.25f, 1f))
            rim.shader = down(intArrayOf(white(0.24f), white(0.04f), white(0.12f)), null)
        }

        override fun draw(canvas: Canvas) {
            for (paint in arrayOf(veil, light, rim)) canvas.drawRoundRect(box, radius, radius, paint)
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(filter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private companion object {
        /** Quanto a mensagem fica no ecrã depois de cada toque. */
        const val SHOWN_MS = 3_000L
        const val IN_MS = 160L
        const val OUT_MS = 200L

        /** A distância ao topo: a margem segura das TVs (TvSafePadding). */
        const val TOP_DP = 27f
    }
}
