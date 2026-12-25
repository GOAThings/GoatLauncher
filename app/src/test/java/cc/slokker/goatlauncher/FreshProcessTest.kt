package cc.slokker.goatlauncher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreshProcessTest {
    private val mb = 1024L * 1024
    private val hour = 60 * 60_000L

    @Test
    fun onlyAHeavyProcessThatHasRunForAWhileStartsAgain() {
        // Medido na SHIELD, por trás de outra app: 59 a 73 MB com o compilador do driver, 27 a 35 MB sem ele.
        assertTrue(FreshProcess.isWorthIt(59 * mb, hour))
        assertFalse(FreshProcess.isWorthIt(35 * mb, hour))
        assertFalse("ainda a compilar", FreshProcess.isWorthIt(100 * mb, 5 * 60_000L))
    }

    @Test
    fun thePreviousAppSurvivesTheRestart() {
        assertEquals(emptyList<String>() to null, HomeGuardService.fronts())
        HomeGuardService.restoreFronts(listOf("com.a", "com.b", "com.c"), "com.a")
        assertEquals(listOf("com.a", "com.b") to "com.a", HomeGuardService.fronts())
        // O que este processo já viu vale mais.
        HomeGuardService.restoreFronts(listOf("com.x"), "com.x")
        assertEquals(listOf("com.a", "com.b") to "com.a", HomeGuardService.fronts())
    }
}
