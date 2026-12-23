package cc.slokker.goatlauncher.data

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ButtonActionTest {
    private fun device(s: String) = DeviceSettings.fromJson(JsonParser.parseString(s).asJsonObject)

    @Test
    fun osIdsGravadosNuncaMudam() {
        assertEquals(
            listOf("home", "previous_app", "search", "android_settings", "launcher_settings", "sleep", "sleep_timer"),
            ButtonAction.entries.map { it.id },
        )
    }

    @Test
    fun umBotaoComAcaoLeEGravaSoAAcao() {
        val d = device("""{"buttons":[{"key":199,"scan":393,"action":"previous_app"},{"key":172,"scan":0,"app":"cc.slokker.itv"}]}""")
        assertEquals(
            listOf(ButtonMap(199, 393, "", ButtonAction.PREVIOUS_APP), ButtonMap(172, 0, "cc.slokker.itv")),
            d.buttons,
        )
        val written = d.toJson().getAsJsonArray("buttons")
        assertEquals("""{"key":199,"scan":393,"action":"previous_app"}""", written[0].toString())
        // Os botões com app gravam-se como sempre.
        assertEquals("""{"key":172,"scan":0,"app":"cc.slokker.itv"}""", written[1].toString())
        assertEquals(d.buttons, DeviceSettings.fromJson(d.toJson()).buttons)
    }

    @Test
    fun umaAcaoDesconhecidaSemAppFicaDeFora() {
        // Uma versão mais nova pode gravar uma ação que esta não conhece: o botão é ignorado, como um sem app.
        assertEquals(emptyList<ButtonMap>(), device("""{"buttons":[{"key":1,"scan":0,"action":"teleport"}]}""").buttons)
        assertEquals(listOf(ButtonMap(1, 0, "x")), device("""{"buttons":[{"key":1,"scan":0,"action":"teleport","app":"x"}]}""").buttons)
    }

    @Test
    fun desligarOEcraSoNoAndroid9() {
        assertFalse(ButtonAction.SLEEP in ButtonAction.available(27))
        assertFalse(ButtonAction.SLEEP_TIMER in ButtonAction.available(27))
        assertEquals(ButtonAction.entries.toList(), ButtonAction.available(28))
        assertEquals(ButtonAction.entries.size - 2, ButtonAction.available(23).size)
    }

    @Test
    fun oTemporizadorTemUmSoBotao() {
        val netflix = ButtonMap(199, 393, "com.netflix.ninja")
        val guide = ButtonMap(172, 0, "cc.slokker.itv")
        val timer = ButtonMap(230, 7, "", ButtonAction.SLEEP_TIMER)
        fun List<ButtonMap>.timerOn(key: Int, scan: Int) = withAction(ButtonAction.SLEEP_TIMER, key, scan)
        assertEquals(listOf(netflix, timer), listOf(netflix).timerOn(230, 7))
        // Outro botão fica no lugar do antigo; um que já fazia outra coisa deixa de a fazer.
        assertEquals(listOf(timer, guide), listOf(ButtonMap(1, 1, "", ButtonAction.SLEEP_TIMER), guide).timerOn(230, 7))
        assertEquals(listOf(ButtonMap(199, 393, "", ButtonAction.SLEEP_TIMER)), listOf(netflix, timer).timerOn(199, 393))
        assertEquals(listOf(netflix, timer), listOf(netflix, timer).timerOn(230, 7))
        // Com os cinco ocupados, só troca.
        val full = List(ButtonMap.MAX) { ButtonMap(it, 0, "app$it") }
        assertEquals(full, full.timerOn(230, 7))
        assertEquals(ButtonMap.MAX, full.timerOn(3, 0).size)
        assertEquals(ButtonAction.SLEEP_TIMER, full.timerOn(3, 0)[3].action)
    }
}
