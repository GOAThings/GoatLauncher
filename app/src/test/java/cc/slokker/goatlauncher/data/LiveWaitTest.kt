package cc.slokker.goatlauncher.data

import org.junit.Assert.assertEquals
import org.junit.Test

class LiveWaitTest {
    @Test
    fun statusDecidesWhatComesNext() {
        assertEquals(LiveWait.Next.CHANGED, LiveWait.next(200))
        assertEquals(LiveWait.Next.AGAIN, LiveWait.next(204))
        for (code in listOf(401, 403, 404)) assertEquals(LiveWait.Next.STOP, LiveWait.next(code))
        for (code in listOf(-1, 500, 502, 429)) assertEquals(LiveWait.Next.RETRY, LiveWait.next(code))
    }

    @Test
    fun retriesBackOffWithJitter() {
        assertEquals(4_000L, LiveWait.retryDelayMs(1, 0.0))
        assertEquals(6_000L, LiveWait.retryDelayMs(1, 1.0))
        assertEquals(30_000L, LiveWait.retryDelayMs(2, 0.5))
        assertEquals(120_000L, LiveWait.retryDelayMs(7, 0.5))
    }
}
