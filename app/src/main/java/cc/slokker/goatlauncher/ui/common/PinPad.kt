package cc.slokker.goatlauncher.ui.common

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import cc.slokker.goatlauncher.ui.theme.GoatColors
import cc.slokker.goatlauncher.ui.theme.tabular
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/** O que já se escreveu num [PinPad], e a resposta: errado (os pontos ficam vermelhos e tudo abana) ou certo (verdes). */
@Stable
class PinEntry {
    internal var typed by mutableStateOf("")
    internal var answer by mutableStateOf<Boolean?>(null)
    private val shaking = Animatable(1f)

    /** Quanto se está a desviar para o lado, de -1 a 1 (lê-se só ao desenhar). */
    val shake: Float get() = shaking.value.let { t -> if (t >= 1f) 0f else sin(t * SHAKE_S * 33f) * exp(-t * SHAKE_S * 4.4f) }

    fun right() {
        answer = true
    }

    /** Não é este: abana, e fica pronto para outra vez. */
    suspend fun wrong() {
        answer = false
        shaking.snapTo(0f)
        shaking.animateTo(1f, tween((SHAKE_S * 1000).toInt(), easing = LinearEasing))
        typed = ""
        answer = null
    }

    private companion object {
        const val SHAKE_S = 0.75f
    }
}

/**
 * O código de 4 dígitos, como no ecrã de um telemóvel: quatro pontos e as teclas redondas, três a três. O círculo branco
 * começa no 5 e desliza para os quatro lados; OK carrega na tecla. As teclas dos números do comando também servem.
 * Ao quarto dígito, [onDone]. Com [waiting], fica com o foco mas não aceita nada. [motion]: a janela que o traz (as teclas
 * aparecem a partir do meio); null se já está no ecrã.
 */
@Composable
fun PinPad(
    title: String,
    message: String?,
    onDone: (String) -> Unit,
    modifier: Modifier = Modifier,
    waiting: Boolean = false,
    entry: PinEntry = remember { PinEntry() },
    motion: PopupMotion? = null,
) {
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var at by remember { mutableIntStateOf(START) }
    val x = remember { Animatable((START % 3).toFloat()) }
    val y = remember { Animatable((START / 3).toFloat()) }
    val press = remember { Animatable(0f) }
    LaunchedEffect(at) {
        launch { x.animateTo((at % 3).toFloat(), popupSpring(0.24f, 0.86f)) }
        launch { y.animateTo((at / 3).toFloat(), popupSpring(0.24f, 0.86f)) }
    }

    fun type(key: Int) {
        if (waiting || entry.answer != null) return
        if (key == DELETE) {
            entry.typed = entry.typed.dropLast(1)
            return
        }
        entry.typed += key
        if (entry.typed.length < LENGTH) return
        val pin = entry.typed
        onDone(pin)
        // Quem não respondeu logo (ex.: o código novo, que se escreve duas vezes) quer outro a seguir.
        if (entry.answer == null) entry.typed = ""
    }

    fun move(dx: Int, dy: Int) {
        val to = (at % 3 + dx) to (at / 3 + dy)
        if (to.first !in 0..2 || to.second !in 0..3) return
        at = (to.second * 3 + to.first).let { if (KEYS[it] == null) return else it }
    }

    LaunchedEffect(Unit) { focus.focusSoon() }

    Column(
        modifier
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (val code = e.key.nativeKeyCode) {
                    in AndroidKeyEvent.KEYCODE_0..AndroidKeyEvent.KEYCODE_9 -> type(code - AndroidKeyEvent.KEYCODE_0)
                    in AndroidKeyEvent.KEYCODE_NUMPAD_0..AndroidKeyEvent.KEYCODE_NUMPAD_9 -> type(code - AndroidKeyEvent.KEYCODE_NUMPAD_0)
                    AndroidKeyEvent.KEYCODE_DEL -> type(DELETE)
                    AndroidKeyEvent.KEYCODE_DPAD_UP -> move(0, -1)
                    AndroidKeyEvent.KEYCODE_DPAD_DOWN -> move(0, 1)
                    AndroidKeyEvent.KEYCODE_DPAD_LEFT -> move(-1, 0)
                    AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> move(1, 0)
                    AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER, AndroidKeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        if (e.nativeKeyEvent.repeatCount == 0) {
                            scope.launch {
                                press.animateTo(1f, tween(70))
                                press.animateTo(0f, popupSpring(0.3f, 0.6f))
                            }
                            type(KEYS[at]!!)
                        }
                    }
                    else -> return@onKeyEvent false
                }
                true
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (message != null) {
            Spacer(Modifier.height(4.dp))
            Text(message, style = MaterialTheme.typography.bodySmall, color = GoatColors.Error, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(18.dp))
        Dots(entry)
        Spacer(Modifier.height(20.dp))
        Keys(
            seen = { i -> motion?.shown(FROM_MIDDLE[i]) ?: 1f },
            at = at,
            // O teclado de um telemóvel é igual em todas as línguas: da esquerda para a direita.
            circle = { Offset(if (rtl) 2f - x.value else x.value, y.value) },
            press = { press.value },
            enabled = !waiting,
        )
    }
}

