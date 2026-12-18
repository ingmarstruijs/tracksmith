package app.tracksmith.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class ArrangementScrollbarTest {
    @Test
    fun proportionalThumbMovesAcrossTheFullTrack() {
        val geometry = ScrollbarGeometry(viewport = 200f, overflow = 600, minimumThumb = 28f)
        assertEquals(50f, geometry.thumbWidth)
        assertEquals(0f, geometry.thumbStart(0))
        assertEquals(75f, geometry.thumbStart(300))
        assertEquals(150f, geometry.thumbStart(600))
        assertEquals(600f, geometry.scrollDelta(150f))
        assertEquals(-300f, geometry.scrollDelta(-75f))
    }

    @Test
    fun trackClicksCenterTheMinimumThumbAndClampAtEitherEnd() {
        val geometry = ScrollbarGeometry(viewport = 240f, overflow = 9_760, minimumThumb = 48f)
        assertEquals(48f, geometry.thumbWidth)
        assertEquals(0f, geometry.scrollAt(0f))
        assertEquals(4_880f, geometry.scrollAt(120f))
        assertEquals(9_760f, geometry.scrollAt(240f))
    }
}
