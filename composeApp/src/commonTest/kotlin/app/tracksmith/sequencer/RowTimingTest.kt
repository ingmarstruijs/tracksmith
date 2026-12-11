package app.tracksmith.sequencer

import kotlin.test.Test
import kotlin.test.assertEquals

class RowTimingTest {
    @Test
    fun rowIsASixteenth() {
        assertEquals(125, RowTiming.millis(120))
        assertEquals(50, RowTiming.millis(300))
        assertEquals(375, RowTiming.millis(40))
    }
}