/** Um ponto por dígito: cheio quando está escrito. */
@Composable
private fun Dots(entry: PinEntry) {
    val color by animateColorAsState(
        when (entry.answer) {
            true -> GoatColors.Good
            false -> GoatColors.Error
            null -> Color.White
        },
        tween(120),
        label = "dots",
    )
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        repeat(LENGTH) { i ->
            val full = remember { Animatable(0f) }
            val on = i < entry.typed.length || entry.answer == true
            LaunchedEffect(on) { if (on) full.animateTo(1f, popupSpring(0.3f, 0.5f)) else full.animateTo(0f, tween(90)) }
            Box(
                Modifier.size(13.dp).drawBehind {
                    val f = full.value
                    drawCircle(Color.White.copy(alpha = 0.45f), radius = size.minDimension / 2 - 0.75.dp.toPx(), style = Stroke(1.5.dp.toPx()))
                    if (f > 0f) drawCircle(color, radius = size.minDimension / 2 * f)
                },
            )
        }
    }
}

/** As teclas, e o círculo branco que desliza por baixo dos algarismos. */
@Composable
private fun Keys(seen: (Int) -> Float, at: Int, circle: () -> Offset, press: () -> Float, enabled: Boolean) {
    val step = KEY + KEY_GAP
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Column(
        Modifier
            .width(KEY * 3 + KEY_GAP * 2)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .drawBehind {
                val r = KEY.toPx() / 2
                fun center(column: Float, row: Float) = Offset(r + column * step.toPx(), r + row * step.toPx())
                for (i in KEYS.indices) {
                    if (KEYS[i] == null || KEYS[i] == DELETE) continue
                    val f = seen(i)
                    val column = (i % 3).let { if (rtl) 2 - it else it }
                    drawCircle(Color.White, r * (0.6f + 0.4f * f), center(column.toFloat(), (i / 3).toFloat()), alpha = 0.125f * f)
                }
                val c = circle()
                drawCircle(Color.White, r * (1f - 0.13f * press()), center(c.x, c.y), alpha = seen(START))
            },
        verticalArrangement = Arrangement.spacedBy(KEY_GAP),
    ) {
        for (row in 0..3) {
            Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
                for (column in 0..2) {
                    val i = row * 3 + column
                    val ink by animateColorAsState(if (i == at) Color.Black else GoatColors.Text, tween(90), label = "keyInk")
                    Box(Modifier.size(KEY).graphicsLayer { alpha = seen(i) }, contentAlignment = Alignment.Center) {
                        when (val key = KEYS[i]) {
                            null -> Unit
                            DELETE -> Icon(GoatIcons.Backspace, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
                            else -> Text(key.toString(), color = ink, style = MaterialTheme.typography.titleLarge.copy(fontSize = 23.sp, fontWeight = FontWeight.Medium).tabular)
                        }
                    }
                }
            }
        }
    }
}

private const val LENGTH = 4
private const val DELETE = -1

/** As teclas, da esquerda para a direita e de cima para baixo (null: o lugar vazio à esquerda do zero). */
private val KEYS = listOf(1, 2, 3, 4, 5, 6, 7, 8, 9, null, 0, DELETE)

/** Onde começa o círculo: no 5. */
private const val START = 4

/** A vez de cada tecla aparecer: a do meio primeiro. */
private val FROM_MIDDLE = KEYS.indices.map { i -> abs(i % 3 - 1) + abs(i / 3 - 1) }

private val KEY = 54.dp
private val KEY_GAP = 11.dp
