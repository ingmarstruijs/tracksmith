package app.tracksmith.sequencer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

class MockSequencerClockTest {
    @Test
    fun stopEndsTheClock() = runBlocking {
        val gate = Any()
        var ticks = 0
        val clock = MockSequencerClock()
        clock.start(300) {
            synchronized(gate) { ticks++ }
        }
        delay(120)
        clock.stop()
        val seen = synchronized(gate) { ticks }
        delay(80)
        assertEquals(seen, synchronized(gate) { ticks })
        clock.close()
    }
}
