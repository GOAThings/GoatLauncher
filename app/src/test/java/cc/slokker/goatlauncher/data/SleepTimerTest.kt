package cc.slokker.goatlauncher.data

import cc.slokker.goatlauncher.ui.state.FakeWaits
import cc.slokker.goatlauncher.ui.state.HolderScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** O temporizador para desligar: o tempo, o botão do comando e o que acontece quando a TV se desliga antes. */
class SleepTimerTest {
    private val prefs = FakePrefs()
    private val holder = HolderScope()
    private val waits = FakeWaits()
    private var now = 1_000_000L
    private var slept = 0
    private val timer = create()

    private fun create() = SleepTimer(prefs, holder.scope, sleep = { slept++; true }, wait = waits::wait) { now }

    private fun pass(minutes: Double) {
        now += (minutes * 60_000).toLong()
    }

    @After
    fun stop() = holder.cancel()

    @Test
    fun theTvSleepsWhenTheTimeIsUp() {
        assertNull(timer.running.value)
        assertEquals(now + 30 * 60_000L, timer.set(30))
        assertEquals(SleepAt(now + 30 * 60_000L, 30), timer.running.value)
        assertEquals(listOf(30 * 60_000L), waits.asked)
        assertEquals(0, slept)
        pass(30.0)
        waits.release()
        assertEquals(1, slept)
        assertNull(timer.running.value)
        assertEquals(0, timer.minutesLeft)
        assertTrue(prefs.values.isEmpty())
    }

    @Test
    fun changingOrCancellingTheTimeDropsTheOldOne() {
        timer.set(15)
        timer.set(45)
        assertEquals(1, waits.waiting)
        assertEquals(45, timer.minutesLeft)
        assertNull(timer.set(0))
        assertEquals(0, waits.waiting)
        assertNull(timer.running.value)
        assertEquals(0, slept)
        // Nunca mais do que 12 horas.
        assertEquals(now + 720 * 60_000L, timer.set(5_000))
        assertEquals(720, timer.running.value?.minutes)
    }

    @Test
    fun aRestartOfTheLauncherKeepsTheTimer() {
        timer.set(60)
        pass(20.0)
        val after = create()
        after.start()
        assertEquals(60, after.running.value?.minutes)
        assertEquals(40, after.minutesLeft)
        assertEquals(40 * 60_000L, waits.asked.last())
        // Com a hora já passada, ou longe de mais (a box arrancou com a data errada), não há temporizador.
        pass(41.0)
        assertNull(create().also { it.start() }.running.value)
        assertTrue(prefs.values.isEmpty())
        prefs.values[SleepTimer.KEY_AT] = now + 24 * 3_600_000L
        assertNull(create().also { it.start() }.running.value)
        // Um de uma versão que não guardava os minutos: os que faltam.
        prefs.values[SleepTimer.KEY_AT] = now + 10 * 60_000L
        assertEquals(10, create().also { it.start() }.running.value?.minutes)
    }

    @Test
    fun aTvTurnedOffForgetsTheTimer() {
        timer.set(30)
        timer.tvOff()
        assertNull(timer.running.value)
        assertEquals(0, waits.waiting)
        assertTrue(prefs.values.isEmpty())
    }

    @Test
    fun aTimerThatComesLateDoesNotTurnTheTvOff() {
        // A box esteve suspensa: o tempo só acabou de contar no dia seguinte, com alguém a ver.
        timer.set(30)
        pass(30.0 + 600)
        waits.release()
        assertEquals(0, slept)
        assertNull(timer.running.value)
    }

    @Test
    fun eachPressOfTheButtonGoesToTheNextTime() {
        assertEquals(15, timer.press(again = false))
        pass(0.05)
        val steps = generateSequence(timer.press(again = true)) { timer.press(again = true) }.take(7).toList()
        assertEquals(listOf(30, 45, 60, 90, 120, 0, 15), steps)
    }

    @Test
    fun theFirstPressOnlyTellsTheTimeLeft() {
        timer.set(60)
        pass(36.5)
        assertEquals(24, timer.press(again = false))
        assertEquals(60, timer.running.value?.minutes)
        // Com a mensagem no ecrã, o seguinte é o tempo logo acima do que falta.
        assertEquals(30, timer.press(again = true))
        // Um tempo maior do que todos (posto no telemóvel): o toque seguinte desliga.
        timer.set(240)
        assertEquals(240, timer.press(again = false))
        assertEquals(0, timer.press(again = true))
        assertNull(timer.running.value)
    }

    @Test
    fun theTimesInSettings() {
        assertEquals(listOf(15, 30, 45, 60, 90, 120), SleepTimer.choices(null))
        assertEquals(SleepTimer.STEPS, SleepTimer.choices(45))
        // Um tempo posto no telemóvel aparece no seu sítio.
        assertEquals(listOf(15, 20, 30, 45, 60, 90, 120), SleepTimer.choices(20))
    }
}
