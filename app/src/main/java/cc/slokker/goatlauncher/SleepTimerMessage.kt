package cc.slokker.goatlauncher

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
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
import android.view.animation.LinearInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.text.layoutDirection
import cc.slokker.goatlauncher.data.SleepTimer
import cc.slokker.goatlauncher.ui.Strings
import cc.slokker.goatlauncher.ui.common.PopupBlack
import cc.slokker.goatlauncher.ui.common.PopupEdge
import cc.slokker.goatlauncher.ui.common.popupSpringAt
import cc.slokker.goatlauncher.ui.theme.GoatColors

/**
 * O que o botão do temporizador mostra por cima de qualquer app, em cima ao centro: quanto falta e o que faz o toque
 * seguinte. É uma janela do serviço de acessibilidade (as outras não podem ficar por cima das apps), que não recebe o
 * foco nem as teclas. Em Views simples por viver fora dos ecrãs do launcher, com o aspeto e o movimento dos avisos dele (ver
 * ToastIsland): um ponto preto que se abre, com as palavras a entrar a seguir.
 */
@RequiresApi(Build.VERSION_CODES.P)
internal class SleepTimerMessage(private val service: AccessibilityService) {
    private class Message(val root: View, val title: TextView, val detail: TextView, val words: List<View>, val shape: Island) {
        /** O abrir ou o fechar, a correr. */
        var moving: ValueAnimator? = null
    }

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
        val m = message ?: return@Runnable
        message = null
        val open = m.shape.open
        val seen = m.words.first().alpha
        // Primeiro as palavras, depois a forma volta a ser um ponto, e o ponto desaparece.
        move(m, OUT_S) { t ->
            m.words.forEach { it.alpha = seen * (1f - t / 0.13f).coerceIn(0f, 1f) }
            m.shape.open = open * (1f - popupSpringAt(t, 0.36f, 1f))
            m.shape.dot = 1f - ((t - 0.17f) / 0.15f).coerceIn(0f, 1f)
            if (t >= OUT_S) remove(m.root)
        }
    }

    /** Corre [frame] com os segundos que já passaram, durante [seconds]. */
    private fun move(m: Message, seconds: Float, frame: (Float) -> Unit) {
        m.moving?.cancel()
        m.moving = ValueAnimator.ofFloat(0f, seconds).apply {
            duration = (seconds * 1000).toLong()
            interpolator = LinearInterpolator()
            addUpdateListener { if (m.root in added) frame(it.animatedValue as Float) else cancel() }
            start()
        }
    }

    private fun remove(root: View) {
        if (!added.remove(root)) return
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
        val shape = Island(px(1f).toFloat())
        val icon = ImageView(service).apply { setImageResource(R.drawable.ic_timer) }
        val words = listOf(icon, texts)
        words.forEach { it.alpha = 0f }
        val root = LinearLayout(service).apply {
            layoutDirection = s.locale.layoutDirection
            gravity = Gravity.CENTER_VERTICAL
            background = shape
            setPaddingRelative(px(20f), px(9f), px(26f), px(9f))
            addView(icon, LinearLayout.LayoutParams(px(24f), px(24f)).apply { marginEnd = px(12f) })
            addView(texts)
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
        return Message(root, title, detail, words, shape).also { m ->
            move(m, IN_S) { t ->
                shape.dot = popupSpringAt(t, 0.26f, 0.8f)
                shape.open = popupSpringAt(t - 0.05f, 0.5f, 0.7f)
                m.words.forEach { it.alpha = ((t - 0.15f) / 0.24f).coerceIn(0f, 1f) }
            }
        }
    }

    private fun text(size: Float, weight: Int, color: Color) = TextView(service).apply {
        typeface = font
        fontVariationSettings = "'wght' $weight"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
        setTextColor(color.toArgb())
        maxLines = 1
    }

    private fun px(dp: Float): Int = (dp * service.resources.displayMetrics.density + 0.5f).toInt()

    /** A forma preta com a linha fina à volta (ver Popup): um ponto a aparecer ([dot]) e a abrir para os lados ([open]). */
    private class Island(private val line: Float) : Drawable() {
        var dot = 0f
            set(value) {
                field = value
                invalidateSelf()
            }
        var open = 0f
            set(value) {
                field = value
                invalidateSelf()
            }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PopupBlack.toArgb() }
        private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = line
            color = PopupEdge.toArgb()
        }

        override fun draw(canvas: Canvas) {
            val h = bounds.height() * dot
            if (h <= 1f) return
            // Um pouco mais do que a largura a meio da mola não cabe na janela: fica por ela.
            val w = (h + (bounds.width() - h) * open).coerceIn(h, bounds.width().toFloat())
            val x = bounds.exactCenterX() - w / 2
            val y = bounds.exactCenterY() - h / 2
            canvas.drawRoundRect(x, y, x + w, y + h, h / 2, h / 2, fill)
            val inset = line / 2
            canvas.drawRoundRect(x + inset, y + inset, x + w - inset, y + h - inset, h / 2 - inset, h / 2 - inset, rim)
        }

        override fun setAlpha(alpha: Int) = Unit
        override fun setColorFilter(filter: ColorFilter?) = Unit

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private companion object {
        /** Quanto a mensagem fica no ecrã depois de cada toque. */
        const val SHOWN_MS = 3_000L

        /** Quanto duram o abrir (até a mola parar) e o fechar, em segundos. */
        const val IN_S = 0.9f
        const val OUT_S = 0.34f

        /** A distância ao topo: a dos avisos do launcher (ver ToastIsland). */
        const val TOP_DP = 18f
    }
}
