package cc.slokker.goatlauncher.ui.common

import android.view.ViewConfiguration
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

/**
 * OK curto e OK mantido num elemento com foco. A pressão longa só conta ao largar o botão: assim o "largar" não cai no
 * menu que ela abre (escolhendo uma opção sem querer) nem deixa o elemento preso no estado "carregado". O botão Menu do
 * comando faz o mesmo que manter OK.
 */
@Stable
class OkPress(private val longPressMs: Long = ViewConfiguration.getLongPressTimeout().toLong()) {
    private var pressedAt = NOT_PRESSED

    /** O botão já está em baixo há tempo suficiente: ao largar é uma pressão longa (o elemento encolhe um pouco). */
    var armed by mutableStateOf(false)
        private set

    /** O foco saiu: o que estava em baixo deixa de contar. */
    fun reset() {
        pressedAt = NOT_PRESSED
        armed = false
    }

    /** O botão desceu, ou continua em baixo ([repeat] > 0; [longPress]: o sistema já diz que é uma pressão longa). */
    fun down(time: Long, repeat: Int, longPress: Boolean = false) {
        if (repeat == 0) {
            pressedAt = time
            armed = false
        } else if (pressedAt != NOT_PRESSED && (longPress || time - pressedAt >= longPressMs)) {
            armed = true
        }
    }

    /** O botão subiu: true = longa, false = curta, null = não foi aqui que desceu (o foco chegou com ele em baixo). */
    fun up(time: Long): Boolean? {
        val long = if (pressedAt == NOT_PRESSED) null else armed || time - pressedAt >= longPressMs
        reset()
        return long
    }

    /** Trata [e] se for OK ou Menu, e devolve true; as outras teclas ficam para quem o chama. */
    fun handle(e: KeyEvent, onClick: () -> Unit, onHold: () -> Unit): Boolean {
        if (e.key == Key.Menu) {
            if (e.type == KeyEventType.KeyUp) onHold()
            return true
        }
        if (e.key !in OkKeys) return false
        val native = e.nativeKeyEvent
        when (e.type) {
            KeyEventType.KeyDown -> down(native.eventTime, native.repeatCount, native.isLongPress)
            KeyEventType.KeyUp -> up(native.eventTime)?.let { long -> if (long) onHold() else onClick() }
        }
        return true
    }

    private companion object {
        const val NOT_PRESSED = -1L
    }
}

/** Quanto encolhe um elemento com o OK mantido (ver [OkPress.armed]). */
const val ArmedScale = 0.94f
