package app.tracksmith.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TrackerKeysTest {
    @Test
    fun lowerRowIsC4AtOctave4() {
        assertEquals(48, TrackerKeys.pitch('z', 4))
        assertEquals(49, TrackerKeys.pitch('s', 4))
    }

    @Test
    fun upperRowIsOneOctaveHigher() {
        assertEquals(60, TrackerKeys.pitch('q', 4))
        assertEquals(61, TrackerKeys.pitch('2', 4))
    }

    @Test
    fun unknownKeyIsNull() {
        assertNull(TrackerKeys.pitch('?', 4))
    }
}
